"""Bounded measurement service. TLS terminates here; no request/access logging."""
import hashlib
import hmac
import http.server
import json
import os
import secrets
import socketserver
import ssl
import struct
import threading
import time

PACKET_SIZE = 128
DOWNLOAD_SIZE = 262144


class Budget:
    """Global bound also prevents unbounded per-source state and spoofed-IP bypass."""
    def __init__(self, limit, clock=time.monotonic):
        self.limit, self.clock = limit, clock
        self.start, self.used = clock(), 0
        self.lock = threading.Lock()

    def allow(self, amount=1):
        with self.lock:
            now = self.clock()
            if now - self.start >= 60:
                self.start, self.used = now, 0
            if amount < 0 or self.used + amount > self.limit:
                return False
            self.used += amount
            return True


class Protocol:
    def __init__(self, secret, clock=time.time):
        if len(secret) < 32:
            raise ValueError('secret must contain at least 32 bytes')
        self.secret, self.clock = secret, clock

    def issue(self):
        # 8-byte expiry + 16-byte random session + 32-byte MAC.
        body = struct.pack('!Q', int(self.clock()) + 60) + secrets.token_bytes(16)
        return body + hmac.digest(self.secret, body, 'sha256')

    def echo(self, packet):
        if len(packet) != PACKET_SIZE:
            return None
        body, signature = packet[:24], packet[24:56]
        expiry = struct.unpack('!Q', body[:8])[0]
        now = self.clock()
        if not now <= expiry <= now + 61:
            return None
        if not hmac.compare_digest(signature, hmac.digest(self.secret, body, 'sha256')):
            return None
        # No destination argument: reply only to sender, and never amplify bytes.
        return packet


def serve():
    access = os.environ['MEASUREMENT_ACCESS_TOKEN']
    if len(access) < 32:
        raise ValueError('access token too short')
    protocol = Protocol(secrets.token_bytes(32))  # Restart invalidates old sessions.
    sessions, downloads, packets = Budget(60), Budget(16 * DOWNLOAD_SIZE), Budget(1200)
    payload = secrets.token_bytes(DOWNLOAD_SIZE)  # Incompressible; fixed global memory cost.

    class Handler(http.server.BaseHTTPRequestHandler):
        server_version = 'Measurement/1'
        sys_version = ''

        def log_message(self, *args):
            pass

        def setup(self):
            super().setup()
            self.connection.settimeout(5)

        def do_GET(self):
            supplied = self.headers.get('Authorization', '')
            if not hmac.compare_digest(supplied.encode(), ('Bearer ' + access).encode()):
                self.send_error(401)
                return
            if self.headers.get('Transfer-Encoding') or self.headers.get('Content-Length', '0') != '0':
                self.send_error(400)
                return
            if self.path == '/v1/session' and sessions.allow():
                data = json.dumps({'version': 1, 'token': protocol.issue().hex(),
                                   'packetBytes': PACKET_SIZE, 'maxPackets': 20,
                                   'expiresInSeconds': 60}).encode()
                content_type = 'application/json'
            elif self.path == '/v1/download' and downloads.allow(DOWNLOAD_SIZE):
                data, content_type = payload, 'application/octet-stream'
            else:
                self.send_error(429 if self.path in ('/v1/session', '/v1/download') else 404)
                return
            self.send_response(200)
            self.send_header('Content-Type', content_type)
            self.send_header('Content-Length', str(len(data)))
            self.send_header('Cache-Control', 'no-store, no-transform')
            self.send_header('Content-Encoding', 'identity')
            self.send_header('X-Content-SHA256', hashlib.sha256(data).hexdigest())
            self.end_headers()
            self.wfile.write(data)

    class Echo(socketserver.BaseRequestHandler):
        def handle(self):
            packet, sock = self.request
            if not packets.allow():
                return
            response = protocol.echo(packet)
            if response is not None:
                sock.sendto(response, self.client_address)

    # Sequential servers intentionally cap concurrency. Use a dedicated measurement host.
    udp = socketserver.UDPServer(('0.0.0.0', int(os.environ.get('MEASUREMENT_UDP_PORT', '9443'))), Echo)
    threading.Thread(target=udp.serve_forever, daemon=True).start()
    context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.minimum_version = ssl.TLSVersion.TLSv1_2
    context.load_cert_chain(os.environ['MEASUREMENT_TLS_CERT'], os.environ['MEASUREMENT_TLS_KEY'])
    class TLSServer(http.server.HTTPServer):
        def get_request(self):
            connection, address = self.socket.accept()
            connection.settimeout(5)
            try:
                return context.wrap_socket(connection, server_side=True), address
            except Exception:
                connection.close()
                raise

    http = TLSServer(('0.0.0.0', int(os.environ.get('MEASUREMENT_TLS_PORT', '9443'))), Handler)
    try:
        http.serve_forever()
    finally:
        http.server_close()
        udp.shutdown()
        udp.server_close()


if __name__ == '__main__':
    serve()
