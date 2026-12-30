"""Run on a fresh disposable debug install with its instrumentation APK installed."""

from http.cookies import SimpleCookie
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
import secrets
import subprocess
import threading


class Fixture(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def respond(self, data, mime='text/plain', cookies=(), cache='no-store'):
        body = data.encode()
        self.send_response(200)
        self.send_header('Content-Type', mime)
        self.send_header('Cache-Control', cache)
        self.send_header('Content-Length', str(len(body)))
        for cookie in cookies:
            self.send_header('Set-Cookie', cookie)
        self.end_headers()
        self.wfile.write(body)

    def account(self):
        token = SimpleCookie(self.headers.get('Cookie', '')).get('login')
        return self.server.accounts.get(token.value, '') if token else ''

    def do_POST(self):
        if self.path == '/logout':
            account = ''
            token = ''
            age = 0
        elif self.path in ('/login/A', '/login/B'):
            account = self.path[-1]
            token = secrets.token_hex(16)
            self.server.accounts[token] = account
            age = 3600
        else:
            self.send_error(404)
            return
        attrs = f'; Max-Age={age}; Path=/; SameSite=Strict'
        self.respond('', cookies=[f'profile={account}{attrs}', f'login={token}; HttpOnly{attrs}'])

    def do_GET(self):
        if self.path.startswith('/probe?step='):
            self.respond(Path(__file__).with_name('probe.html').read_text(), 'text/html')
        elif self.path == '/whoami':
            self.respond(self.account())
        elif self.path == '/http-cache':
            account = self.account()
            self.server.cache_requests.append(account)
            if self.server.cache_requests.count(account) != 1:
                self.send_error(409, 'Expected an HTTP cache hit')
                return
            if account:
                self.respond(account, cache='private, max-age=3600')
            else:
                self.respond('cleared')
        elif self.path == 'http://page.invalid/probe':
            self.server.proxy_requests.append(self.path)
            self.respond('<script src="http://asset.invalid/check.js"></script>', 'text/html')
        elif self.path == 'http://asset.invalid/check.js':
            self.server.proxy_requests.append(self.path)
            self.respond("document.title = 'SHS:pass-10';", 'text/javascript')
        elif self.path in ('/worker/A.js', '/worker/B.js'):
            account = self.path[-4]
            self.respond(f"self.onmessage = e => e.ports[0].postMessage('{account}');", 'text/javascript')
        else:
            self.send_error(404)


def fixture():
    server = ThreadingHTTPServer(('127.0.0.1', 0), Fixture)
    server.accounts = {}
    server.cache_requests = []
    server.proxy_requests = []
    threading.Thread(target=server.serve_forever, daemon=True).start()
    return server


def adb(*args):
    return subprocess.check_output(['adb', *args], text=True, timeout=90).strip()


def main():
    run = secrets.token_hex(8)
    with fixture() as server:
        port = int(adb('reverse', 'tcp:0', f'tcp:{server.server_port}'))
        try:
            for step in range(11):
                result = adb('shell', 'am', 'instrument', '-w', '-r', '-e', 'run', run,
                             '-e', 'port', str(port), '-e', 'step', str(step),
                             'de.baumann.browser.test/de.baumann.browser.IsolationRunner')
                print(result)
                if (f'INSTRUMENTATION_RESULT: passed={run}-{step}' not in result.splitlines()
                        or 'INSTRUMENTATION_CODE: -1' not in result.splitlines()):
                    raise RuntimeError(f'Isolation step {step} failed')
                adb('shell', 'am', 'force-stop', 'de.baumann.browser')
            if server.cache_requests != ['A', 'B', '']:
                raise RuntimeError('Expected two cache fills, then one miss after clearing A')
            if server.proxy_requests != ['http://page.invalid/probe', 'http://asset.invalid/check.js']:
                raise RuntimeError('Missing proxy hostname for navigation or subresource')
        finally:
            adb('reverse', '--remove', f'tcp:{port}')
            server.shutdown()
    print('WebView A/B probes passed')


if __name__ == '__main__':
    main()
