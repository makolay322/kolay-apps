#!/usr/bin/env python3
"""Fake desktop peer for Kolay Link, written from docs/link/PROTOCOL.md (not from the app code).

Needs the openssl CLI; `serve` also needs pyOpenSSL (stdlib ssl cannot accept an unknown
self-signed client certificate). State (key, certificate, pinned phone) lives in --dir.

  peer.py vectors                      print the protocol test vectors
  peer.py serve --dir D [--pair ok|reject|badcode]
  peer.py probe --dir D HOST:PORT      connect as an (unpaired) client, for negative tests

While serving, lines on stdin control it: `send TEXT` (queue a clipboard item),
`sendbig N`, `unpair`, `raw HEX` (next session answers with these bytes).
File commands: file PATH, badfile path|size|type|short|extra|id, reject (next upload).
Uploads land in D/Downloads. Notification content is never printed.
Received clipboard text is printed only as length and SHA-256 prefix.
"""
from pathlib import Path
import tempfile, unicodedata
import argparse, hashlib, json, os, secrets, select, socket, ssl, struct, subprocess, sys, time

PRE_LIMIT, LIMIT, TEXT_LIMIT, TTL = 4096, 2 * 1024 * 1024, 262144, 120
FILE_LIMIT = 64 * 1024 * 1024


def validate(name, size):
    if (type(size) is not int or not 0 <= size <= FILE_LIMIT or not isinstance(name, str)
            or not name.strip() or name.strip() != name or name.startswith(".") or name.endswith(".")
            or len(name.encode()) > 180 or any(ch in '/\\:*?"<>|' or
                unicodedata.category(ch) in ("Cc", "Cf") for ch in name)):
        raise ValueError("invalid file")


def sha(*parts):
    return hashlib.sha256(b"".join(parts)).digest()


def commit(fp_p, fp_d, n_p):
    return sha(b"kolaylink-commit-v1", fp_p, fp_d, n_p)


def code(fp_p, fp_d, n_p, n_d):
    d = sha(b"kolaylink-code-v1", fp_p, fp_d, n_p, n_d)
    return "%06d" % (int.from_bytes(d[:8], "big") % 1000000)


def frame(msg):
    body = json.dumps(msg, separators=(",", ":"), ensure_ascii=False).encode()
    return struct.pack(">I", len(body)) + body


def vectors():
    fp_p, fp_d = sha(b"phone-certificate"), sha(b"desktop-certificate")
    n_p, n_d = bytes(range(32)), bytes(range(32, 64))
    return [("fpP", fp_p.hex()), ("fpD", fp_d.hex()),
            ("commit", commit(fp_p, fp_d, n_p).hex()), ("kod", code(fp_p, fp_d, n_p, n_d)),
            ('çerçeve {"type":"pull"}', frame({"type": "pull"}).hex())]


def say(*a):
    print(*a, flush=True)


class Conn:
    def __init__(self, sock):
        self.sock, self.limit = sock, PRE_LIMIT

    def _exact(self, n, deadline):
        data = b""
        while len(data) < n:
            if not (hasattr(self.sock, "pending") and self.sock.pending()):
                left = deadline - time.time()
                if left <= 0 or not select.select([self.sock], [], [], left)[0]:
                    raise TimeoutError("read timeout")
            try:
                chunk = self.sock.recv(n - len(data))
            except Exception as e:
                if type(e).__name__ == "WantReadError":
                    continue
                raise ConnectionError(type(e).__name__)
            if not chunk:
                raise ConnectionError("closed")
            data += chunk
        return data

    def read(self, timeout=10):
        deadline = time.time() + timeout
        n = struct.unpack(">I", self._exact(4, deadline))[0]
        if not 0 < n <= self.limit:
            raise ValueError("bad length %d" % n)
        msg = json.loads(self._exact(n, deadline).decode("utf-8"))
        if not isinstance(msg, dict) or not isinstance(msg.get("type"), str):
            raise ValueError("bad message")
        return msg

    def send(self, msg):
        self.write(frame(msg))

    def write(self, data):
        from OpenSSL import SSL
        deadline = time.monotonic() + 10
        while data:
            try:
                data = data[self.sock.send(data):]
            except SSL.WantWriteError:
                if not select.select([], [self.sock], [], max(0, deadline - time.monotonic()))[1]:
                    raise TimeoutError("write")

    def expect_id(self, kind, ident):
        if self.expect(kind).get("id") != ident:
            raise ValueError("wrong id")

    def expect(self, kind, timeout=10):
        msg = self.read(timeout)
        if msg["type"] != kind:
            raise ValueError("expected %s got %s %s" % (kind, msg["type"], msg.get("code", "")))
        return msg


