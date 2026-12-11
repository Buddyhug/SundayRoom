"""Start a private Sunday Room on your home Wi-Fi. Requires Python 3."""
import json
import secrets
import socket
import threading
from collections import deque
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from pathlib import Path
from urllib.parse import urlsplit, parse_qs

HTML = Path(__file__).with_name('SundayRoom.html').read_bytes()
TOKEN = secrets.token_hex(16)
events = deque(maxlen=500)
lock = threading.Lock()

class Handler(BaseHTTPRequestHandler):
    def log_message(self, *args):
        pass

    def respond(self, status, payload=b'', mime='application/json'):
        self.send_response(status)
        self.send_header('Content-Type', mime)
        self.send_header('Cache-Control', 'no-store')
        self.send_header('Referrer-Policy', 'no-referrer')
        self.send_header('Content-Length', str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def route(self):
        url = urlsplit(self.path)
        query = parse_qs(url.query)
        if query.get('room') != [TOKEN]:
            return '', {}
        return url.path, query

    def do_GET(self):
        path, query = self.route()
        if path == '/':
            return self.respond(200, HTML, 'text/html; charset=utf-8')
        if path != '/api':
            return self.respond(404)
        try:
            cursor = int(query.get('after', ['0'])[0])
        except ValueError:
            return self.respond(400)
        with lock:
            batch = [e for e in events if e['id'] > cursor]
        self.respond(200, json.dumps(batch).encode())

    def do_POST(self):
        if self.route()[0] != '/api':
            return self.respond(404)
        try:
            size = int(self.headers.get('Content-Length', '0'))
            if not 0 < size <= 8192:
                return self.respond(413)
            item = json.loads(self.rfile.read(size))
            if item['league'] not in (0, 1):
                raise ValueError()
            for key, limit in [('msg', 650), ('client', 64), ('author', 40)]:
                if not isinstance(item[key], str) or not 0 < len(item[key]) <= limit:
                    raise ValueError()
            event = {key:item[key] for key in ('league','author','msg','client')}
            event['play'] = item.get('play') is True
        except (ValueError, TypeError, KeyError):
            return self.respond(400)
        with lock:
            event['id'] = events[-1]['id']+1 if events else 1
            events.append(event)
        self.respond(201,b'{}')

if __name__ == '__main__':
    server = ThreadingHTTPServer(('', 0), Handler)
    with socket.socket(socket.AF_INET, socket.SOCK_DGRAM) as sock:
        try:
            sock.connect(('192.0.2.1', 9))
            host = sock.getsockname()[0]
        except OSError:
            host = socket.gethostbyname(socket.gethostname())
    print(f'Open on your home network: http://{host}:{server.server_port}/?room={TOKEN}', flush=True)
    print('In the game view, open Phone chat and scan the code. Ctrl+C ends the room.', flush=True)
    try:
        server.serve_forever()
    except KeyboardInterrupt:
        server.server_close()
