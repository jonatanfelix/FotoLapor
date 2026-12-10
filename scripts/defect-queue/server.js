'use strict';
/*
 * FotoLapor defect queue — the only write path offered to the advisor agent.
 *
 * The advisor can file a structured defect report. It cannot command OMP, cannot
 * run code, and cannot edit files: this process only appends validated JSON to
 * .omp/defects.jsonl and renders it as markdown for a human to hand to OMP.
 *
 * Usage:
 *   node scripts/defect-queue/server.js [--port 8788] [--host 127.0.0.1]
 *   token: .omp/queue-token or FOTOLAPOR_QUEUE_TOKEN
 */

const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');

const PROJECT_ROOT = path.resolve(__dirname, '..', '..');
const QUEUE_FILE = path.join(PROJECT_ROOT, '.omp', 'defects.jsonl');
const MAX_BODY_BYTES = 32 * 1024;
const MAX_FINDINGS = 40;
const SEVERITIES = new Set(['blocker', 'major', 'minor']);
const VERDICTS = new Set(['PASS', 'FAIL', 'BLOCKED']);
const RATE_LIMIT_PER_MINUTE = 30;

function readArgs(argv) {
	const options = { port: 8788, host: '127.0.0.1' };
	for (let i = 2; i < argv.length; i++) {
		const arg = argv[i];
		if (arg === '--port') options.port = Number(argv[++i]);
		else if (arg === '--host') options.host = argv[++i];
		else throw new Error(`unrecognized argument: ${arg}`);
	}
	if (!Number.isInteger(options.port) || options.port < 1 || options.port > 65535) {
		throw new Error('--port must be an integer between 1 and 65535');
	}
	return options;
}

function loadToken() {
	const fromEnv = (process.env.FOTOLAPOR_QUEUE_TOKEN || '').trim();
	if (fromEnv !== '') return fromEnv;
	const tokenFile = path.join(PROJECT_ROOT, '.omp', 'queue-token');
	if (fs.existsSync(tokenFile)) {
		const fromFile = fs.readFileSync(tokenFile, 'utf8').trim();
		if (fromFile !== '') return fromFile;
	}
	throw new Error('No queue token configured. Set FOTOLAPOR_QUEUE_TOKEN or write .omp/queue-token.');
}

function secretMatches(provided, expected) {
	if (!expected) return false;
	const left = Buffer.from(String(provided));
	const right = Buffer.from(String(expected));
	return left.length === right.length && crypto.timingSafeEqual(left, right);
}

function truncate(value, max) {
	if (typeof value !== 'string') return '';
	return value.replace(/\u0000/g, '').trim().slice(0, max);
}

function validateReport(payload) {
	if (!payload || typeof payload !== 'object') throw new Error('body must be a JSON object');
	const verdict = truncate(payload.verdict, 16).toUpperCase();
	if (!VERDICTS.has(verdict)) throw new Error(`verdict must be one of ${[...VERDICTS].join(', ')}`);
	const findings = Array.isArray(payload.findings) ? payload.findings : [];
	if (findings.length === 0) throw new Error('at least one finding is required');
	if (findings.length > MAX_FINDINGS) throw new Error(`at most ${MAX_FINDINGS} findings per report`);

	const clean = findings.map((finding, index) => {
		const severity = truncate(finding && finding.severity, 12).toLowerCase();
		if (!SEVERITIES.has(severity)) {
			throw new Error(`findings[${index}].severity must be one of ${[...SEVERITIES].join(', ')}`);
		}
		const what = truncate(finding.what, 600);
		if (what === '') throw new Error(`findings[${index}].what must not be empty`);
		return {
			severity,
			what,
			evidence: truncate(finding.evidence, 800),
			criteria: truncate(finding.criteria, 120),
		};
	});

	return {
		id: crypto.randomUUID(),
		receivedAt: new Date().toISOString(),
		verdict,
		device: truncate(payload.device, 120),
		criteriaChecked: truncate(payload.criteriaChecked, 400),
		unverified: truncate(payload.unverified, 600),
		findings: clean,
	};
}

function appendReport(report) {
	fs.mkdirSync(path.dirname(QUEUE_FILE), { recursive: true });
	fs.appendFileSync(QUEUE_FILE, `${JSON.stringify(report)}\n`, { mode: 0o600 });
}

