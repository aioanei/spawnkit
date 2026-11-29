"""Save to my account and Open from my account on Android, with real taps, against a local SpawnKit server (C11c).

Signs up with a new account (the emailed code is read from the server console in local mode), renames the game,
saves it to the account, renames it again and saves a second version, starts a blank game, then opens the kept game
from the account and checks its name came back.

Start the server in local mode with its console written to a log file (for example `tools/run-server-local.ps1` with
SPAWNKIT_LOCAL=1), install the current debug APK on an emulator, then run:
    python tools/android-sync-smoke.py <evidence-directory> <server-log> [--port 8091] [--serial emulator-5554]
No AI model is called.
"""
import argparse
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


def run(output, server_log, port, serial):
    if not serial.startswith("emulator-"):
        raise ValueError("Select an emulator.")
    adb = shutil.which("adb") or Path(os.environ["LOCALAPPDATA"], "Android/Sdk/platform-tools/adb.exe")
    output.mkdir(parents=True, exist_ok=True)
    token = uuid.uuid4().hex[:8]
    dump = f"/data/local/tmp/spawnkit-sync-{token}.xml"
    email = f"ada{token}@example.com"

    def device(*args, binary=False):
        result = subprocess.run([adb, "-s", serial, *args], capture_output=True, check=True, timeout=55)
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

    def text_of(node):
        return node.get("text", "") or node.get("content-desc", "")

    def label(node, text):
        return text_of(node).casefold() == text.casefold()

    def wait(predicate, name, tap=False, last=False, seconds=60):
        deadline = time.monotonic() + seconds
        while time.monotonic() < deadline:
            matches = [n for n in nodes() if predicate(n)]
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
            if any(label(n, "Try out your stylus") for n in nodes()):
                tap_node(next(n for n in nodes() if label(n, "Cancel")))
                tap_node(fields()[index])
            device("shell", "input", "keycombination", "KEYCODE_CTRL_LEFT", "KEYCODE_A")
            device("shell", "input", "keyevent", "KEYCODE_DEL")
            for char in value:
                device("shell", "input", "text", "%s" if char == " " else re.sub(r"([;:'\"()&|<>*?`$!\\])", r"\\\1", char))
            device("shell", "input", "keyevent", "KEYCODE_BACK")
            time.sleep(.4)
            if secret or fields()[index].get("text", "") == value:
                return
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

    def menu(item):
        wait(lambda n: label(n, "Project"), "Project menu", tap=True)
        wait(lambda n: label(n, item), item, tap=True)

    def rename(name):
        menu("Rename game…")
        wait(lambda n: label(n, "Name your game"), "Rename dialog")
        input_text(fields()[0], name)
        wait(lambda n: label(n, "Done"), "Done", tap=True)

    def blank_game():
        """New game… → Blank. The Describe box (C13b) pushes Blank below the fold, so scroll the picker to it."""
        menu("New game…")
        for _ in range(8):
            blank = next((n for n in nodes() if label(n, "Blank")), None)
            if blank is not None:
                tap_node(blank)
                break
            device("shell", "input", "swipe", "540", "1800", "540", "900", "400")
            time.sleep(.5)
        else:
            raise RuntimeError("Blank is not in the New game picker")
        discard = next((n for n in nodes() if label(n, "Discard changes")), None)
        if discard is not None:
            tap_node(discard)

    def status(text):
        return wait(lambda n: text_of(n).startswith(text), f"status: {text}", seconds=30)

    tunnel = int(device("reverse", "tcp:0", f"tcp:{port}"))
    address = f"http://127.0.0.1:{tunnel}"
    try:
        device("shell", "am", "force-stop", "dev.spawnkit")
        device("shell", "am", "start", "-W", "-n", "dev.spawnkit/.MainActivity")
        wait(lambda n: label(n, "Project") or label(n, "Start new"), "Builder open")
        start_new = next((n for n in nodes() if label(n, "Start new")), None)
        if start_new is not None:
            tap_node(start_new)

        menu("Account…")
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
        wait(lambda n: text_of(n).startswith("Check your email"), "Code requested")
        input_text(fields()[1], console_code())
        wait(lambda n: label(n, "Confirm"), "Confirm code", tap=True)
        wait(lambda n: text_of(n).startswith("Signed in as Ada"), "Signed in")
        wait(lambda n: label(n, "Back to editor"), "Back to editor", tap=True)

        # A blank game, renamed, kept in the account; then a second version.
        blank_game()
        rename("Rocket Run")
        menu("Save to my account")
        status("Saved to your account (version 1)")
        capture("android-sync-saved.png")
        rename("Rocket Run 2")
        menu("Save to my account")
        status("Saved to your account (version 2)")

        # Start another game, then open the kept one from the account.
        blank_game()
        menu("Open from my account…")
        wait(lambda n: label(n, "Rocket Run 2"), "Kept game listed")
        wait(lambda n: text_of(n).startswith("Saved ") and "version 2" in text_of(n), "Version 2 listed")
        capture("android-sync-open.png")
        wait(lambda n: label(n, "Open"), "Open", tap=True)
        status("Opened Rocket Run 2 from your account")
        menu("Rename game…")
        wait(lambda n: text_of(n) == "Rocket Run 2" and n.get("class") == "android.widget.EditText", "The kept name is back")
        wait(lambda n: label(n, "Cancel"), "Cancel", tap=True)
        capture("android-sync-opened.png")
        print("PASS: saved a game to the account twice (versions 1 and 2), started another, and opened the kept one.", flush=True)
    finally:
        device("reverse", "--remove", f"tcp:{tunnel}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("output", type=Path)
    parser.add_argument("server_log", type=Path)
    parser.add_argument("--port", type=int, default=8091)
    parser.add_argument("--serial", default="emulator-5554")
    args = parser.parse_args()
    run(args.output, args.server_log, args.port, args.serial)
