# Standalone Android release workspace

The workspace builder is the first part of the Android release service tracked in
[#62](https://github.com/aioanei/spawnkit/issues/62). It takes a game package from a web release ZIP and a square PNG.
It assembles an Android player with its own application ID, version, launcher name and icon. The installed player
opens the embedded game with the same runtime as the builder's Play mode.

Run this from a trusted SpawnKit checkout on a machine with Python 3.12 or later and the
[Android SDK configured](../../docs/kotlin-toolchain.md#everyday-commands). The parent of the output folder must exist.

```sh
python tools/android-release/workspace.py \
  --out /tmp/forest-release \
  --game /tmp/web-export/game.spawnkit.json \
  --icon /tmp/forest-icon.png \
  --application-id com.example.forestquest \
  --name "Forest Quest" \
  --version-code 1 \
  --version-name 1.0.0
cd /tmp/forest-release
./kotlin build -m player-android
./kotlin package -m player-android
```

Use `kotlin.bat` on Windows. The generator finishes by running `./kotlin check android-release -m player-android`,
which validates the package with the standard engine, checks the PNG, and prepares the embedded game and launcher
resources; the Android build cannot run that step by itself, so run the check again after changing anything under
`player-android/game`. The generator creates the destination only after the check passes, so you can fix rejected
inputs and retry at the same path. `--no-prepare` writes the workspace for manual validation. The launcher icon must
be square and 512 to 1024 pixels on each side.
The build produces a debug APK for installation. The package command produces an unsigned release AAB.

The generator takes the wrapper, templates, dependency catalog and runtime sources from one Git commit. It writes the
commit and hashes of the two supplied files in `release-lock.json`. The current checkout's `HEAD` is the default.
Operators can pin a reviewed commit with `--revision`. The generator reads the dependency catalog from that revision,
including `gradle/libs.versions.toml` in revisions before K4. Only fixed resource paths receive the game and icon.

This command runs at a developer or build-worker terminal. The hosted job API, sandbox, signing and creator's
Release Manager flow are upcoming parts of K5. The generated app uses the existing test ad and purchase behavior.

The Tap Targets fixture built both formats. The APK launched on an Android API 36 emulator and accepted a tap
that raised the score to 1. [Standalone player capture](../../docs/media/android-standalone-release.png).
