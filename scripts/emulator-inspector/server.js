'use strict';
/*
 * FotoLapor emulator inspector — read-only observation surface for an external
 * supervisor/QC agent.
 *
 * Deliberately not OMP: `opencode serve` has no authentication and a shell tool,
 * so exposing it is remote code execution. This process exposes five read-only
 * ADB observations and nothing else; the allowlist is by absence, not by prompt.
 *
 * Usage:
 *   set FOTOLAPOR_INSPECTOR_TOKEN=<long random string>
 *   node scripts/emulator-inspector/server.js [--port 8787] [--host 127.0.0.1] [--allow-public]
 *
 * Endpoints (all require `Authorization: Bearer <token>` except /health):
 *   GET  /health     liveness + device state
 *   GET  /snapshot   bundle: device_info + wm size + screenshot + ui tree + logcat tail
 *   POST /mcp        MCP JSON-RPC: initialize, ping, tools/list, tools/call
 */

const http = require('node:http');
const fs = require('node:fs');
const path = require('node:path');
const crypto = require('node:crypto');
const { execFile } = require('node:child_process');

const PROJECT_ROOT = path.resolve(__dirname, '..', '..');
const MAX_BODY_BYTES = 64 * 1024;
const MAX_LOGCAT_LINES = 500;
const RATE_LIMIT_PER_MINUTE = 60;

function readArgs(argv) {
	const options = { port: 8787, host: '127.0.0.1', allowPublic: false };
	for (let i = 2; i < argv.length; i++) {
		const arg = argv[i];
		if (arg === '--allow-public') options.allowPublic = true;
		else if (arg === '--port') options.port = Number(argv[++i]);
		else if (arg === '--host') options.host = argv[++i];
		else throw new Error(`unrecognized argument: ${arg}`);
	}
	if (!Number.isInteger(options.port) || options.port < 1 || options.port > 65535) {
		throw new Error('--port must be an integer between 1 and 65535');
	}
	return options;
}

function loadToken() {
	const fromEnv = (process.env.FOTOLAPOR_INSPECTOR_TOKEN || '').trim();
	if (fromEnv !== '') return fromEnv;
	const tokenFile = path.join(PROJECT_ROOT, '.omp', 'inspector-token');
	if (fs.existsSync(tokenFile)) {
		const fromFile = fs.readFileSync(tokenFile, 'utf8').trim();
		if (fromFile !== '') return fromFile;
	}
	throw new Error(
		'No inspector token configured. Set FOTOLAPOR_INSPECTOR_TOKEN or write .omp/inspector-token. ' +
			'An unauthenticated inspector is never started.'
	);
}

// Separate, optional credential for the browser-rendered watch page. It grants only
// the HTML observation view, never /snapshot or /mcp, and every use is logged.
function loadViewToken() {
	const fromEnv = (process.env.FOTOLAPOR_INSPECTOR_VIEW_TOKEN || '').trim();
	if (fromEnv !== '') return fromEnv;
	const tokenFile = path.join(PROJECT_ROOT, '.omp', 'inspector-view-token');
	if (!fs.existsSync(tokenFile)) return '';
	return fs.readFileSync(tokenFile, 'utf8').trim();
}

