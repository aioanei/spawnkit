"""Measure the web player in headless Chrome: time to the first frame and frames per second while each preset plays.

Each preset starts straight in its first scene after the title, so the frames measured are frames of play.
Headless Chrome draws without a GPU, so real browsers are at least this fast.

    ./kotlin build -m webPlayer -v release
    ./kotlin test -p jvm -m shared --include-classes dev.spawnkit.app.presets.PresetPackagesTest
    python tools/web-player-perf.py

Requires Python 3.11+, websocket-client and Chrome (CHROME_BIN overrides its location).
"""
import http.server
import importlib.util
import json
import os
import shutil
import subprocess
import tempfile
import threading
import time
from pathlib import Path
from urllib.request import urlopen

from websocket import create_connection

ROOT = Path(__file__).resolve().parents[1]
BUNDLE = ROOT / "build/tasks/_webPlayer_buildWasmJsAppWasmJsRelease"
PACKAGES = ROOT / "app/shared/build/preset-packages"
PORT = 8096
TYPES = {".mjs": "text/javascript", ".js": "text/javascript", ".wasm": "application/wasm", ".html": "text/html"}
# Frames per second over five seconds of requestAnimationFrame.
FRAMES = """new Promise(done => { let n = 0; const start = performance.now();
  function tick(t) { n++; if (t - start < 5000) requestAnimationFrame(tick); else done(n / ((t - start) / 1000)); }
  requestAnimationFrame(tick); })"""

smoke_spec = importlib.util.spec_from_file_location("smoke", ROOT / "tools/release-player-smoke.py")
smoke = importlib.util.module_from_spec(smoke_spec)
smoke_spec.loader.exec_module(smoke)


class Handler(http.server.BaseHTTPRequestHandler):
    """Serves the player bundle under /<preset>/, with that preset's package starting in its first play scene."""

    def do_GET(self):
        parts = self.path.split("?")[0].strip("/").split("/", 1)
        preset, rest = parts[0], (parts[1] if len(parts) > 1 else "") or "index.html"
        path = PACKAGES / preset / rest if rest == "game.spawnkit.json" else BUNDLE / rest
        if not path.is_file():
            self.send_error(404)
            return
        data = path.read_bytes()
        if rest == "game.spawnkit.json":
            package = json.loads(data)
            package["startScene"] = package["project"]["scenes"][1]["id"]
            data = json.dumps(package).encode()
        self.send_response(200)
        self.send_header("Content-Type", TYPES.get(path.suffix, "application/json"))
        self.send_header("Content-Length", str(len(data)))
        self.end_headers()
        self.wfile.write(data)

    def log_message(self, *args):
        pass


def measure(chrome, preset):
    with tempfile.TemporaryDirectory(prefix="spawnkit-perf-", ignore_cleanup_errors=True) as profile:
        browser = subprocess.Popen(
            [chrome, "--headless", "--no-first-run", "--no-default-browser-check", "--window-size=960,640",
             "--remote-debugging-address=127.0.0.1", "--remote-debugging-port=0", f"--user-data-dir={profile}", "about:blank"],
            stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL,
        )
        tab = None
        try:
            port_file = Path(profile, "DevToolsActivePort")
            for _ in range(200):
                if port_file.is_file() and port_file.read_text().splitlines():
                    break
                time.sleep(.1)
            port = port_file.read_text().splitlines()[0]
            target = next(t for t in json.load(urlopen(f"http://127.0.0.1:{port}/json/list")) if t["type"] == "page")
            tab = smoke.Tab(create_connection(target["webSocketDebuggerUrl"], timeout=30, suppress_origin=True))
            tab.send("Page.enable")
            tab.send("Runtime.enable")
            title = json.load(urlopen(f"http://127.0.0.1:{PORT}/{preset}/game.spawnkit.json"))["title"]
            began = time.monotonic()
            tab.send("Page.navigate", url=f"http://127.0.0.1:{PORT}/{preset}/")
            first = None
            while time.monotonic() - began < 60:
                if tab.send("Runtime.evaluate", expression="document.title", returnByValue=True)["result"].get("value") == title:
                    image = tab.screenshot()
                    if len(image.getcolors(image.width * image.height) or []) > 3:
                        first = time.monotonic() - began
                        break
                time.sleep(.1)
            if first is None:
                raise RuntimeError(f"{preset}: no frame within 60 seconds")
            fps = tab.send("Runtime.evaluate", expression=FRAMES, awaitPromise=True, returnByValue=True)["result"]["value"]
            heap = tab.send("Runtime.evaluate", expression="performance.memory.usedJSHeapSize", returnByValue=True)["result"]["value"]
            return first, fps, heap
        finally:
            if tab:
                tab.socket.close()
            browser.terminate()


def main():
    if not (BUNDLE / "index.html").is_file() or not PACKAGES.is_dir():
        raise SystemExit("Build the web player and write the preset packages first (see the docstring).")
    chrome = os.environ.get("CHROME_BIN") or shutil.which("google-chrome") or "C:/Program Files/Google/Chrome/Application/chrome.exe"
    server = http.server.ThreadingHTTPServer(("127.0.0.1", PORT), Handler)
    threading.Thread(target=server.serve_forever, daemon=True).start()
    try:
        sizes = {p.name: p.stat().st_size for p in BUNDLE.glob("*.wasm")}
        print("Wasm: " + ", ".join(f"{name} {size / 1e6:.1f} MB" for name, size in sorted(sizes.items())))
        for preset in sorted(p.name for p in PACKAGES.iterdir() if p.is_dir()):
            first, fps, heap = measure(chrome, preset)
            print(f"{preset:15} first frame {first:4.1f} s   {fps:5.1f} fps   JS heap {heap / 1e6:5.1f} MB", flush=True)
    finally:
        server.shutdown()


if __name__ == "__main__":
    main()
