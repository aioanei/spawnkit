"""A whole game from one prompt with SpawnKit AI on Android, with real taps (C13c).

Signs in with a new account on a local SpawnKit server, opens Project → New game…, types one prompt into "Describe
your game…" and taps Build it. It follows the live build (the canvas previews the game as it grows) until the Applied
card appears, then checks the game has several scenes laid out for a phone held upright, and plays it.

Start the server in local mode with ANTHROPIC_API_KEY, its console written to a log file, for example with
`tools/run-server-local.ps1` and SPAWNKIT_LOCAL=1, then install the current debug APK on an emulator and run:
    python tools/android-ai-whole-game-smoke.py <evidence-directory> <server-log> [--port 8091] [--serial emulator-5554]
This makes real model calls on the server's key: a whole game costs about $1.50 (C13a). Starts a new blank game,
leaving any saved project file alone.
"""
import argparse
import json
import os
import re
import shutil
import subprocess
import sys
import time
import uuid
import xml.etree.ElementTree as ET
from pathlib import Path

sys.stdout.reconfigure(encoding="utf-8")
PROMPT = (
    "Make a complete space game: a rocket collects stars and avoids asteroids to reach a portal. It needs a title "
    "screen with Play, two levels, stars kept between levels, a shop that sells a shield as a test purchase, and win "
    "and lose screens."
)
APPLIED = re.compile(r"Show (\d+) changes?")
STATUS = re.compile(r"(\d+) objects? in (.+)")
VISUALS = {"graphics:shape", "graphics:text", "graphics:sprite"}


def off_screen(game):
    """Drawn objects a phone held upright would not show, as check_game counts them (C13c): centres beyond ±4.5 in
    scenes without a camera, leaving out spawn templates."""
    found = []
    for scene in game["scenes"]:
        objects = {o["id"]: o for o in scene["objects"]}
        if any(c["id"] == "graphics:camera" for o in objects.values() for c in o["components"]):
            continue
        for obj in objects.values():
            chain = [obj]
            while chain[-1].get("parent") in objects:
                chain.append(objects[chain[-1]["parent"]])
            ids = {c["id"] for o in chain for c in o["components"]}
            if not {c["id"] for c in obj["components"]} & VISUALS or "gameplay:template" in ids:
                continue

            def at(axis):
                return sum(
                    c["values"].get(axis, {}).get("value", 0) for o in chain for c in o["components"] if c["id"] == "graphics:transform"
                )

            if abs(at("x")) > 4.5 or abs(at("y")) > 4.5:
                found.append(f"{scene['name']}: {obj['name']} at ({at('x')}, {at('y')})")
    return found