function escapeHtml(value) {
	return String(value)
		.replace(/&/g, '&amp;')
		.replace(/</g, '&lt;')
		.replace(/>/g, '&gt;')
		.replace(/"/g, '&quot;');
}

function renderWatchPage(view, origin) {
	const logs = view.logcat.split('\n').slice(-40).join('\n');
	return `<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta http-equiv="refresh" content="5">
<title>FotoLapor emulator watch</title>
<style>
body{font:14px/1.45 system-ui,sans-serif;margin:0;padding:18px;background:#111;color:#e6e6e6}
h1{font-size:15px;font-weight:600;margin:0 0 12px}
table{border-collapse:collapse;margin:0 0 14px}
td{padding:2px 14px 2px 0;vertical-align:top}
a{color:#6fb3ff}
img{max-width:360px;border:1px solid #333;image-rendering:pixelated}
pre{background:#181818;border:1px solid #333;padding:10px;overflow:auto;max-height:340px;white-space:pre-wrap}
code{color:#9fd3ff}
</style></head><body>
<h1>FotoLapor — ${escapeHtml(view.device.serial)} (updated ${escapeHtml(new Date().toISOString())})</h1>
<table>
<tr><td>model</td><td><code>${escapeHtml(view.device.model)}</code> / API ${escapeHtml(view.device.sdkLevel)}</td></tr>
<tr><td>boot</td><td>${view.device.bootCompleted ? 'completed' : 'NOT completed'}</td></tr>
<tr><td>screen</td><td>${escapeHtml(view.device.windowSize)}</td></tr>
<tr><td>foreground</td><td><code>${escapeHtml(view.device.foregroundApp ? `${view.device.foregroundApp.packageName}/${view.device.foregroundApp.activity}` : 'unknown')}</code></td></tr>
<tr><td>machine</td><td><a href="${escapeHtml(origin)}/snapshot?view=…">/snapshot</a> (bearer token only) · <a href="${escapeHtml(origin)}/watch">refresh now</a></td></tr>
</table>
<img alt="current emulator screen" src="data:image/png;base64,${view.screenshot}">
<h1>logcat tail</h1>
<pre>${escapeHtml(logs)}</pre>
</body></html>`;
}

function findAdb() {
	const roots = [process.env.ANDROID_SDK_ROOT, process.env.ANDROID_HOME, 'C:\\Android\\Sdk'];
	for (const root of roots) {
		if (!root) continue;
		const candidate = path.join(root, 'platform-tools', process.platform === 'win32' ? 'adb.exe' : 'adb');
		if (fs.existsSync(candidate)) return candidate;
	}
	return process.platform === 'win32' ? 'adb.exe' : 'adb';
}

const ADB = findAdb();
const PINNED_DEVICE = (process.env.ANDROID_MCP_DEVICE || '').trim();

function adb(args, { timeoutMs = 30000, binary = false } = {}) {
	return new Promise((resolve, reject) => {
		const fullArgs = PINNED_DEVICE !== '' ? ['-s', PINNED_DEVICE, ...args] : args;
		execFile(ADB, fullArgs, { timeout: timeoutMs, encoding: binary ? 'buffer' : 'utf8', maxBuffer: 32 * 1024 * 1024 },
			(error, stdout, stderr) => {
				if (error) {
					const detail = binary ? '' : String(stdout || '') + String(stderr || '');
					reject(new Error(`adb ${args.join(' ')} failed: ${error.message}${detail ? ` :: ${detail.trim().slice(0, 400)}` : ''}`));
					return;
				}
				resolve(stdout);
			});
	});
}

async function deviceInfo() {
	const props = {};
	for (const key of ['ro.product.manufacturer', 'ro.product.model', 'ro.build.version.release',
		'ro.build.version.sdk', 'sys.boot_completed', 'ro.product.cpu.abi']) {
		props[key] = String(await adb(['shell', 'getprop', key])).trim();
	}
	const windowSize = String(await adb(['shell', 'wm', 'size'])).trim();
	const foreground = String(await adb(['shell', 'dumpsys', 'activity', 'activities']))
		.split('\n')
		.map(line => line.match(/ResumedActivity[^\n]*?\su\d+\s([A-Za-z0-9_.]+)\/([A-Za-z0-9_.$]+)/))
		.find(Boolean);
	return {
		serial: PINNED_DEVICE || '(auto)',
		manufacturer: props['ro.product.manufacturer'],
		model: props['ro.product.model'],
		androidRelease: props['ro.build.version.release'],
		sdkLevel: Number(props['ro.build.version.sdk']),
		abi: props['ro.product.cpu.abi'],
		bootCompleted: props['sys.boot_completed'] === '1',
		windowSize,
		foregroundApp: foreground ? { packageName: foreground[1], activity: foreground[2] } : null,
	};
}

async function screenshot() {
	const png = await adb(['exec-out', 'screencap', '-p'], { binary: true, timeoutMs: 60000 });
	return png;
}

async function uiTree() {
	const remotePath = '/sdcard/fotolapor-inspector-ui.xml';
	await adb(['shell', 'uiautomator', 'dump', remotePath], { timeoutMs: 60000 });
	const xml = String(await adb(['exec-out', 'cat', remotePath]));
	return xml.slice(xml.indexOf('<?xml'));
}

async function logcat(lines) {
	const requested = Number.isInteger(lines) ? Math.min(Math.max(lines, 1), MAX_LOGCAT_LINES) : 200;
	return String(await adb(['logcat', '-d', '-t', String(requested)], { timeoutMs: 60000 }));
}

const TOOLS = [
	{
		name: 'device_info',
		description: 'Read device identity, boot state, window size, and the foreground activity.',
		inputSchema: { type: 'object', properties: {}, additionalProperties: false },
		run: async () => JSON.stringify(await deviceInfo(), null, 2),
	},
	{
		name: 'screenshot',
		description: 'Capture the current emulator screen as a base64 PNG.',
		inputSchema: { type: 'object', properties: {}, additionalProperties: false },
		run: async () => {
			const png = await screenshot();
			return JSON.stringify({ mimeType: 'image/png', bytes: png.length, base64: png.toString('base64') });
		},
	},
	{
		name: 'ui_tree',
		description: 'Dump the current accessibility hierarchy as uiautomator XML.',
		inputSchema: { type: 'object', properties: {}, additionalProperties: false },
		run: uiTree,
	},
	{
		name: 'logcat',
		description: 'Return the tail of the device log buffer.',
		inputSchema: {
			type: 'object',
			properties: { lines: { type: 'integer', minimum: 1, maximum: MAX_LOGCAT_LINES } },
			additionalProperties: false,
		},
		run: async args => logcat(args && args.lines),
	},
	{
		name: 'foreground_app',
		description: 'Report the foreground package and activity, or null when unknown.',
		inputSchema: { type: 'object', properties: {}, additionalProperties: false },
		run: async () => JSON.stringify((await deviceInfo()).foregroundApp),
	},
];

const ALLOWED = new Map(TOOLS.map(tool => [tool.name, tool]));
const STARTED_AT = Date.now();
const rateBuckets = new Map();

function rateLimited(remoteAddress) {
	const now = Date.now();
	const bucket = rateBuckets.get(remoteAddress) || { count: 0, resetAt: now + 60000 };
	if (now > bucket.resetAt) {
		bucket.count = 0;
		bucket.resetAt = now + 60000;
	}
	bucket.count += 1;
	rateBuckets.set(remoteAddress, bucket);
	return bucket.count > RATE_LIMIT_PER_MINUTE;
}

function secretMatches(provided, expected) {
	if (!expected) return false;
	const left = Buffer.from(String(provided));
	const right = Buffer.from(String(expected));
	return left.length === right.length && crypto.timingSafeEqual(left, right);
}

function tokenMatches(headerValue, token) {
	if (typeof headerValue !== 'string') return false;
	const prefix = 'Bearer ';
	if (!headerValue.startsWith(prefix)) return false;
	return secretMatches(headerValue.slice(prefix.length).trim(), token);
}

function sendJson(res, status, payload) {
	const body = JSON.stringify(payload);
	res.writeHead(status, { 'content-type': 'application/json', 'content-length': Buffer.byteLength(body) });
	res.end(body);
}

async function handleMcp(message) {
	const reply = (result) => ({ jsonrpc: '2.0', id: message.id ?? null, result });
	const fail = (code, text) => ({ jsonrpc: '2.0', id: message.id ?? null, error: { code, message: text } });

	switch (message.method) {
		case 'initialize':
			return reply({
				protocolVersion: '2025-06-18',
				capabilities: { tools: { listChanged: false } },
				serverInfo: { name: 'fotolapor-emulator-inspector', version: '1.0.0' },
			});
		case 'ping':
			return reply({});
		case 'tools/list':
			return reply({
				tools: TOOLS.map(({ name, description, inputSchema }) => ({ name, description, inputSchema })),
			});
		case 'tools/call': {
			const name = message.params && message.params.name;
			const tool = ALLOWED.get(name);
			if (!tool) {
				return fail(-32602, `Tool '${name}' is not exposed by this inspector. Only read-only observation tools are available.`);
			}
			try {
				const text = await tool.run(message.params.arguments || {});
				return reply({ content: [{ type: 'text', text }], isError: false });
			} catch (error) {
				return reply({ content: [{ type: 'text', text: error.message }], isError: true });
			}
		}
		default:
			return fail(-32601, `Method '${message.method}' is not supported.`);
	}
}

async function handleRequest(req, res, token, viewToken) {
	const remote = req.socket.remoteAddress || 'unknown';
	if (rateLimited(remote)) {
		sendJson(res, 429, { error: 'rate limit exceeded' });
		return;
	}

	if (req.method === 'GET' && req.url.split('?')[0] === '/watch') {
		if (viewToken === '') {
			sendJson(res, 404, { error: 'watch page disabled: no view token configured' });
			return;
		}
		const provided = new URL(req.url, 'http://localhost').searchParams.get('view') || '';
		if (!secretMatches(provided, viewToken)) {
			console.log(`watch denied from ${remote}`);
			sendJson(res, 401, { error: 'missing or invalid view token' });
			return;
		}
		try {
			const view = {
				device: await deviceInfo(),
				screenshot: (await screenshot()).toString('base64'),
				logcat: await logcat(120),
			};
			const origin = `https://${req.headers.host || 'fotolapor-ws'}`;
			const html = renderWatchPage(view, origin);
			res.writeHead(200, {
				'content-type': 'text/html; charset=utf-8',
				'content-length': Buffer.byteLength(html),
				'cache-control': 'no-store',
				'referrer-policy': 'no-referrer',
			});
			res.end(html);
			console.log(`watch served to ${remote}`);
		} catch (error) {
			sendJson(res, 503, { error: error.message });
		}
		return;
	}

	if (req.url === '/health') {
		let reachable = true;
		let detail = '';
		try {
			await adb(['shell', 'getprop', 'sys.boot_completed'], { timeoutMs: 10000 });
		} catch (error) {
			reachable = false;
			detail = error.message;
		}
		sendJson(res, 200, { ok: reachable, uptimeSeconds: Math.floor((Date.now() - STARTED_AT) / 1000), deviceReachable: reachable, detail });
		return;
	}
	if (!tokenMatches(req.headers.authorization, token)) {
		sendJson(res, 401, { error: 'missing or invalid bearer token' });
		return;
	}

	if (req.method === 'GET' && req.url === '/snapshot') {
		try {
			const info = await deviceInfo();
			const png = await screenshot();
			const tree = await uiTree();
			const logs = await logcat(120);
			sendJson(res, 200, {
				device: info,
				screenshot: { mimeType: 'image/png', bytes: png.length, base64: png.toString('base64') },
				uiTree: tree,
				logcat: logs,
			});
		} catch (error) {
			sendJson(res, 503, { error: error.message });
		}
		return;
	}

	if (req.method === 'POST' && req.url === '/mcp') {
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
		req.on('end', async () => {
			let message;
			try {
				message = JSON.parse(Buffer.concat(chunks).toString('utf8'));
			} catch {
				sendJson(res, 400, { jsonrpc: '2.0', id: null, error: { code: -32700, message: 'invalid JSON' } });
				return;
			}
			if (!message || typeof message.method !== 'string') {
				sendJson(res, 400, { jsonrpc: '2.0', id: null, error: { code: -32600, message: 'invalid JSON-RPC request' } });
				return;
			}
			if (message.id === undefined || message.id === null) {
				res.writeHead(202).end();
				return;
			}
			const response = await handleMcp(message);
			sendJson(res, 200, response);
		});
		return;
	}

	sendJson(res, 404, { error: 'not found' });
}

function main() {
	let options;
	let token;
	let viewToken;
	try {
		options = readArgs(process.argv);
		token = loadToken();
		viewToken = loadViewToken();
	} catch (error) {
		console.error(error.message);
		process.exit(1);
	}
	const loopback = options.host === '127.0.0.1' || options.host === '::1' || options.host === 'localhost';
	if (!loopback && !options.allowPublic) {
		console.error(`Refusing to bind ${options.host} without --allow-public. Use --host 127.0.0.1 or pass --allow-public behind an authenticated tunnel.`);
		process.exit(1);
	}

	const server = http.createServer((req, res) => {
		handleRequest(req, res, token, viewToken).catch(error => sendJson(res, 500, { error: error.message }));
	});
	server.listen(options.port, options.host, () => {
		console.log(`fotolapor emulator inspector listening on http://${options.host}:${options.port} (device: ${PINNED_DEVICE || 'auto'})`);
		console.log(`exposed tools: ${TOOLS.map(tool => tool.name).join(', ')}`);
		console.log(`browser watch page: ${viewToken ? 'enabled at /watch?view=<view token>' : 'disabled (no view token)'}`);
	});
}

main();
