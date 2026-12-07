"""Assemble the inputs for a standalone SpawnKit Android build."""

import argparse
import hashlib
import io
import json
import os
import re
import subprocess
import tarfile
import tempfile
from pathlib import Path


ROOT = Path(__file__).resolve().parents[2]
PLAYER_TEMPLATE = "tools/android-release/player"
MODULES = (
    "core/model",
    "core/templates",
    "core/engine",
    "core/runtime",
    "core/program",
    "core/graphics",
    "core/editing",
    "core/gameplay",
    "render",
    "player/playerKit",
    "plugins/embedded-templates",
    "plugins/ktlint",
    "plugins/spawnkit-release",
)
PLUGINS = ("embedded-templates", "ktlint", "spawnkit-release")
MAX_GAME_BYTES = 3 * (10 * 1024 * 1024 + 64 * 1024)
MAX_ICON_BYTES = 4 * 1024 * 1024
ANDROID_ID = re.compile(r"(?:[a-zA-Z][a-zA-Z0-9_]*\.)+[a-zA-Z][a-zA-Z0-9_]*")


def read_bounded(path, limit, label):
    with path.open("rb") as stream:
        contents = stream.read(limit + 1)
    if not contents or len(contents) > limit:
        raise ValueError(f"{label} is empty or too large")
    return contents


def clean_label(value, max_length, label):
    if value != value.strip() or not 1 <= len(value) <= max_length or not value.isprintable():
        raise ValueError(f"{label} must contain 1–{max_length} printable characters without surrounding spaces")
    # module.yaml reads $ as the start of a catalog or property reference, even inside quotes.
    if "$" in value:
        raise ValueError(f"{label} cannot contain $")
    return value


def module_dependencies(text):
    """The `//path` dependencies, including entries with qualifiers or comments."""
    return set(re.findall(r"^[ \t]*-[ \t]+//([A-Za-z0-9_./-]+)[ \t]*(?=[:#]|$)", text, flags=re.MULTILINE))


def check_closed(commit):
    """Fails when a copied module depends on a module the workspace does not copy, naming both."""
    for module in (*MODULES, PLAYER_TEMPLATE):
        name = "module.yaml.in" if module == PLAYER_TEMPLATE else "module.yaml"
        text = subprocess.check_output(["git", "show", f"{commit}:{module}/{name}"], cwd=ROOT, text=True, encoding="utf-8")
        missing = sorted(module_dependencies(text) - set(MODULES) - {"toolchain"})
        missing = [item for item in missing if not item.startswith("toolchain/")]
        if missing:
            raise ValueError(f"{module} depends on {', '.join(missing)}; add it to MODULES in tools/android-release/workspace.py")


def catalog_path(commit):
    paths = ("libs.versions.toml", "gradle/libs.versions.toml")
    available = subprocess.check_output(
        ["git", "ls-tree", "--name-only", commit, "--", *paths], cwd=ROOT, text=True
    ).splitlines()
    for path in paths:
        if path in available:
            return path
    raise ValueError("The chosen SpawnKit revision has no dependency catalog")


def prepare_release(workspace):
    """Runs the release check, which validates the game and writes the launcher resources the Android build needs.

    The Toolchain cannot declare Android resources as a plugin task's output, so a plain build would not run it first:
    the workspace is prepared here, ready for `build` and `package`.
    """
    wrapper = workspace / ("kotlin.bat" if os.name == "nt" else "kotlin")
    subprocess.run([str(wrapper), "check", "android-release", "-m", "player-android"], cwd=workspace, check=True)