def identity(d, name="desktop"):
    os.makedirs(d, mode=0o700, exist_ok=True)
    crt, key = os.path.join(d, name + ".crt"), os.path.join(d, name + ".key")
    if not os.path.exists(crt):
        subprocess.run(["openssl", "req", "-x509", "-newkey", "ec", "-pkeyopt",
                        "ec_paramgen_curve:prime256v1", "-nodes", "-days", "3650", "-sha256",
                        "-subj", "/CN=Kolay Link", "-keyout", key, "-out", crt],
                       check=True, capture_output=True)
        os.chmod(key, 0o600)
    with open(crt) as f:
        return crt, key, ssl.PEM_cert_to_DER_cert(f.read())


class Server:
    def __init__(self, d, pair):
        from OpenSSL import SSL
        self.SSL, self.pair = SSL, pair
        self.crt, self.key, self.der = identity(d)
        self.pin_path = os.path.join(d, "phone.der")
        self.pending = None
        self.raw = self.file = self.fault = None
        self.reject = False
        self.downloads = Path(d) / "Downloads"
        self.downloads.mkdir(exist_ok=True)
        self.ctx = SSL.Context(SSL.TLS_SERVER_METHOD)
        self.ctx.set_min_proto_version(SSL.TLS1_2_VERSION)
        self.ctx.use_certificate_file(self.crt)
        self.ctx.use_privatekey_file(self.key)
        # Any certificate passes TLS; the pin is checked on the DER bytes afterwards.
        self.ctx.set_verify(SSL.VERIFY_PEER | SSL.VERIFY_FAIL_IF_NO_PEER_CERT, lambda *a: True)
        self.ctx.set_session_cache_mode(SSL.SESS_CACHE_OFF)

    def pin(self):
        try:
            with open(self.pin_path, "rb") as f:
                return f.read()
        except FileNotFoundError:
            return None

    def handle(self, raw):
        from OpenSSL import crypto
        sock = self.SSL.Connection(self.ctx, raw)
        sock.set_accept_state()
        deadline = time.time() + 10
        while True:
            try:
                sock.do_handshake()
                break
            except self.SSL.WantReadError:
                if not select.select([sock], [], [], max(0, deadline - time.time()))[0]:
                    raise TimeoutError("handshake")
        cert = sock.get_peer_certificate(as_cryptography=False)
        peer = crypto.dump_certificate(crypto.FILETYPE_ASN1, cert)
        say("tls", sock.get_protocol_version_name())
        c = Conn(sock)
        try:
            self.talk(c, peer)
        finally:
            try:
                sock.shutdown()
            except Exception:
                pass

    def talk(self, c, peer):
        hello = c.expect("hello")
        if type(hello.get("protocol")) is not int or hello["protocol"] != 1:
            c.send({"type": "error", "code": "version"})
            return say("rejected: version")
        intent = hello.get("intent")
        capabilities = hello.get("capabilities")
        if (intent not in ("session", "pair") or not isinstance(capabilities, list)
                or not all(isinstance(item, str) for item in capabilities)):
            raise ValueError("invalid hello")
        known = peer == self.pin()
        if self.raw is not None and known:
            data, self.raw = self.raw, None
            c.sock.sendall(data)
            say("sent raw bytes", len(data))
            time.sleep(1)
            return
        if intent == "pair" and self.pair is None:
            c.send({"type": "error", "code": "not_pairing"})
            return say("rejected: not_pairing")
        if intent != "pair" and not known:
            c.send({"type": "error", "code": "unpaired"})
            return say("rejected: unpaired certificate")
        c.send({"type": "hello", "protocol": 1, "capabilities": ["clipboard", "notification", "file"], "name": "peer.py"})
        if intent == "pair":
            return self.do_pair(c, peer)
        c.limit = LIMIT
        msg = c.read()
        kind = msg["type"]
        feature = {"pull_file": "file", "clip": "clipboard", "pull": "clipboard"}.get(kind, kind)
        if kind != "unpair" and feature not in capabilities:
            return c.send({"type": "error", "code": "bad_message"})
        ident = msg.get("id")
        if kind in ("notification", "clip", "file") and (
                not isinstance(ident, str) or not 2 <= len(ident.encode("utf-16-le")) <= 128):
            raise ValueError("invalid id")
        if kind == "notification":
            for key, limit in (("package", 255), ("title", 256), ("body", 2048)):
                if not isinstance(msg[key], str) or len(msg[key].encode("utf-16-le")) > limit * 2:
                    raise ValueError("invalid notification")
            if not msg["package"] or not (msg["title"].strip() or msg["body"].strip()):
                raise ValueError("empty notification")
            c.send({"type": "ack", "id": ident})
            say("received notification", len(msg["title"]), len(msg["body"]))
        elif kind == "file":
            if self.reject:
                self.reject = False
                say("rejected upload")
                return c.send({"type": "error", "code": "rejected"})
            name, size = msg["filename"], msg["size"]
            validate(name, size)
            dest = self.downloads / name
            if dest.exists():
                return c.send({"type": "error", "code": "rejected"})
            with tempfile.NamedTemporaryFile(dir=self.downloads) as out:
                c.send({"type": "ready", "id": ident})
                deadline = time.time() + 180
                left = size
                while left:
                    data = c._exact(min(65536, left), min(deadline, time.time() + 10))
                    out.write(data)
                    left -= len(data)
                c.expect_id("end", ident)
                out.flush()
                os.link(out.name, dest)
            c.send({"type": "ack", "id": ident})
            say("received file", size)
        elif kind == "pull_file":
            self.deliver(c)
        elif kind == "clip":
            text = msg["text"].encode()
            if not 0 < len(text) <= TEXT_LIMIT:
                raise ValueError("text size")
            c.send({"type": "ack", "id": msg["id"]})
            say("received clip len=%d sha=%s" % (len(text), sha(text).hex()[:16]))
        elif kind == "pull":
            if self.pending and time.time() - self.pending[2] <= TTL:
                ident, text, _ = self.pending
                c.send({"type": "clip", "id": ident, "text": text})
                if c.expect("ack").get("id") == ident:
                    self.pending = None
                    say("delivered", len(text))
            else:
                c.send({"type": "empty"})
                say("pull: empty")
        elif kind == "unpair":
            c.send({"type": "ack", "id": ""})
            self.file = self.pending = None
            os.remove(self.pin_path)
            say("unpaired by phone")
        else:
            c.send({"type": "error", "code": "bad_message"})
            say("bad message")

    def deliver(self, c):
        ident = secrets.token_hex(8)
        fault, self.fault = self.fault, None
        if fault:
            name = "../invalid" if fault == "path" else "test.bin"
            size = {"size": FILE_LIMIT + 1, "type": "1"}.get(fault, 1)
            c.send({"type": "file", "filename": name, "size": size, "id": ident})
            c.expect_id("ready", ident)
            if fault != "short":
                c.write(b"xx" if fault == "extra" else b"x")
                c.send({"type": "end", "id": "wrong" if fault == "id" else ident})
            return say("sent bad file", fault)
        if not self.file or time.monotonic() - self.file[1] > TTL:
            return c.send({"type": "empty"})
        path = self.file[0]
        with path.open("rb") as source:
            size = os.fstat(source.fileno()).st_size
            validate(path.name, size)
            c.send({"type": "file", "filename": path.name, "size": size, "id": ident})
            c.expect_id("ready", ident)
            deadline = time.monotonic() + 180
            left = size
            while left:
                chunk = source.read(min(65536, left))
                if not chunk or time.monotonic() > deadline:
                    raise ValueError("incomplete")
                c.write(chunk)
                left -= len(chunk)
            if source.read(1):
                raise ValueError("size changed")
            c.send({"type": "end", "id": ident})
            c.expect_id("ack", ident)
            self.file = None
            say("delivered file", size)

    def do_pair(self, c, peer):
        fp_p, fp_d = sha(peer), sha(self.der)
        given = bytes.fromhex(c.expect("pair_commit")["commit"])
        n_d = secrets.token_bytes(32)
        c.send({"type": "pair_nonce", "nonce": n_d.hex()})
        n_p = bytes.fromhex(c.expect("pair_reveal")["nonce"])
        if len(n_p) != 32 or commit(fp_p, fp_d, n_p) != given:
            c.send({"type": "error", "code": "bad_message"})
            return say("commit mismatch")
        value = code(fp_p, fp_d, n_p, n_d)
        mode, self.pair = self.pair, None
        if mode == "badcode":
            value = "%06d" % ((int(value) + 1) % 1000000)
        say("code", value)
        if mode == "reject":
            time.sleep(3)
            c.send({"type": "error", "code": "rejected"})
            return say("rejected by desktop user")
        c.send({"type": "pair_confirm"})
        msg = c.read(60)
        if msg["type"] == "pair_confirm" and mode == "ok":
            self.file = self.pending = None
            with open(self.pin_path, "wb") as f:
                f.write(peer)
            say("paired")
        else:
            say("pairing aborted:", msg.get("code", msg["type"]))

    def command(self, line):
        cmd, _, arg = line.rstrip("\n").partition(" ")
        if cmd == "file":
            path = Path(arg)
            validate(path.name, path.stat().st_size)
            if not path.is_file():
                raise ValueError("not a file")
            self.file = path, time.monotonic()
        elif cmd == "badfile" and arg in ("path", "size", "type", "short", "extra", "id"):
            self.fault = arg
        elif cmd == "reject":
            self.reject = True
        elif cmd == "send":
            self.pending = (secrets.token_hex(8), arg, time.time())
        elif cmd == "sendbig":
            if not 0 <= int(arg) <= LIMIT:
                raise ValueError("invalid length")
            self.pending = (secrets.token_hex(8), "a" * int(arg), time.time())
        elif cmd == "raw":
            self.raw = bytes.fromhex(arg)
        elif cmd == "unpair" and os.path.exists(self.pin_path):
            self.file = self.pending = None
            os.remove(self.pin_path)
        say("ok", cmd)

    def serve(self, host, port):
        with socket.create_server((host, port)) as s:
            say("listening", port, "fp", sha(self.der).hex()[:16])
            sources = [s, sys.stdin]
            while True:
                if self.pending and time.time() - self.pending[2] >= TTL:
                    self.pending = None
                if self.file and time.monotonic() - self.file[1] >= TTL:
                    self.file = None
                for ready in select.select(sources, [], [], 1)[0]:
                    if ready is sys.stdin:
                        line = sys.stdin.readline()
                        if line:
                            try:
                                self.command(line)
                            except (OSError, ValueError):
                                say("invalid input")
                        else:
                            sources.remove(sys.stdin)
                        continue
                    raw = s.accept()[0]
                    raw.setblocking(False)
                    try:
                        self.handle(raw)
                    except Exception as e:
                        say("connection failed:", type(e).__name__)
                    finally:
                        raw.close()


