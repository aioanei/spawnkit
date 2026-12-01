"""Build a small level from the C20 Kit shelf with real Android taps, then play it.

Install the current debug APK on an emulator, then run:
    python tools/android-kit-smoke.py docs/media
Needs Pillow. Starts a new blank project, leaving any existing saved project file alone.
Adds Grass ground (Tiles), the Side-view hero (Characters) and a Coin (Items) from the Kit shelf, plays, and asserts
that the canvas shows several colors and that Jump changes the screen, then holds Right so the hero walks to the coin.
That "Score: 1" appears (android-kit-score.png) and the hero stands on the grass are confirmed by viewing the saved
screenshots. Game text is drawn on the canvas, so the script cannot read
it from the accessibility tree.
"""
import io
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image

sys.stdout.reconfigure(encoding="utf-8")

ADB = Path(os.environ["LOCALAPPDATA"]) / "Android/Sdk/platform-tools/adb.exe"
OUT = Path(sys.argv[1])
OUT.mkdir(parents=True, exist_ok=True)


def adb(*args):
    return subprocess.run([str(ADB), *args], check=True, capture_output=True).stdout


def nodes():
    # uiautomator dump fails transiently while the UI animates, so retry.
    for _ in range(8):
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
            root = ET.fromstring(adb("exec-out", "cat", "/sdcard/ui.xml"))
            found = []
            for node in root.iter("node"):
                match = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
                if match:
                    x1, y1, x2, y2 = map(int, match.groups())
                    found.append((node.get("text", ""), node.get("content-desc", ""), (x1 + x2) // 2, (y1 + y2) // 2))
            if any(text or desc for text, desc, *_ in found):
                return found
        except (ET.ParseError, subprocess.CalledProcessError):
            pass
        time.sleep(1)
    raise RuntimeError("The Android accessibility tree did not become available")


def find(label):
    return next((n for n in nodes() if label in n[:2]), None)


def tap(label, scroll=False):
    for _ in range(12 if scroll else 1):
        node = find(label)
        if node:
            adb("shell", "input", "tap", str(node[2]), str(node[3]))
            time.sleep(0.6)
            print("tap", label, flush=True)
            return
        adb("shell", "input", "swipe", "540", "2000", "540", "1300", "350")
    raise RuntimeError(f"Could not find {label!r}: {nodes()}")


def capture(name):
    data = adb("exec-out", "screencap", "-p")
    (OUT / name).write_bytes(data)
    return Image.open(io.BytesIO(data)).convert("RGB")


# The swipe and crop numbers here and in tap() assume a 1080x2400 screen (Medium_Phone_API_36).
def distinct_colors(image):
    """Number of distinct colors in the play canvas, excluding the top bar and the bottom controls."""
    area = image.crop((0, 180, image.width, image.height - 450))
    return len(set(area.getdata()))


def changed(a, b):
    """Pixels of the play canvas that differ between two screenshots."""
    box = (0, 180, a.width, a.height - 450)
    return sum(1 for p, q in zip(a.crop(box).getdata(), b.crop(box).getdata()) if p != q)


adb("shell", "am", "force-stop", "dev.spawnkit")
adb("shell", "am", "start", "-W", "-n", "dev.spawnkit/.MainActivity")
deadline = time.time() + 120
while time.time() < deadline:
    if find("Start new"):
        tap("Start new")
        break
    if find("Project"):
        break
    time.sleep(1)
else:
    raise RuntimeError("The builder did not finish opening")
tap("Project")
tap("New game…")
tap("Blank", scroll=True)
if find("Discard changes"):
    tap("Discard changes")
# Since C13b the phone builder opens on the AI tab: open the Add tab first.
tap("Add")
tap("Side")
tap("Tiles", scroll=True)
tap("Grass ground", scroll=True)
capture("android-kit-shelf.png")
tap("Characters", scroll=True)
tap("Side-view hero", scroll=True)
tap("Items", scroll=True)
tap("Coin", scroll=True)
# Kit pieces start beside what is already placed, so the hero lands right of the grass. Pan the view left (so nothing is
# at the screen edge, where a swipe is the Back gesture), then drag the coin and the hero onto the grass.
adb("shell", "input", "swipe", "700", "1000", "400", "1000", "500")
time.sleep(0.5)
adb("shell", "input", "swipe", "654", "780", "654", "653", "700")
time.sleep(0.5)
adb("shell", "input", "swipe", "806", "780", "240", "653", "900")
time.sleep(0.5)
capture("android-kit-added.png")
tap("Play")
time.sleep(1.5)
resting = capture("android-kit-play.png")
assert distinct_colors(resting) >= 4, "The play canvas shows too few colors for pixel art"
jump = find("Jump")
assert jump, "The hero's Jump control is not on screen"
adb("shell", "input", "swipe", str(jump[2]), str(jump[3]), str(jump[2]), str(jump[3]), "150")
time.sleep(0.1)
jumping = capture("android-kit-jump.png")
moved = changed(resting, jumping)
assert moved > 200, f"Jump did not move anything on screen ({moved} pixels changed)"
# Walk right: hold the on-screen Right until the hero reaches the coin, then shoot the Score.
right = find("Right")
assert right, "The hero's Right control is not on screen"
adb("shell", "input", "swipe", str(right[2]), str(right[3]), str(right[2]), str(right[3]), "2500")
time.sleep(0.3)
capture("android-kit-score.png")
print(f"OK: the kit level plays ({distinct_colors(resting)} colors, Jump changed {moved} pixels)", flush=True)
