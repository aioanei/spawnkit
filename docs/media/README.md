# Renderer verification captures

These are captures of the real bundled Platformer Adventure project running through `GameView` in Wasm,
with the [test-only preview](../../tools/render-smoke/README.md). Touch controls are explicitly enabled by that
fixture. The creator app still has its initial shell; these images do not claim otherwise.

| Capture | Viewport | Verified appearance |
|---|---|---|
| [Initial view](wasm-gameview-wide.png) | 1600×1000 | Readable bundled-font Coins/Deaths HUD, real scene, touch buttons |
| [After collection](wasm-gameview-collected.png) | 1600×1000 | Player moved through browser keyboard input and HUD updated to Coins 1 |
| [Tall viewport](wasm-gameview-tall.png) | 1080×2400 | Centered full virtual viewport, vertical letterboxing, readable HUD and touch controls |
| [Ultra-wide viewport](wasm-gameview-ultrawide.png) | 3440×1000 | Centered full virtual viewport and horizontal letterboxing |

The [browser smoke report](renderer-smoke-report.json) records Chrome's version and six passing check groups:
font/world startup, keyboard movement/collection/release, jumping, real tab blur and refocus, two simultaneous
touch points and cancellation, and viewport captures. The run ended with 3 coins, 0 deaths and no uncaught
browser exceptions. The PNGs were also inspected for readable text and correct framing.

The focus-loss check failed before lifecycle-based input cleanup: returning from another tab without a key-up
left the player moving. It passes with that fix. Touch is browser-emulated; physical Android/iOS device checks
remain part of the exported-player task, not a claim made by these images.

## Kotlin Toolchain builds (issue #58)

Artifacts built by the Kotlin Toolchain 0.14.1 rather than Gradle, captured on 2026-11-20:

| Capture | Artifact | Verified behaviour |
|---|---|---|
| [Android rules played](android-toolchain-rules-play.png) | `kotlin build -m androidApp` debug APK on the API 36 emulator | `tools/android-rules-smoke.py` built the Score + collect rules with real taps; play shows "Score: 1" |
| [Desktop builder](desktop-toolchain-builder.png) | `kotlin package -m desktopApp` executable JAR | The builder window opens with no errors on stderr |
| [Web builder](web-toolchain-builder.png) | `kotlin build -m webApp` Wasm bundle, served locally | Headless Chrome renders the expanded builder; no uncaught exceptions |
| [Grayscale builder, desktop](grayscale-builder-desktop.png), [phone](grayscale-builder-phone.png) | `StudioLayoutUiTest` screenshots (C19) | The top bar, underlined tabs, stage frame with corner marks and two-tone selection |
| [Grayscale left column](grayscale-rows-desktop.png) | `StudioRowsUiTest` screenshot (C19) | 208 dp column, even Add objects tray, selected row with its ink bar |
| [AI change, desktop](grayscale-ai-change-desktop.png), [phone](grayscale-ai-change-phone.png), [signed-out example](grayscale-ai-example-desktop.png) | `AiChangeUiTest` screenshots (C19) | Prompt quote, connector rule and change card; "See the rule" open; the example and Sign in to use AI |
| [Grayscale play, phone](grayscale-play-phone.png) | `PlayRulesUiTest` screenshot (C19) | Square touch controls with a white Jump; a rule problem as a warning shape and text |
| [Grayscale Arcade, desktop](grayscale-arcade-desktop.png) | `ArcadePageTest` page in headless Chrome (C19) | Light palette, top bar with the inline mark, Play as the primary control |
| [Grayscale on Android, builder](grayscale-android-builder.png), [play](grayscale-android-play.png) | Toolchain debug APK on the API 36 emulator (C19) | `tools/android-kit-smoke.py` builds a kit level with real taps and plays it to "Score: 1" |
| [Grayscale Arcade, Android Chrome](grayscale-android-arcade.png) | `ArcadePageTest` page served locally, Chrome on the API 36 emulator (C19) | The light page fits a phone: bar, heading, Play |
| [Sign in, desktop](sign-in-desktop.png), [phone](sign-in-phone.png), [signed in](signed-in-desktop.png) | `AccountUiTest` screenshots | Grayscale sign-in with no server address, Show/Hide password, and the signed-in panel |