def run(output, server_log, port, serial, minutes):
    if not serial.startswith("emulator-"):
        raise ValueError("Select an emulator.")
    adb = shutil.which("adb") or Path(os.environ["LOCALAPPDATA"], "Android/Sdk/platform-tools/adb.exe")
    output.mkdir(parents=True, exist_ok=True)
    token = uuid.uuid4().hex[:8]
    dump = f"/data/local/tmp/spawnkit-whole-game-{token}.xml"
    email = f"ada{token}@example.com"

    def device(*args, binary=False, timeout=55):
        result = subprocess.run([adb, "-s", serial, *args], capture_output=True, check=True, timeout=timeout)
        return result.stdout if binary else result.stdout.decode().strip()

    def nodes():
        for _ in range(8):
            try:
                if "dumped to:" in device("shell", "uiautomator", "dump", dump):
                    return ET.fromstring(device("exec-out", "cat", dump)).findall(".//node")
            except (subprocess.CalledProcessError, ET.ParseError):
                pass  # The tree is briefly unavailable while the UI animates.
            time.sleep(.5)
        raise RuntimeError("Android did not expose its accessibility tree.")

    def bounds(node):
        return list(map(int, re.findall(r"\d+", node.attrib["bounds"])))

    def tap_node(node):
        x1, y1, x2, y2 = bounds(node)
        device("shell", "input", "tap", str((x1 + x2) // 2), str((y1 + y2) // 2))
        time.sleep(.5)

    def label(node, text):
        return any(node.get(attr, "").casefold() == text.casefold() for attr in ("text", "content-desc"))

    def text_of(node):
        return node.get("text", "") or node.get("content-desc", "")

    def wait(predicate, name, tap=False, last=False, seconds=90, below=0):
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            matches = [n for n in nodes() if predicate(n) and bounds(n)[1] >= below]
            if matches:
                node = max(matches, key=lambda n: bounds(n)[1]) if last else matches[0]
                if tap:
                    tap_node(node)
                print(name, flush=True)
                return node
            time.sleep(.5)
        raise RuntimeError(f"Timed out waiting for {name}")

    def fields():
        return [n for n in nodes() if n.get("class") == "android.widget.EditText"]

    def input_text(node, value, secret=False):
        """Types [value] one character at a time (the text field keeps only the first of several), checking it."""
        index = [f.get("bounds") for f in fields()].index(node.get("bounds"))
        for _ in range(3):
            tap_node(fields()[index])
            time.sleep(.5)
            # Gboard's "Try out your stylus" sheet swallows typed text; dismiss it.
            stylus = next((n for n in nodes() if label(n, "Try out your stylus")), None)
            if stylus is not None:
                tap_node(next(n for n in nodes() if label(n, "Cancel")))
                tap_node(fields()[index])
            device("shell", "input", "keycombination", "KEYCODE_CTRL_LEFT", "KEYCODE_A")
            device("shell", "input", "keyevent", "KEYCODE_DEL")
            for char in value:
                device("shell", "input", "text", "%s" if char == " " else re.sub(r"([;:'\"()&|<>*?`$!\\])", r"\\\1", char))
            device("shell", "input", "keyevent", "KEYCODE_BACK")
            time.sleep(.4)
            typed = fields()[index].get("text", "")
            if secret or typed == value:
                return
            print(f"retyping (got {len(typed)} of {len(value)} characters)", flush=True)
        raise RuntimeError(f"Could not type {value!r}")

    def capture(filename):
        (output / filename).write_bytes(device("exec-out", "screencap", "-p", binary=True))
        print("screenshot", filename, flush=True)

    def console_code():
        deadline = time.monotonic() + 30
        while time.monotonic() < deadline:
            raw = server_log.read_bytes()
            # PowerShell's redirection writes UTF-16; shells write UTF-8.
            text = raw.decode("utf-16", errors="replace") if raw[:2] in (b"\xff\xfe", b"\xfe\xff") else raw.decode("utf-8", "replace")
            lines = [line for line in text.splitlines() if f"To: {email}" in line]
            if lines:
                return re.search(r"code: (\d{6})", lines[-1]).group(1)
            time.sleep(.5)
        raise RuntimeError("The server printed no code; is it in local mode?")

    tunnel = int(device("reverse", "tcp:0", f"tcp:{port}"))
    address = f"http://127.0.0.1:{tunnel}"
    try:
        device("shell", "am", "force-stop", "dev.spawnkit")
        device("shell", "am", "start", "-W", "-n", "dev.spawnkit/.MainActivity")
        wait(lambda n: label(n, "Project") or label(n, "Start new"), "Builder open")
        start_new = next((n for n in nodes() if label(n, "Start new")), None)
        if start_new is not None:
            tap_node(start_new)

        # Sign in with a new account on the local server; its emailed code is printed to the console in local mode.
        wait(lambda n: label(n, "Project"), "Project menu", tap=True)
        wait(lambda n: label(n, "Account…"), "Account", tap=True)
        wait(lambda n: label(n, "SpawnKit account"), "Account screen")
        signed_in = next((n for n in nodes() if label(n, "Sign out")), None)
        if signed_in is not None:
            tap_node(signed_in)
            wait(lambda n: label(n, "Create account"), "Signed out")
        input_text(fields()[0], address)
        wait(lambda n: label(n, "Create account"), "Create account tab", tap=True)
        input_text(fields()[1], "Ada")
        input_text(fields()[2], email)
        input_text(fields()[3], "correct horse", secret=True)
        wait(lambda n: label(n, "Create account"), "Create account button", tap=True, last=True)
        wait(lambda n: n.get("text", "").startswith("Check your email"), "Code requested")
        input_text(fields()[1], console_code())
        wait(lambda n: label(n, "Confirm"), "Confirm code", tap=True)
        wait(lambda n: n.get("text", "").startswith("Signed in as Ada"), "Signed in")
        wait(lambda n: label(n, "Back to editor"), "Back to editor", tap=True)

        # Project → New game…: one prompt, then Build it.
        wait(lambda n: label(n, "Project"), "Project menu", tap=True)
        wait(lambda n: label(n, "New game…"), "New game", tap=True)
        wait(lambda n: label(n, "Describe your game…"), "Describe your game")
        input_text(fields()[0], PROMPT)
        capture("android-live-new-game.png")
        wait(lambda n: "Build it" in text_of(n), "Build it", tap=True)
        discard = next((n for n in nodes() if label(n, "Discard changes")), None)
        if discard is not None:
            tap_node(discard)
        model = text_of(wait(lambda n: text_of(n).startswith("Live: SpawnKit AI"), "SpawnKit AI answers", seconds=30))

        # Follow the build. The canvas previews the staged game; keep an early and the latest picture of it.
        started = time.monotonic()
        early = False
        while True:
            elapsed = time.monotonic() - started
            if elapsed > minutes * 60:
                capture("android-live-timeout.png")
                raise RuntimeError(f"No Applied card after {minutes} minutes")
            snapshot = nodes()
            texts = [text_of(n) for n in snapshot]
            applied = next((m for m in (APPLIED.fullmatch(t) for t in texts) if m), None)
            if applied:
                break
            stopped = next((t for t in texts if t.startswith(("The assistant stopped", "Cancelled", "Your game changed"))), None)
            if stopped:
                capture("android-live-stopped.png")
                raise RuntimeError(f"The build stopped: {stopped}")
            if any("Preview of the assistant's changes" in t for t in texts):
                if not early and elapsed > 60:
                    capture("android-live-preview-early.png")
                    early = True
                elif early:
                    capture("android-live-preview-late.png")
            print(f"{int(elapsed)} s: still building", flush=True)
            time.sleep(20)
        steps = int(applied.group(1))
        minutes_taken = (time.monotonic() - started) / 60
        time.sleep(1)
        capture("android-live-applied.png")
        texts = [text_of(n) for n in nodes()]
        (output / "android-live-chat.txt").write_text("\n".join(t for t in texts if t), encoding="utf-8")
        status = next((m for m in (STATUS.search(t) for t in texts) if m), None)
        assert status, "The status bar should count the objects in the open scene"

        # The game as the builder autosaved it: several scenes, laid out for a phone held upright.
        time.sleep(2)
        game = json.loads(device("exec-out", "run-as", "dev.spawnkit", "cat", "files/recovery/draft.json"))
        (output / "android-live-game.json").write_text(json.dumps(game, indent=1), encoding="utf-8")
        scenes = [scene["name"] for scene in game["scenes"]]
        assert len(scenes) >= 4, f"A whole game has a title, levels and endings: {scenes}"
        outside = off_screen(game)
        assert not outside, f"Off a phone's screen: {outside}"

        # The game's scenes, from the Scene tab.
        # The AI tab is taller on phones, so the tab row sits higher than in other scripts: take the lowest "Scene".
        wait(lambda n: label(n, "Scene"), "Scene tab", tap=True, last=True)
        time.sleep(1)
        capture("android-live-scenes.png")
        wait(lambda n: label(n, scenes[1]), scenes[1], tap=True)
        time.sleep(1)
        capture("android-live-level.png")

        # Play it from its first scene.
        wait(lambda n: label(n, "▶ Play") or label(n, "Play"), "Play", tap=True)
        time.sleep(3)
        capture("android-live-play.png")
        print(
            f"PASS: {model}; one prompt built a game in {minutes_taken:.1f} minutes with {steps} steps, applied as one undo "
            f"step: {', '.join(scenes)}, everything on a phone's screen.",
            flush=True,
        )
    finally:
        device("reverse", "--remove", f"tcp:{tunnel}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("server_log", type=Path)
    parser.add_argument("--port", type=int, default=8091)
    parser.add_argument("--serial", default="emulator-5554")
    parser.add_argument("--minutes", type=int, default=25)
    args = parser.parse_args()
    run(args.output, args.server_log, args.port, args.serial, args.minutes)
