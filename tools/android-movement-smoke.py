"""Play Forest Quest with touch controls in depth and isometric views on an Android emulator.

Install the debug APK first. Run: python tools/android-movement-smoke.py docs/media
"""

import io
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET
from pathlib import Path

from PIL import Image, ImageChops


SDK = Path(os.environ["ANDROID_HOME"])
ADB = SDK / "platform-tools" / ("adb.exe" if os.name == "nt" else "adb")
PACKAGE = "dev.spawnkit"


def adb(*args):
    return subprocess.run([str(ADB), *map(str, args)], check=True, capture_output=True).stdout


def screenshot():
    return Image.open(io.BytesIO(adb("exec-out", "screencap", "-p"))).convert("RGB")


def nodes():
    for _ in range(5):
        try:
            adb("shell", "uiautomator", "dump", "/sdcard/spawnkit-movement.xml")
            return list(ET.fromstring(adb("exec-out", "cat", "/sdcard/spawnkit-movement.xml")).iter("node"))
        except (subprocess.CalledProcessError, ET.ParseError):
            time.sleep(0.5)
    raise RuntimeError("The Android accessibility tree did not become available")


def position(labels):
    tree = nodes()
    for attribute in ("text", "content-desc"):
        for node in tree:
            if node.get(attribute) not in labels:
                continue
            bounds = re.fullmatch(r"\[(\d+),(\d+)\]\[(\d+),(\d+)\]", node.get("bounds", ""))
            if bounds:
                left, top, right, bottom = map(int, bounds.groups())
                if right > left and bottom > top:
                    return (left + right) // 2, (top + bottom) // 2
    return None


def tap_at(point):
    adb("shell", "input", "tap", *point)
    time.sleep(0.5)


def tap(*labels, scroll=False):
    for _ in range(12 if scroll else 1):
        point = position(labels)
        if point:
            tap_at(point)
            print(f"Tap {labels[0]}", flush=True)
            return
        width, height = screenshot().size
        start, end = (71, 90) if scroll == "up" else (87, 65)
        adb("shell", "input", "swipe", width // 2, height * start // 100, width // 2, height * end // 100, 400)
    raise RuntimeError(f"Could not find {labels}")


def canvas_changed(before, after):
    width, height = before.size
    bounds = (width // 10, height // 5, width * 9 // 10, height * 7 // 10)
    return ImageChops.difference(before.crop(bounds), after.crop(bounds)).getbbox() is not None


def hold_right(milliseconds):
    right = position(("Right",))
    if not right:
        raise RuntimeError("The Right control is missing from the play screen")
    adb("shell", "input", "swipe", *right, *right, milliseconds)
    time.sleep(0.25)


def discard_if_prompted():
    discard = position(("Discard changes",))
    if discard:
        tap_at(discard)


def add_sky():
    if not position(("Backgrounds",)):
        category = position(("Characters", "Tiles", "Nature"))
        if not category:
            tap("Characters", scroll="up")
            category = position(("Characters", "Tiles", "Nature"))
        if not category:
            raise RuntimeError("The category strip is missing from the Kit shelf")
        _, y = category
        width, _ = screenshot().size
        adb("shell", "input", "swipe", width * 9 // 10, y, width // 4, y, 400)
    tap("Backgrounds")
    tap("Sky", scroll=True)


def main(output):
    output.mkdir(parents=True, exist_ok=True)
    adb("shell", "am", "force-stop", PACKAGE)
    adb("shell", "am", "start", "-W", "-n", f"{PACKAGE}/.MainActivity")
    deadline = time.monotonic() + 90
    while time.monotonic() < deadline:
        welcome = position(("Blank game", "Start new"))
        if welcome:
            tap_at(welcome)
            break
        if position(("Project",)):
            break
        time.sleep(1)
    else:
        raise RuntimeError("The builder did not open")

    tap("Project")
    tap("New game…")
    discard_if_prompted()
    tap("Forest Quest", scroll=True)
    discard_if_prompted()
    tap("Scene")
    tap("Forest")
    tap("Play", "▶ Play")
    time.sleep(1)
    before = screenshot()
    hold_right(1180)
    depth = screenshot()
    assert canvas_changed(before, depth), "Holding Right did not change the forest view"
    depth.save(output / "android-forest-depth.png")
    tap("Stop", "■ Stop")

    for _ in range(3):
        tap("Scene")
        tap("Camera", scroll=True)
        tap("Object")
        if not position(("Select an object to change it.",)):
            break
    else:
        raise RuntimeError("The camera could not be selected in the hierarchy")
    tap("Isometric 2.5D", scroll=True)
    tap("Play", "▶ Play")
    time.sleep(1)
    hold_right(1000)
    isometric = screenshot()
    assert canvas_changed(before, isometric), "The two projections rendered the same view"
    isometric.save(output / "android-forest-isometric.png")
    print("Forest Quest rendered in depth and isometric views", flush=True)

    tap("Stop", "■ Stop")
    tap("Project")
    tap("New game…")
    discard_if_prompted()
    tap("Blank", scroll=True)
    discard_if_prompted()
    tap("Add")
    tap("Side")
    tap("Tiles", scroll=True)
    tap("Grass ground", scroll=True)
    tap("Characters", scroll=True)
    tap("Side-view hero", scroll=True)
    add_sky()
    tap("Play", "▶ Play")
    time.sleep(1)
    before = screenshot()
    hold_right(400)
    sky = screenshot()
    assert canvas_changed(before, sky), "Holding Right did not change the sky view"
    sky.save(output / "android-sky-parallax.png")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