function readReports() {
	if (!fs.existsSync(QUEUE_FILE)) return [];
	return fs.readFileSync(QUEUE_FILE, 'utf8')
		.split('\n')
		.filter(line => line.trim() !== '')
		.map(line => {
			try { return JSON.parse(line); } catch { return null; }
		})
		.filter(Boolean);
}

function renderMarkdown(reports) {
	if (reports.length === 0) return '_No defect reports filed._';
	const blocks = reports.map(report => {
		const findings = report.findings
			.map(f => `- [${f.severity}] ${f.what}${f.evidence ? `\n  evidence: ${f.evidence}` : ''}${f.criteria ? `\n  criterion: ${f.criteria}` : ''}`)
			.join('\n');
		return [
			`### ${report.id} — ${report.verdict} — ${report.receivedAt}`,
			report.device ? `device: ${report.device}` : '',
			report.criteriaChecked ? `criteria checked: ${report.criteriaChecked}` : '',
			findings,
			report.unverified ? `unverified: ${report.unverified}` : '',
		].filter(Boolean).join('\n');
	});
	return blocks.join('\n\n');
}

const buckets = new Map();
function rateLimited(remote) {
	const now = Date.now();
	const bucket = buckets.get(remote) || { count: 0, resetAt: now + 60000 };
	if (now > bucket.resetAt) {
		bucket.count = 0;
		bucket.resetAt = now + 60000;
	}
	bucket.count += 1;
	buckets.set(remote, bucket);
	return bucket.count > RATE_LIMIT_PER_MINUTE;
}

function send(res, status, payload, contentType = 'application/json') {
	const body = typeof payload === 'string' ? payload : JSON.stringify(payload);
	res.writeHead(status, { 'content-type': contentType, 'content-length': Buffer.byteLength(body) });
	res.end(body);
}

function authorized(req, token) {
	const header = req.headers.authorization;
	if (typeof header !== 'string' || !header.startsWith('Bearer ')) return false;
	return secretMatches(header.slice(7).trim(), token);
}

function main() {
	let options;
	let token;
	try {
		options = readArgs(process.argv);
		token = loadToken();
	} catch (error) {
		console.error(error.message);
		process.exit(1);
	}

	const server = http.createServer((req, res) => {
		const remote = req.socket.remoteAddress || 'unknown';
		if (rateLimited(remote)) {
			send(res, 429, { error: 'rate limit exceeded' });
			return;
		}
		if (!authorized(req, token)) {
			send(res, 401, { error: 'missing or invalid bearer token' });
			return;
		}

		const url = new URL(req.url, 'http://localhost');

		if (req.method === 'GET' && url.pathname === '/tickets') {
			const reports = readReports();
			if (url.searchParams.get('format') === 'md') {
				send(res, 200, renderMarkdown(reports), 'text/markdown; charset=utf-8');
				return;
			}
			send(res, 200, { count: reports.length, tickets: reports });
			return;
		}

		if (req.method === 'POST' && url.pathname === '/ticket') {
			const chunks = [];
			let size = 0;
			req.on('data', chunk => {
				size += chunk.length;
				if (size > MAX_BODY_BYTES) {
					req.destroy();
					return;
				}
				chunks.push(chunk);
			});
			req.on('end', () => {
				let report;
				try {
					const payload = JSON.parse(Buffer.concat(chunks).toString('utf8'));
					report = validateReport(payload);
				} catch (error) {
					send(res, 400, { error: error.message });
					return;
				}
				try {
					appendReport(report);
				} catch (error) {
					send(res, 500, { error: `could not persist report: ${error.message}` });
					return;
				}
				console.log(`ticket ${report.id} accepted from ${remote}: ${report.verdict}, ${report.findings.length} finding(s)`);
				send(res, 201, { accepted: true, id: report.id, path: path.basename(QUEUE_FILE) });
			});
			return;
		}

		send(res, 404, { error: 'not found' });
	});

	server.listen(options.port, options.host, () => {
		console.log(`fotolapor defect queue listening on http://${options.host}:${options.port}`);
		console.log(`store: ${QUEUE_FILE}`);
		console.log('routes: POST /ticket, GET /tickets[?format=md] — no execution, no file writes outside the store');
	});
}

main();
