#!/usr/bin/env python3
"""Controllable local HTTP/1.1 server for P0 verification.

Routes:
  GET /                      -> html/index.html ({{ORIGIN}} replaced)
  GET /archives/900001[/]    -> html/detail.html ({{ORIGIN}} replaced)
  GET /__health              -> 200 {"ok": true}
  GET <static media>         -> bytes with Range 206 support

Control JSON (re-read on every request):
  {"throttleKbps": 90}                                 # KB/s (KiB/s), only applied to .mp4 and .ts
  {"failStatus": 503, "failPrefix": "/media/"}         # inject HTTP status for matching prefix
  {"failPathsOnce": ["/media/hls/seg_001.ts"]}          # fail each listed path once with 503

Every request appends one JSON line to --log (and to server.request_records):
  {"ts", "method", "path", "range", "status", "expected", "sent", "clientAborted"}
"""

from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import re
import signal
import socket
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from typing import Any
from urllib.parse import unquote, urlsplit


CONTENT_TYPES = {
    ".jpg": "image/jpeg",
    ".jpeg": "image/jpeg",
    ".png": "image/png",
    ".m3u8": "application/vnd.apple.mpegurl",
    ".ts": "video/mp2t",
    ".mp4": "video/mp4",
    ".bin": "application/octet-stream",
    ".html": "text/html; charset=utf-8",
}

RANGE_RE = re.compile(r"^bytes=(\d+)-(\d*)$")


class P0HTTPServer(ThreadingHTTPServer):
    allow_reuse_address = True
    daemon_threads = True
    block_on_close = False

    def __init__(
        self,
        server_address: tuple[str, int],
        fixture_dir: str,
        log_path: str | None = None,
        control_path: str | None = None,
    ) -> None:
        self.fixture_root = os.path.realpath(fixture_dir)
        self.log_path = os.path.abspath(log_path) if log_path else None
        self.control_path = os.path.abspath(control_path) if control_path else None
        self.request_records: list[dict[str, Any]] = []
        self._log_lock = threading.Lock()
        self._records_lock = threading.Lock()
        self._failed_once: set[str] = set()
        self._sockets_lock = threading.Lock()
        self._live_sockets: set[socket.socket] = set()
        super().__init__(server_address, P0RequestHandler)

    @property
    def origin(self) -> str:
        port = self.server_address[1]
        return f"http://127.0.0.1:{port}"

    def record_socket_open(self, sock: socket.socket) -> None:
        with self._sockets_lock:
            self._live_sockets.add(sock)

    def record_socket_close(self, sock: socket.socket) -> None:
        with self._sockets_lock:
            self._live_sockets.discard(sock)

    def append_record(self, record: dict[str, Any]) -> None:
        with self._records_lock:
            self.request_records.append(record)
        if self.log_path:
            line = json.dumps(record, ensure_ascii=False) + "\n"
            with self._log_lock:
                parent = os.path.dirname(self.log_path)
                if parent:
                    os.makedirs(parent, exist_ok=True)
                with open(self.log_path, "a", encoding="utf-8") as fh:
                    fh.write(line)
                    fh.flush()

    def get_records(self) -> list[dict[str, Any]]:
        with self._records_lock:
            return list(self.request_records)

    def record_count(self) -> int:
        with self._records_lock:
            return len(self.request_records)

    def read_control(self) -> dict[str, Any]:
        if not self.control_path or not os.path.isfile(self.control_path):
            return {}
        try:
            with open(self.control_path, "r", encoding="utf-8") as fh:
                data = json.load(fh)
            return data if isinstance(data, dict) else {}
        except Exception:
            return {}

    def close_live_connections(self) -> None:
        with self._sockets_lock:
            socks = list(self._live_sockets)
        for s in socks:
            try:
                s.shutdown(socket.SHUT_RDWR)
            except OSError:
                pass
            try:
                s.close()
            except OSError:
                pass


def stop_server(server: P0HTTPServer, thread: threading.Thread | None = None, timeout: float = 10.0) -> None:
    """Stop serve_forever, close listener + live sockets, join server thread, and join handler threads."""
    try:
        server.shutdown()
    except Exception:
        pass
    try:
        server.server_close()
    except Exception:
        pass
    server.close_live_connections()
    if thread is not None and thread.is_alive():
        thread.join(timeout=timeout)


