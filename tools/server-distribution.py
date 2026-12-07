"""Package the server as the distribution ZIP the host installer accepts (K4).

Run `./kotlin build -m webPlayer -v release` and `./kotlin package -m server` first. The Toolchain's executable JAR
nests the server's classes and libraries (Spring Boot loader layout). This script unpacks them into the layout
Gradle's installDist produced: bin/server launchers, the server's own classes as lib/spawnkit-server.jar and each
library JAR beside it. So tools/host/spawnkit-install and the systemd unit
(`java -cp "/opt/spawnkit/lib/*" dev.spawnkit.ApplicationKt`) work unchanged.
Usage: python3 tools/server-distribution.py OUTPUT.zip
"""

import io
import re
import sys
import zipfile
from pathlib import Path, PurePosixPath

ROOT = Path(__file__).resolve().parents[1]
CLASSES = "BOOT-INF/classes/"
LIBRARIES = "BOOT-INF/lib/"
# The installer accepts only these library names (tools/host/spawnkit-install).
JAR_NAME = re.compile(r"[A-Za-z0-9_.+-]+[.]jar")

UNIX = """#!/bin/sh
exec java -Dio.ktor.development=false -cp "$(dirname "$0")/../lib/*" dev.spawnkit.ApplicationKt "$@"
"""
WINDOWS = r"""@echo off
java -Dio.ktor.development=false -cp "%~dp0..\lib\*" dev.spawnkit.ApplicationKt %*
""".replace("\n", "\r\n")


def server_jar():
    jars = sorted((ROOT / "build/tasks").glob("_server_executableJarJvm/*.jar"))
    if len(jars) != 1:
        sys.exit(f"Run ./kotlin package -m server first: expected one server JAR, found {len(jars)}.")
    return jars[0]


def classes_jar(source):
    """The server's own classes and resources as a plain JAR."""
    buffer = io.BytesIO()
    with zipfile.ZipFile(buffer, "w", zipfile.ZIP_DEFLATED) as classes:
        classes.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\nMain-Class: dev.spawnkit.ApplicationKt\r\n\r\n")
        for entry in source.infolist():
            if entry.filename.startswith(CLASSES) and not entry.is_dir() and entry.filename != CLASSES + "META-INF/MANIFEST.MF":
                classes.writestr(entry.filename[len(CLASSES):], source.read(entry))
    return buffer.getvalue()


def main():
    if len(sys.argv) != 2:
        sys.exit(__doc__)
    output = Path(sys.argv[1])
    with zipfile.ZipFile(server_jar()) as source, zipfile.ZipFile(output, "w", zipfile.ZIP_DEFLATED) as archive:
        launcher = zipfile.ZipInfo("bin/server")
        launcher.external_attr = 0o755 << 16
        archive.writestr(launcher, UNIX)
        archive.writestr("bin/server.bat", WINDOWS)
        archive.writestr("lib/spawnkit-server.jar", classes_jar(source))
        for entry in source.infolist():
            if not entry.filename.startswith(LIBRARIES) or entry.is_dir():
                continue
            name = PurePosixPath(entry.filename).name
            if not JAR_NAME.fullmatch(name) or name == "spawnkit-server.jar":
                sys.exit(f"Unexpected library name in the server JAR: {entry.filename}")
            # Stored libraries are already compressed.
            archive.writestr(zipfile.ZipInfo("lib/" + name, entry.date_time), source.read(entry), zipfile.ZIP_STORED)
    print(output)


if __name__ == "__main__":
    main()
