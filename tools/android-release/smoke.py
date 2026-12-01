"""Prepare and verify the Android release build used by CI."""

import argparse
import hashlib
import json
import os
import re
import struct
import subprocess
import zlib
from pathlib import Path
from zipfile import ZipFile

from workspace import ROOT, create_workspace


APPLICATION_ID = "dev.spawnkit.release.smoke"
APP_NAME = "SpawnKit's Tap & Play (100%)"
VERSION_CODE = 21
VERSION_NAME = "1.2.3-beta"


def fixture_png():
    def chunk(kind, contents):
        return struct.pack(">I", len(contents)) + kind + contents + struct.pack(">I", zlib.crc32(kind + contents))

    size = 512
    header = struct.pack(">IIBBBBB", size, size, 8, 2, 0, 0, 0)
    row = b"\x00" + b"\xba\x64\x42" * size
    return b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", header) + chunk(b"IDAT", zlib.compress(row * size)) + chunk(b"IEND", b"")


def prepare(workspace):
    project = json.loads((ROOT / "presets/tap-targets/project.json").read_text(encoding="utf-8"))
    package = {
        "format": "spawnkit-game",
        "packageVersion": 1,
        "runtimeVersion": 1,
        "title": project["name"],
        "startScene": project["scenes"][0]["id"],
        "requiredComponents": sorted({
            component["id"]
            for scene in project["scenes"]
            for obj in scene["objects"]
            for component in obj["components"]
        }),
        "project": project,
    }
    inputs = workspace.parent
    game = inputs / "tap-targets.spawnkit.json"
    icon = inputs / "test-icon.png"
    game.write_text(json.dumps(package), encoding="utf-8")
    icon.write_bytes(fixture_png())
    create_workspace(workspace, game, icon, APPLICATION_ID, APP_NAME, VERSION_CODE, VERSION_NAME, "HEAD")


def verify(workspace):
    apk, = (workspace / "build/tasks").glob("_player-android_buildAndroidDebug/*.apk")
    aab, = (workspace / "build/tasks").glob("*/*.aab")
    lock = json.loads((workspace / "release-lock.json").read_text(encoding="utf-8"))
    for path in (apk, aab):
        with ZipFile(path) as archive:
            package, = (name for name in archive.namelist() if name.endswith("/game.spawnkit.json"))
            assert hashlib.sha256(archive.read(package)).hexdigest() == lock["gameSha256"], f"Wrong game in {path.name}"
            assert not any(name.endswith((".jks", ".keystore", "keystore.properties")) for name in archive.namelist())
    tool = "aapt2.exe" if os.name == "nt" else "aapt2"
    # The newest installed build tools: runner images change which versions they carry.
    installed = [path for path in (Path(os.environ["ANDROID_HOME"]) / "build-tools").iterdir() if (path / tool).exists()]
    newest = max(installed, key=lambda path: tuple(int(part) if part.isdigit() else 0 for part in re.split(r"[.-]", path.name)))
    aapt = newest / tool
    metadata = subprocess.check_output([aapt, "dump", "badging", apk], text=True, encoding="utf-8")
    assert f"name='{APPLICATION_ID}'" in metadata
    assert f"versionCode='{VERSION_CODE}'" in metadata
    assert f"versionName='{VERSION_NAME}'" in metadata
    assert f"application-label:'{APP_NAME}'" in metadata
    assert "application-icon-" in metadata
    assert "android.permission.INTERNET" not in metadata
    print(f"Verified the embedded game in {apk.name} and {aab.name}.")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("phase", choices=("prepare", "verify"))
    parser.add_argument("workspace", type=Path)
    args = parser.parse_args()
    (prepare if args.phase == "prepare" else verify)(args.workspace.absolute())


if __name__ == "__main__":
    main()