class P0RequestHandler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "P0LocalServer/1.0"

    # Silence default stderr logging; structured JSONL is our log.
    def log_message(self, format: str, *args: Any) -> None:  # noqa: A002
        return

    def setup(self) -> None:
        super().setup()
        try:
            self.connection.settimeout(60.0)
        except OSError:
            pass
        self.server.record_socket_open(self.connection)  # type: ignore[attr-defined]

    def finish(self) -> None:
        try:
            self.server.record_socket_close(self.connection)  # type: ignore[attr-defined]
        finally:
            super().finish()

    def do_HEAD(self) -> None:  # noqa: N802
        self._handle(head_only=True)

    def do_GET(self) -> None:  # noqa: N802
        self._handle(head_only=False)

    def _send_bytes_response(
        self,
        status: int,
        body: bytes,
        content_type: str,
        head_only: bool,
        extra_headers: dict[str, str] | None = None,
    ) -> None:
        self.send_response(status)
        self.send_header("Content-Type", content_type)
        self.send_header("Content-Length", str(len(body)))
        self.send_header("Accept-Ranges", "bytes")
        # Close after each response so no lingering keep-alive socket survives server shutdown.
        self.send_header("Connection", "close")
        if extra_headers:
            for k, v in extra_headers.items():
                self.send_header(k, v)
        self.end_headers()
        self.close_connection = True
        if not head_only and body:
            self.wfile.write(body)
            self.wfile.flush()

    def _handle(self, head_only: bool) -> None:
        server: P0HTTPServer = self.server  # type: ignore[assignment]
        method = self.command
        range_header = self.headers.get("Range") or ""
        parsed = urlsplit(self.path)
        path = unquote(parsed.path)
        status = 200
        expected = 0
        sent = 0
        client_aborted = False

        try:
            if path == "/__control":
                params = {}
                for pair in parsed.query.split("&"):
                    if "=" in pair:
                        k, v = pair.split("=", 1)
                        params[k] = v
                if "throttleKbps" in params:
                    current = server.read_control()
                    current["throttleKbps"] = max(0, int(params["throttleKbps"]))
                    if server.control_path:
                        os.makedirs(os.path.dirname(server.control_path) or ".", exist_ok=True)
                        with open(server.control_path, "w", encoding="utf-8") as fh:
                            json.dump(current, fh)
                body = b'{"ok": true}'
                self._send_bytes_response(200, body, "application/json; charset=utf-8", head_only)
                sent = 0 if head_only else len(body)
                expected = len(body)
                return

            # 1. Health endpoint (never affected by failure injection).
            if path == "/__health":
                body = b'{"ok": true}'
                expected = len(body)
                self._send_bytes_response(200, body, "application/json; charset=utf-8", head_only)
                sent = 0 if head_only else len(body)
                return

            control = server.read_control()

            # 2. Failure injection.
            fail_prefix = str(control.get("failPrefix") or "")
            fail_status = int(control.get("failStatus") or 503)
            fail_paths_once = control.get("failPathsOnce")
            injected = False
            if fail_prefix and path.startswith(fail_prefix):
                injected = True
            elif isinstance(fail_paths_once, list) and path in fail_paths_once:
                with server._records_lock:
                    if path not in server._failed_once:
                        server._failed_once.add(path)
                        injected = True
            if injected:
                body = json.dumps({"error": "injected failure", "path": path}).encode("utf-8")
                status = fail_status
                expected = len(body)
                self._send_bytes_response(status, body, "application/json; charset=utf-8", head_only)
                sent = 0 if head_only else len(body)
                return

            # 3. HTML routes with {{ORIGIN}} substitution.
            if path in ("/", "/index.html"):
                template_file = os.path.join(server.fixture_root, "html", "index.html")
                status = 200
            elif path in ("/archives/900001/", "/archives/900001"):
                template_file = os.path.join(server.fixture_root, "html", "detail.html")
                status = 200
            else:
                template_file = None

            if template_file is not None:
                with open(template_file, "r", encoding="utf-8") as fh:
                    html = fh.read().replace("{{ORIGIN}}", server.origin)
                body = html.encode("utf-8")
                expected = len(body)
                self._send_bytes_response(200, body, "text/html; charset=utf-8", head_only)
                sent = 0 if head_only else len(body)
                return

            # 4. Static media with path traversal protection.
            rel = path.lstrip("/")
            full = os.path.realpath(os.path.join(server.fixture_root, rel))
            root = server.fixture_root
            if (full != root and not full.startswith(root + os.sep)) or not os.path.isfile(full):
                body = b'{"error":"not found"}'
                status = 404
                expected = len(body)
                self._send_bytes_response(status, body, "application/json; charset=utf-8", head_only)
                sent = 0 if head_only else len(body)
                return

            total_size = os.path.getsize(full)
            ext = os.path.splitext(full)[1].lower()
            ctype = CONTENT_TYPES.get(ext, "application/octet-stream")

            start = 0
            end = total_size - 1
            if range_header:
                spec = range_header.strip()
                m = RANGE_RE.match(spec)
                m_suffix = re.match(r"^bytes=-(\d+)$", spec)
                if m:
                    start = int(m.group(1))
                    end = min(int(m.group(2)), total_size - 1) if m.group(2) else total_size - 1
                elif m_suffix and int(m_suffix.group(1)) > 0:
                    n = min(int(m_suffix.group(1)), total_size)
                    start = total_size - n
                    end = total_size - 1
                else:
                    m = None
                    m_suffix = None
                if (not m and not m_suffix) or start >= total_size or end < start or total_size == 0:
                    status = 416
                    expected = 0
                    self._send_bytes_response(
                        416, b"", "application/json; charset=utf-8", head_only,
                        extra_headers={"Content-Range": f"bytes */{total_size}"},
                    )
                    return
                status = 206
            else:
                status = 200

            length = end - start + 1
            expected = length
            extra = {
                "Content-Range": f"bytes {start}-{end}/{total_size}",
            } if status == 206 else None

            self.send_response(status)
            self.send_header("Content-Type", ctype)
            self.send_header("Content-Length", str(length))
            self.send_header("Accept-Ranges", "bytes")
            self.send_header("Connection", "close")
            if extra:
                for k, v in extra.items():
                    self.send_header(k, v)
            self.end_headers()
            self.close_connection = True

            if head_only:
                sent = 0
                return

            throttle_kbps = 0.0
            if ext in (".mp4", ".ts"):
                try:
                    throttle_kbps = float(control.get("throttleKbps") or 0)
                except (TypeError, ValueError):
                    throttle_kbps = 0.0
            throttle_bps = throttle_kbps * 1024.0 if throttle_kbps > 0 else 0.0

            remaining = length
            chunk_size = 16384 if throttle_bps else 65536
            with open(full, "rb") as fh:
                fh.seek(start)
                while remaining > 0:
                    to_read = min(chunk_size, remaining)
                    chunk = fh.read(to_read)
                    if not chunk:
                        break
                    try:
                        self.wfile.write(chunk)
                        self.wfile.flush()
                    except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError, TimeoutError, OSError):
                        client_aborted = True
                        break
                    n = len(chunk)
                    sent += n
                    remaining -= n
                    if throttle_bps > 0 and not client_aborted:
                        # kbps is KiB per second: seconds = bytes / (KiB/s * 1024)
                        time.sleep(max(0.003, n / throttle_bps))
            if client_aborted:
                # Preserve actual status (200/206) while recording real sent bytes.
                pass
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError, TimeoutError, OSError):
            client_aborted = True
        except Exception as exc:  # never crash server thread
            client_aborted = True
            try:
                if expected == 0 and sent == 0:
                    status = 500
                    body = json.dumps({"error": str(exc)}).encode("utf-8")
                    expected = len(body)
                    self._send_bytes_response(500, body, "application/json", head_only)
                    sent = 0 if head_only else len(body)
            except Exception:
                pass
        finally:
            server.append_record({
                "ts": time.time(),
                "method": method,
                "path": path,
                "range": range_header,
                "status": status,
                "expected": expected,
                "sent": sent,
                "clientAborted": client_aborted,
            })


