"""Count shared and platform Kotlin source lines for the contest README."""

import subprocess
from pathlib import Path, PurePosixPath


ROOT = Path(__file__).resolve().parents[1]
RUNTIME_GROUPS = {"ai", "app", "core", "player", "render", "server"}
COMMON_MODULES = {"ai", "app/shared", "player/playerKit", "player/shared", "render"}


def main():
    tracked = subprocess.check_output(["git", "ls-files", "-z", "--", "*.kt"], cwd=ROOT, encoding="utf-8")
    common = platform = server = 0
    for name in filter(None, tracked.split("\0")):
        groups = PurePosixPath(name).parts
        if groups[0] not in RUNTIME_GROUPS:
            continue
        split = 2 if groups[0] in {"app", "core", "player"} else 1
        if len(groups) <= split + 1:
            continue
        module = "/".join(groups[:split])
        source = groups[split]
        if source != "src" and not source.startswith("src@"):
            continue
        if groups[split + 1] == "test":
            continue
        lines = sum(bool(line.strip()) for line in (ROOT / name).read_text(encoding="utf-8").splitlines())
        if module == "server":
            server += lines
        elif source == "src" and (module in COMMON_MODULES or groups[0] == "core"):
            common += lines
        else:
            platform += lines
    client_total = common + platform
    print(f"Common: {common:,} nonblank lines")
    print(f"Platform or subset-specific: {platform:,}")
    print(f"Server: {server:,}")
    print(f"Common share without server: {common / client_total:.1%}")
    print(f"Common share with server: {common / (client_total + server):.1%}")


if __name__ == "__main__":
    main()
