"""Local test fixture only. It is not a deployed service or part of the app.
Usage: python src/test/resources/mock_hr.py --mode success
"""
import argparse
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

parser = argparse.ArgumentParser()
parser.add_argument("--mode", choices=("success", "unavailable", "rejected", "timeout"), default="success")
args = parser.parse_args()

class Handler(BaseHTTPRequestHandler):
    def do_POST(self):
        if self.path != "/eligibility-checks":
            self.send_error(404)
            return
        self.rfile.read(int(self.headers.get("Content-Length", 0)))
        print("POST /eligibility-checks correlationId=" + self.headers.get("X-Correlation-Id", "missing"), flush=True)
        if args.mode == "timeout":
            time.sleep(3)
        code = {"success": 204, "unavailable": 503, "rejected": 400, "timeout": 204}[args.mode]
        try:
            self.send_response(code)
            self.end_headers()
        except (BrokenPipeError, ConnectionResetError):
            pass

    def log_message(self, *_):
        pass

if __name__ == "__main__":
    print("Local HR mock at http://127.0.0.1:9090, mode=" + args.mode, flush=True)
    with ThreadingHTTPServer(("127.0.0.1", 9090), Handler) as server:
        try:
            server.serve_forever()
        except KeyboardInterrupt:
            pass