def probe(d, address):
    crt, key, _ = identity(d, "stranger")
    ctx = ssl.create_default_context()
    ctx.check_hostname, ctx.verify_mode = False, ssl.CERT_NONE
    ctx.load_cert_chain(crt, key)
    host, port = address.rsplit(":", 1)
    with socket.create_connection((host, int(port)), 5) as raw, ctx.wrap_socket(raw) as sock:
        c = Conn(sock)
        c.send({"type": "hello", "protocol": 1, "capabilities": [], "name": "x", "intent": "session"})
        say(c.read())


def main():
    p = argparse.ArgumentParser()
    p.add_argument("mode", choices=["vectors", "serve", "probe"])
    p.add_argument("address", nargs="?")
    p.add_argument("--dir")
    p.add_argument("--host", default="127.0.0.1", help="use 0.0.0.0 to accept a phone on the LAN")
    p.add_argument("--port", type=int, default=47821)
    p.add_argument("--pair", choices=["ok", "reject", "badcode"])
    a = p.parse_args()
    if a.mode == "vectors":
        for k, v in vectors():
            say(k, "=", v)
    elif not a.dir:
        p.error("--dir is required")
    elif a.mode == "serve":
        Server(a.dir, a.pair).serve(a.host, a.port)
    else:
        probe(a.dir, a.address)


if __name__ == "__main__":
    main()
