"""Headless FigCraft MCP driver (stdio JSON-RPC) for OMP protocol work.

Usage:
    d = FigCraftMCP(repo)          # spawns figcraft-cli mcp headless
    d.open(path)                   # open_file -> document id
    nid = d.create(doc, type, **kw)
    d.set(doc, [ids], props)
    png = d.screenshot(doc, ids)   # bytes
    d.save(doc, path)
    d.close()
"""
import subprocess, json, threading, queue, base64, sys


class FigCraftMCP:
    def __init__(self, cwd):
        self.p = subprocess.Popen(
            [r'C:/Program Files/ArtCraft/FigCraft/figcraft-cli.exe', 'mcp',
             '--automation-read-root', cwd.rstrip('/') + '/figcraft-mcp-test',
             '--automation-write-root', cwd.rstrip('/') + '/figcraft-mcp-test'],
            stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.DEVNULL,
            text=True, bufsize=1)
        self.q = queue.Queue()
        self.t = threading.Thread(target=self._reader, daemon=True)
        self.t.start()
        self.seq = 0
        self._call_raw(1, 'initialize', {'protocolVersion': '2024-11-05', 'capabilities': {}, 'clientInfo': {'name': 'omp-protocol', 'version': '1'}})
        self._notify('notifications/initialized')
        self.results = {}

    def _reader(self):
        for line in self.p.stdout:
            try:
                self.q.put(json.loads(line))
            except Exception:
                pass

    def _notify(self, method):
        self.p.stdin.write(json.dumps({'jsonrpc': '2.0', 'method': method}) + '\n')
        self.p.stdin.flush()

    def _call_raw(self, i, method, params):
        self.p.stdin.write(json.dumps({'jsonrpc': '2.0', 'id': i, 'method': method, 'params': params}) + '\n')
        self.p.stdin.flush()
        return self._wait(i)

    def _wait(self, i, timeout=60):
        import time
        end = time.time() + timeout
        while time.time() < end:
            try:
                m = self.q.get(timeout=max(0.1, end - time.time()))
            except queue.Empty:
                break
            if m.get('id') == i:
                return m
        raise TimeoutError(f'no response for id={i}')

    def call(self, name, args, timeout=60):
        self.seq += 1
        r = self._call_raw(100 + self.seq, 'tools/call', {'name': name, 'arguments': args})
        # _call_raw already waited; but our wait consumed until matching id
        res = r.get('result', r)
        content = res.get('content', []) if isinstance(res, dict) else []
        texts = [c.get('text', '') for c in content if c.get('type') == 'text']
        joined = '\n'.join(texts)
        try:
            return json.loads(joined) if joined.strip().startswith('{') else joined
        except Exception:
            return joined

    def open(self, path):
        r = self.call('open_file', {'path': path})
        doc = r.get('document', {}) if isinstance(r, dict) else {}
        return doc.get('id'), r

    def create(self, doc, type_, **kw):
        args = {'type': type_, 'document': doc}
        args.update(kw)
        return self.call('create_node', args)

    def set(self, doc, ids, props):
        return self.call('set_properties', {'document': doc, 'ids': ids, 'props': props})

    def run(self, doc, command, params):
        return self.call('run_command', {'document': doc, 'command': command, 'params': params})

    def screenshot(self, doc, ids, timeout=60):
        self.seq += 1
        r = self._call_raw(900 + self.seq, 'tools/call', {'name': 'screenshot', 'arguments': {'document': doc, 'ids': ids}})
        res = r.get('result', {})
        for c in res.get('content', []):
            if c.get('type') == 'image' and c.get('data'):
                return base64.b64decode(c['data'])
        raise RuntimeError(f'no image in screenshot result: {str(res)[:300]}')

    def save(self, doc, path):
        return self.call('save_file', {'document': doc, 'path': path})

    def close(self):
        try:
            self.p.stdin.close()
        except Exception:
            pass
        try:
            self.p.kill()
        except Exception:
            pass