def create_workspace(output, game_file, icon_file, application_id, name, version_code, version_name, revision, prepare=True):
    """Write a new workspace from the selected, trusted SpawnKit Git revision, prepared for `build` unless [prepare] is off."""
    if not ANDROID_ID.fullmatch(application_id) or len(application_id) > 255:
        raise ValueError("Choose an Android application ID such as com.example.mygame")
    if application_id == "dev.spawnkit":
        raise ValueError("Choose an application ID other than the SpawnKit creator's ID")
    if not 1 <= version_code <= 2_100_000_000:
        raise ValueError("Choose a version code from 1 to 2100000000")
    name = clean_label(name, 80, "App name")
    version_name = clean_label(version_name, 80, "Version name")
    if output.exists() or output.is_symlink():
        raise ValueError("Choose a new directory for the release workspace")
    game = read_bounded(game_file, MAX_GAME_BYTES, "The game package")
    icon = read_bounded(icon_file, MAX_ICON_BYTES, "The launcher icon")
    commit = subprocess.check_output(
        ["git", "rev-parse", "--verify", "--end-of-options", f"{revision}^{{commit}}"], cwd=ROOT, text=True
    ).strip()
    check_closed(commit)
    source = subprocess.check_output(
        [
            "git", "archive", "--format=tar", commit, "--", *MODULES, PLAYER_TEMPLATE,
            "kotlin", "kotlin.bat", "toolchain", "templates", catalog_path(commit),
            ".editorconfig", "LICENSE", "docs/THIRD_PARTY.md",
        ],
        cwd=ROOT,
    )
    with tempfile.TemporaryDirectory(prefix=".spawnkit-release-", dir=output.parent) as stage:
        workspace = Path(stage) / "workspace"
        with tarfile.open(fileobj=io.BytesIO(source)) as archive:
            if any(not (entry.isfile() or entry.isdir()) for entry in archive.getmembers()):
                raise ValueError("The release source must contain regular files and directories")
            archive.extractall(workspace, filter="data")
        player = workspace / "player-android"
        (workspace / PLAYER_TEMPLATE).rename(player)
        module_template = player / "module.yaml.in"
        (player / "module.yaml").write_text(
            module_template.read_text(encoding="utf-8").format(
                application_id=json.dumps(application_id),
                name=json.dumps(name, ensure_ascii=False),
                version_code=version_code,
                version_name=json.dumps(version_name, ensure_ascii=False),
            ),
            encoding="utf-8",
        )
        module_template.unlink()
        (workspace / "project.yaml").write_text(
            "modules:\n" + "".join(f"  - {item}\n" for item in sorted((*MODULES, "player-android")))
            + "plugins:\n" + "".join(f"  - ./plugins/{item}\n" for item in PLUGINS),
            encoding="utf-8",
        )
        (player / "game").mkdir()
        (player / "game/game.spawnkit.json").write_bytes(game)
        (player / "game/icon.png").write_bytes(icon)
        lock = {
            "spawnkitCommit": commit,
            "gameSha256": hashlib.sha256(game).hexdigest(),
            "iconSha256": hashlib.sha256(icon).hexdigest(),
        }
        (workspace / "release-lock.json").write_text(json.dumps(lock, indent=2) + "\n", encoding="utf-8")
        if prepare:
            prepare_release(workspace)
        workspace.rename(output)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out", type=Path, required=True, help="New directory for the workspace")
    parser.add_argument("--game", type=Path, required=True, help="Release Manager game package")
    parser.add_argument("--icon", type=Path, required=True, help="Square PNG launcher icon, 512 to 1024 pixels")
    parser.add_argument("--application-id", required=True)
    parser.add_argument("--name", required=True)
    parser.add_argument("--version-code", type=int, required=True)
    parser.add_argument("--version-name", required=True)
    parser.add_argument("--revision", default="HEAD", help="Trusted SpawnKit source revision")
    parser.add_argument("--no-prepare", action="store_true", help="Skip the release check; run it before building")
    args = parser.parse_args()
    try:
        create_workspace(
            args.out.absolute(), args.game, args.icon, args.application_id,
            args.name, args.version_code, args.version_name, args.revision, prepare=not args.no_prepare,
        )
    except (OSError, ValueError, subprocess.CalledProcessError) as problem:
        parser.exit(1, f"{problem}\n")


if __name__ == "__main__":
    main()
