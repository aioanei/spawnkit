# SpawnKit

Build and play 2D games in a visual editor on Android, iOS, desktop, and the web. Add objects, wire up When / If / Do
rules, and press **Play** to try the game in the editor. Export a standalone browser game from Android or desktop.
Signed-in creators can publish a game to the Arcade.

## Try it in two minutes

Choose **Start creating** to open the browser editor as a guest. The first download can take longer on a slow
connection. [Public Studio](https://noslopify.com/).

The demo links start at the first playable scene. To follow the editing steps, run this checkout and choose
**Project → New game…**. On first launch, **Or open → A template** goes straight to the picker.

| Browser demo | What to try in the builder |
| --- | --- |
| [Forest Quest](https://noslopify.com/?play=forest-quest) | Press the editor’s **Play**, then tap **Play** on the title screen. Hold Right to collect three coins, push the crate and reach the flag. Click the canvas first when using a keyboard. Back in the editor, select **Forest → Camera** in the scene tools, open **Object** or **Properties**, and change **View** to **Isometric 2.5D**. |
| [Tap Targets](https://noslopify.com/?play=tap-targets) | Tap the moving targets before the countdown runs out. In the editor, open the **Play** scene and select **Timer** to inspect the rule that counts down. |

The same runtime plays both games. Forest Quest uses input actions, collision bodies and a following camera.
Tap Targets uses pointer input, timers and a score. Both projects are built with the editor’s own operations.
[Preset recipes](presets/README.md) · [Android demo captures](docs/gameplay.md#evidence-c21).

To see AI editing without an account, choose **Project → New game… → Watch the AI build a game**. The app labels
this as a replay of a recorded session. Once the changes apply, play the result or choose **Revert** in the chat.
[AI Studio](docs/ai-studio.md#ai-first-builder-c13b).

## Run from a checkout

```sh
git clone https://github.com/aioanei/spawnkit.git
cd spawnkit
```

The pinned Kotlin Toolchain wrapper downloads the CLI and its build tools on first use. Run the commands from the
repository root. On Windows, replace `./kotlin` with `.\kotlin.bat`. The Kotlin Toolchain is the
only build; there is no Gradle.

Prepare the shared browser player before running the Android creator, desktop creator or server. Build it again
after changes to the player or its dependencies.

```sh
./kotlin build -m webPlayer -v release
```

| Target | Launch |
| --- | --- |
| **Desktop (Windows, macOS, Linux)** | Run `./kotlin run -m desktopApp` from a graphical session. Use `./kotlin package -m desktopApp` to build the executable JAR. |
| **Android** | Install the Android SDK and set `ANDROID_HOME`. Install the SDK platform and build-tools versions pinned in [the Android template](toolchain/android.module-template.yaml). Start an emulator or connect a device with USB debugging, then run `./kotlin run -m androidApp`. Use `./kotlin build -m androidApp` to produce the debug APK. |
| **iOS simulator** | On macOS, install Xcode with an iOS simulator runtime, then run `./kotlin run -m iosApp -p iosSimulatorArm64`. Add `-d <simulator-udid>` to choose a device. |
| **Web (WebAssembly)** | Run `./kotlin run -m webApp` and open the local address it prints in a current desktop browser. Choose **Start creating** for the editor. Use `./kotlin build -m webApp -v release` to build a static directory for hosting. |
| **Arcade server** | Run `./kotlin run -m server` and open `http://localhost:8080/`. The Arcade and its SQLite data run locally. Local email-account testing and optional live AI setup are in the [hosting guide](docs/arcade-hosting.md). |

Run `./kotlin check ktlint` and `./kotlin test -p jvm -p android` before pushing; CI also runs the Wasm, linuxX64
and iOS tests. [Build details and platform tests](docs/kotlin-toolchain.md).

## Create, test, and release

- The **Add** panel has a Pixel Kit and editable objects. Properties, scene layout, and visual rules all use the same
  operations as the agent tools. Use **Play** to try changes in a separate play session. [Builder guide](docs/builder.md) ·
  [Gameplay and views](docs/gameplay.md#movement-physics-and-views-c21).
- Game-making tools:
  - **Feel:** sound effects from SpawnKit's own synthesizer, background music on a step grid, screen shakes, flashes
    and bursts, and hearts with damage and healing.
  - **Building:** a tile brush, Move object to scene, Copy and paste, and Play from here with collision boxes.
  - **Story:** timers, dialogue, keys, doors and checkpoints.

  Every preset game has music. [Game feel](docs/gameplay.md#background-music-147) ·
  [Two ways to create](docs/design/2026-12-02-two-ways-to-create.md).
- **Project → Release game… → Save web ZIP** on Android or desktop produces a static browser game. Extract the
  archive and serve the full folder over HTTP. For a local preview, run
  `python -m http.server 8000 --bind 127.0.0.1 --directory ./unzipped-game` and open `http://localhost:8000/`.
  The Release Manager can also publish to a configured Arcade.
  [Release guide](docs/release.md).
- Signed-in creators can save copies to their account and use live AI when their server provides it. Test ads and
  purchases use test-mode behavior. Store signing, managed native exports, and marketplace transactions are roadmap
  items. [Project files](docs/project-persistence.md) · [AI Studio](docs/ai-studio.md) ·
  [Roadmap](PLANS.md).

## Kotlin Multiplatform

Compose Multiplatform shares the editor and player UI. The runtime, rule interpreter, project editing, graphics and
gameplay run from common Kotlin sources. Koog connects the builder’s inspection and editing tools to an agent, and
Ktor runs the Arcade, accounts and hosted AI service. [Architecture](docs/ARCHITECTURE.md).

The December 6 rehearsal counted **35,645 nonblank lines of common Kotlin** out of 37,339 across client and engine
production sources (**95.5%**). Including the JVM server, the common share was **87.5%** of 40,736 lines.
`python tools/shared-kotlin.py` recounts the tracked sources. It excludes tests, generated output, tooling and
benchmarks, and counts source sets shared by only a subset of targets in the platform-specific total.

[Contest screencast script and rehearsal](docs/contest/screencast.md) · [Progress](PROGRESS.md).

## License

[Apache License 2.0](LICENSE) · [Third-party notices](docs/THIRD_PARTY.md)