def make_server(
    fixture_dir: str,
    port: int = 0,
    log_path: str | None = None,
    control_path: str | None = None,
) -> P0HTTPServer:
    return P0HTTPServer(("127.0.0.1", port), fixture_dir, log_path=log_path, control_path=control_path)


def serve(
    fixture_dir: str,
    port: int,
    log_path: str | None = None,
    control_path: str | None = None,
) -> None:
    server = make_server(fixture_dir, port, log_path=log_path, control_path=control_path)
    actual_port = server.server_address[1]
    print(f"P0_SERVER_READY port={actual_port}", flush=True)

    def _on_signal(signum: int, frame: Any) -> None:
        # shutdown() must not be called from the same thread running serve_forever.
        threading.Thread(target=server.shutdown, daemon=True).start()

    old_term = signal.signal(signal.SIGTERM, _on_signal)
    old_int = signal.signal(signal.SIGINT, _on_signal)
    try:
        server.serve_forever(poll_interval=0.2)
    finally:
        signal.signal(signal.SIGTERM, old_term)
        signal.signal(signal.SIGINT, old_int)
        server.server_close()
        server.close_live_connections()


def main() -> int:
    parser = argparse.ArgumentParser(description="Run P0 controllable local HTTP server.")
    parser.add_argument("--fixture-dir", required=True)
    parser.add_argument("--port", type=int, default=8080, help="0 for ephemeral port")
    parser.add_argument("--log", default=None, help="JSONL request log path")
    parser.add_argument("--control", default=None, help="JSON control file path")
    args = parser.parse_args()
    serve(args.fixture_dir, args.port, log_path=args.log, control_path=args.control)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
