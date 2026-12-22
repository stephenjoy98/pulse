#!/usr/bin/env python3
"""Stands in for GitHub's releases in the emulator test: one beta, newer than any real version, with the given APK,
at /releases, and no releases at all at /none.

    tools/fake_releases.py <apk> [port]

A debug build asks the address in the system property debug.pulse.releases instead of GitHub (see TestFirebase.kt).
"""
import json
import os
import sys
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

APK = sys.argv[1]
PORT = int(sys.argv[2]) if len(sys.argv) > 2 else 8091
RELEASE = {
    "tag_name": "v0.99.0-beta.1", "draft": False, "html_url": "",
    "body": "### Added\n\n- A made-up update, to test the updater.\n\n---\n<!-- build: 0000000 -->",
    "assets": [{"name": "pulse-0.99.0-debug.apk", "size": os.path.getsize(APK), "browser_download_url": f"http://10.0.2.2:{PORT}/apk"}],
}


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        with open(APK, "rb") as f:
            body = f.read() if self.path == "/apk" else json.dumps([] if self.path.startswith("/none") else [RELEASE]).encode()
        self.send_response(200)
        self.send_header("Content-Length", str(len(body)))
        self.end_headers()
        self.wfile.write(body)


ThreadingHTTPServer(("", PORT), Handler).serve_forever()
