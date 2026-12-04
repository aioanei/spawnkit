# Kotlin Toolchain — build system, migration status and exceptions

Decision: [ADR-0008](adr/0008-kotlin-toolchain.md). Tracking issue: [#58](https://github.com/aioanei/spawnkit/issues/58).
Release Manager use: [Release Manager build architecture](design/2026-11-20-release-manager-kotlin-toolchain.md).

The [Kotlin Toolchain](https://kotlin-toolchain.org/) (JetBrains' `kotlin` CLI with declarative `project.yaml` /
`module.yaml`) is SpawnKit's primary build, test, packaging and distribution system. Migration is incremental: both
builds read the same sources, and Gradle remains the required CI check until each gate is reproduced with evidence.

- **Pinned release:** 0.14.1 (2026-11-19), the latest stable release when adopted. The `kotlin` and `kotlin.bat`
  wrappers were downloaded from the official repository and their SHA-256 checksums matched the official installer
  scripts.
- **Status:** Alpha upstream. Do not run `kotlin update` without a reviewed PR.

## Everyday commands

The wrapper provisions the CLI, JDK, Android build pipeline, Kotlin/Native, Node/pnpm and Skiko on first use. On
Windows, use `.\kotlin.bat`. Set `KOTLIN_CLI_NO_WELCOME_BANNER=1` in scripts.

| Task | Kotlin Toolchain | Gradle (coexistence) |
|---|---|---|
| Project model | `./kotlin show modules` · `show settings -m <module>` · `show dependencies -m <module>` | — |
| Format | `./kotlin do ktlintFormat` | `./gradlew spotlessApply` |
| Lint | `./kotlin check ktlint` | `./gradlew spotlessCheck` |
| Tests per platform | `./kotlin test -p jvm -p android` · `-p mingwX64` (Windows) · `-p linuxX64` (Linux) · `-p iosSimulatorArm64` (macOS) | `./gradlew allJvmAndWebTests`, `localNativeTests` |
| One module | `./kotlin test -m runtime -p jvm` (module name = directory name) | `./gradlew :core:runtime:jvmTest` |
| Creator apps | `./kotlin run -m desktopApp` · `run -m webApp` · `run -m androidApp` · `run -m iosApp -p iosSimulatorArm64` (macOS) | `:app:desktopApp:run` etc. |
| Packages | `./kotlin build -m androidApp` (debug APK) · `package -m androidApp` (release AAB) · `package -m desktopApp` / `-m server` (executable JAR) | `assembleDebug` etc. |
| Server | `./kotlin run -m server` | `./gradlew :server:run` |

Do not run `./kotlin test` without `-p` on a developer machine. It also starts Wasm browser tests and iOS tests,
which have the environment requirements described below.

## Project layout

- `project.yaml` lists every module and the local plugins.
- `toolchain/*.module-template.yaml` replaces the `build-logic` convention plugins:
  - `kotlin` holds the Kotlin, JDK and JVM release pins.
  - `android` holds the SDK levels and build tools.
  - `core-library` holds explicit API and warnings-as-errors.
  - `compose` and `compose-library` hold the Compose Multiplatform toolchain and UI libraries.
  - `lint` enables ktlint.
- `plugins/embedded-templates` generates `dev.spawnkit.templates.EmbeddedTemplates` from `templates/*/project.json`.
  It replaces the Gradle task of the same purpose.
- `plugins/ktlint` provides the `ktlint` check and the `ktlintFormat` command. It uses the same ktlint version and
  `.editorconfig` as Spotless.
- Multiplatform sources use the Toolchain layout: `src/`, `src@jvm/`, `src@android/`, `src@ios/`, `src@web/`,
  `test/`, `test@jvm/`, `composeResources/`.
  - Gradle reads the same directories through `ToolchainLayout.kt` in `build-logic`. It applies to modules that
    contain a `module.yaml`.
  - `app/desktopApp` and `server` keep `src/main/kotlin` through `layout: maven-like`.
- `app/androidApp` follows the `android/app` layout: `src/AndroidManifest.xml`, `src/`, `res/`.
- `app/webApp` follows the `wasm-js/app` layout. Its `index.html` uses the Toolchain's `{{kotlin.scripts}}`
  placeholder; a Gradle-only resource filter substitutes `webApp.js` until Gradle is retired.
- Versions live in `gradle/libs.versions.toml` (`$libs.*`). Settings-level versions are pinned outside it: Kotlin and
  Compose in `toolchain/` templates, serialization in `core/model/module.yaml`, Ktor in `server/module.yaml`, and the
  Android target SDK in `app/androidApp/module.yaml`. Keep them in step with the catalog until Gradle is removed; a
  version bump PR must change both.
- Shared JVM modules target Java 11 in both builds. Gradle's convention pins the JVM bytecode target as well as the
  Android target, so running Gradle from an IDE's newer JDK cannot produce classes that fail in Java 21 test hosts.

## Verified compatibility (Windows 11 host, 2026-11-20)

| Area | Result with Toolchain 0.14.1 | Evidence |
|---|---|---|
| KMP engine libraries (`core/*`, `samples/runtimeProbe`) | **Supported.** Explicit API strict and warnings as errors via settings. | `kotlin test -p jvm`, `-p android` and `-p mingwX64`: 231/231 each, the same counts as Gradle's `jvmTest`, `testAndroidHostTest` and `mingwX64Test` on the same sources. `kotlin build -p linuxX64`: success. |
| Determinism golden (cross-target hash) | **Supported** on the targets above | `core/engine` golden test passes on JVM, Android host and mingwX64 |
| Kotlin 2.4.21, kotlinx.serialization 1.13.0 | **Supported** with explicit pins (Toolchain defaults: 2.4.10, 1.11.0) | `show settings`; `core/model` codec tests |
| Compose Multiplatform 1.12.2 libraries (`render`, `app/shared`) | **Supported** (default 1.12.1, pinned) | `render` 19/19 on JVM and 17/17 on Android host; `shared` 16/16 Compose UI tests on JVM. Same counts as Gradle. |
| Compose resources | **Supported.** The package is pinned to the Gradle-generated `spawnkit.render.generated.resources`. | Font present in APK assets and in the Wasm bundle |
| Generated sources (embedded templates) | **Local plugin** with `directory`, `packageName` and `objectName` settings; `core/templates` embeds `templates/`, `core/presets` embeds `presets/` (C10) | Template-loading and preset tests pass; plugin unit tests 3/3 |
| ktlint / Spotless | **Local plugin**, enabled through a template | Zero violations repository-wide. A planted violation fails the check, and `ktlintFormat` fixes it. |
| Ktor server | **Supported** (`settings.ktor`, BOM 3.6.1) | Test 1/1. The executable JAR answers `GET /health` with `200 ok`. |
| Android creator app | **Supported**: debug APK (`build`), release AAB with R8 (`package`), keystore signing settings | Toolchain APK on the API 36 emulator: rules built with taps, then played to "Score: 1" ([capture](media/android-toolchain-rules-play.png)) |
| Desktop creator app | **Supported** as an executable JAR | The JAR launches the builder ([capture](media/desktop-toolchain-builder.png)) |
| Web creator, Wasm | **Supported** (`wasm-js/app` build output) | The bundle renders the builder in headless Chrome ([capture](media/web-toolchain-builder.png)) |
| Web creator, Kotlin/JS | **Not supported**: `js/app` is an incomplete preview that cannot run or package | Exception G3 |
| Kotlin/JS tests | **Not supported** in 0.14.1 | `kotlin test -p js`: "No test tasks were found for platforms: JS". Exception G1. |
| Wasm tests | **Supported in a headless browser via Playwright** (Gradle uses Node). Must not run on hosts with an ancestor `package.json` (known issue 1). | Browser tests pass on `main`. See [K2 evidence](#k2-ci-parity). |
| linuxX64 / iOS simulator tests | **Supported** | CI (PR #65): linuxX64 231/231 on the Linux runner; `kotlin test -p iosSimulatorArm64` 248/248 on the macOS runner |
| iOS creator app | **Supported** as an `ios/app` module with a Toolchain-generated Xcode project. | [Run the iOS creator](#ios-creator) |
| Desktop installers (MSI, DMG, DEB) | **Not supported** (package formats: `jar`, `executable-jar`, `aab`, `maven-central-bundle`, `ipa`) | Exception G4 |
| Multi-target benchmark executables | Application products are single-platform, and JS applications cannot run | Exception G6 |
| Koog | Not in the repository yet; the `ai` module arrives with C7. Koog is a plain multiplatform library with no build plugin, so `$libs` dependencies suffice. | To be verified in the C7 PR |
| AI tooling | Official skills and the kotlinlang MCP server are configured for Claude Code and Codex. The Toolchain's Compose Hot Reload MCP server is available on demand. | See [AI-assisted development](#ai-assisted-development) |

## K2 CI parity

The `kotlin-toolchain` job passed on five consecutive pushes to `main` in the following runs.
[`4beac33`](https://github.com/aioanei/spawnkit/actions/runs/45084756926/job/137400821050),
[`b3170c33`](https://github.com/aioanei/spawnkit/actions/runs/45086959807/job/137407675823),
[`28c9c6e`](https://github.com/aioanei/spawnkit/actions/runs/45090212529/job/137417829326),
[`df9ce37`](https://github.com/aioanei/spawnkit/actions/runs/45097027127/job/137438991846) and
[`e6823ca`](https://github.com/aioanei/spawnkit/actions/runs/45174695215/job/137692810790).
The macOS workflow was cancelled on the first two pushes and passed on
[`28c9c6e`](https://github.com/aioanei/spawnkit/actions/runs/45090212551),
[`df9ce37`](https://github.com/aioanei/spawnkit/actions/runs/45097027079) and
[`e6823ca`](https://github.com/aioanei/spawnkit/actions/runs/45174695160).
The same Toolchain workflow and wrapper also passed at
[`49edf5e`](https://github.com/aioanei/spawnkit/actions/runs/46420767004/job/141855036574),
including browser Wasm tests and server, desktop and Android packages. The
[macOS job for that commit](https://github.com/aioanei/spawnkit/actions/runs/46420766893/job/141855036437)
passed the Toolchain simulator tests and linked the Gradle framework.

| Target at `49edf5e` | Gradle tests passed | Toolchain tests passed |
|---|---:|---:|
| JVM (including server) | 666 | 669 |
| Android host | 402 | 402 |
| Kotlin/JS (Node) | 385 | Unsupported in 0.14.1 |
| Wasm (Node / Chromium) | 385 (Node) | 402 (Chromium) |
| linuxX64 | 341 | 341 |
| iOS simulator | 402 | 402 |

Gradle's XML reports come from the [Linux comparison run](https://github.com/aioanei/spawnkit/actions/runs/46545033615)
and the [macOS comparison run](https://github.com/aioanei/spawnkit/actions/runs/46545033543), which used the source
at `49edf5e`. The Toolchain totals come from its test logs. The three extra JVM tests exercise the local
`embedded-templates` plugin. The Toolchain also runs 17 common `render` tests in Chromium. Gradle's Wasm suite
covers the other modules under Node.

CI uploads Gradle XML as `gradle-test-results` and `gradle-ios-test-results`. Count the `tests` attributes of
`testsuite` elements, less failures, errors and skipped tests, grouped by the Gradle task directory. The Toolchain
prints results in a separate CI step per target. Count `tests successful` for JVM and Android host and individual
`Passed` events for the other targets.

`./kotlin test -p js` at that revision still returns `No test tasks were found for platforms: JS` with the pinned
0.14.1 wrapper. Keep Gradle's `jsNodeTest` and JS compilation for the supported JS target. The two Wasm suites
exercise different hosts, Node and Chromium. Until the migration records a decision on Node coverage, both jobs run
their suites.

The K2 plan calls for both workflows to pass on five consecutive pushes to `main`. The current ruleset requires
`build`. The owner changes the ruleset to require `kotlin-toolchain` before the duplicated Gradle gates are removed.

## Gradle exceptions (each has a revisit trigger)

| # | Kept on Gradle | Verified reason | Revisit when |
|---|---|---|---|
| G1 | Kotlin/JS tests (`jsNodeTest`) | No JS test tasks in Toolchain 0.14.1 | Every Toolchain release; drop when `-p js` tests run |
| G2 | Wasm tests under Node (`wasmJsNodeTest`) | Toolchain's browser step is green on `main`; it exercises Chromium while Gradle exercises Node | When Node is supported by the Toolchain or the project drops Node coverage for Wasm |
| G3 | Kotlin/JS creator bundle (`app/webApp` JS target) | `js/app` cannot run or package | When `js/app` leaves preview; the Wasm creator is the primary web target |
| G4 | Desktop installers (`compose.desktop.nativeDistributions`) | No installer formats | Replace with a `jpackage` local plugin per OS worker (Release Manager K6) |
| G6 | `benchmarks/runtimeStorage` multi-target executables | Single-platform app products; JS apps cannot run | When restructured into per-platform app modules, or when the Toolchain adds multi-platform runnable products |
| G7 | Required CI check `build` | Toolchain parity must be proven on `main` first | K2 exit criteria in the [plan](plans/2026-11-20-engine-foundation-revision.md#kotlin-toolchain-track-k) |
| G8 | Spotless for `build-logic`, `*.gradle.kts` and the local plugin sources (`plugins/*`) | Gradle-only files; the `lint` template is not applied to plugin modules themselves | K4: delete the Gradle files and lint `plugins/*` from the Toolchain (for example an aggregate ktlint task) before removing Spotless |

## iOS creator

On macOS with Xcode and an installed iOS simulator runtime, use `./kotlin build -m iosApp -p iosSimulatorArm64`
or `./kotlin run -m iosApp -p iosSimulatorArm64`. Add `-d <simulator-udid>` to choose a device. CI launches the
app and uploads a screenshot to the `spawnkit-ios-simulator` artifact. When the Toolchain reports its intermittent
[simulator destination error](upstream/kotlin-toolchain-ios-destination.md), CI installs and launches the Toolchain's
built app with `simctl`.

The project in `app/iosApp/module.xcodeproj` comes from the pinned Toolchain's project generator. It keeps the
SpawnKit bundle identifier, app icon, accent color and iOS 18.2 minimum deployment version. The `ios/app` module
depends on `app/shared` and uses `KotlinModules` to call the existing Compose entry point.

The creator keeps recovery drafts on iOS. Project file picking and release from iOS await platform implementations.
Signing a device build or IPA needs an Apple development team configured in Xcode.

## Known issues

1. **Wasm test provisioning writes outside the project.** Before Wasm browser tests, the Toolchain runs
   `pnpm add playwright@<version>` without a project-local `package.json`. pnpm then uses the nearest ancestor
   `package.json`. On a machine whose home directory holds a Node project, that project gained a Playwright
   dependency, `pnpm-lock.yaml`, `pnpm-workspace.yaml`, and a pnpm-managed `node_modules`.
   - Observed on the Windows development machine on 2026-11-20. The project was restored from its npm lockfile.
   - Build-time `npmInstall` for `wasm-js/app` is not affected: it uses its own directory.
   - Do not run `kotlin test -p wasmJs` where any ancestor directory of the repository contains a `package.json`.
   - CI runners are unaffected.
   - To be reported upstream (YouTrack `KTC`): [ready-to-file report](upstream/kotlin-toolchain-wasm-pnpm-ancestor.md).
2. **Android release builds always run R8.** Shrinking and resource shrinking are on, whereas Gradle has minify off.
   Release AAB packaging succeeds; runtime of a shrunk release build has not yet been verified on a device. Add
   `proguard-rules.pro` keep rules if reflection-based code appears.
3. **Default Android build tools.** The Toolchain default (37.0.0) was not installed locally, so the `android`
   template pins 36.0.0, which AGP 9.1.1 also uses.
4. **Output paths are internal.** Examples: `build/tasks/_androidApp_buildAndroidDebug/*.apk`,
   `build/tasks/_webApp_buildWasmJsAppWasmJsDebug/`. Upstream marks them as subject to change, so CI and the
   Release Manager must read the path that `package` prints, or use a staging plugin.
5. **Long Windows paths.** The Android pipeline nests intermediates deeply under `build/tasks/` (for example
   `_androidApp_buildAndroidDebug/gradle-project/build/_app_androidApp/intermediates/...`), beyond 260 characters
   in this checkout. Builds succeeded, but Git and some tools warn. On Windows, enable long paths (`git config
   core.longpaths true` and the OS `LongPathsEnabled` policy), or clone to a short path.
6. **Serving Wasm bundles locally.** Some static servers (Python's `http.server` on Windows) serve `.mjs` as
   `text/plain`, and browsers refuse to load it. Serve `.mjs` as `text/javascript`.

## AI-assisted development

- **Skills.** The official [Kotlin agent skills](https://github.com/Kotlin/kotlin-agent-skills) (Apache-2.0) are
  vendored and locked by `skills-lock.json`. Claude Code reads them from `.claude/skills/` and Codex from
  `.agents/skills/`. Restore or update them with `npx skills experimental_install` / `npx skills update -p`.
  Installed skills:
  - `kotlin-tooling-kotlin-toolchain`: everyday Toolchain work.
  - `kotlin-tooling-gradle-to-kotlin-toolchain-project` and `kotlin-tooling-gradle-to-kotlin-toolchain-plugin`:
    migration.
  - `kotlin-tooling-kotlin-toolchain-plugin-authoring`: local plugins.
  - `kotlin-tooling-native-build-performance`: slow iOS and native builds.
  - `kotlin-tooling-java-to-kotlin`.
- **Kotlin documentation MCP server** (`https://mcp.kotlinlang.org/mcp`). Configured in `.mcp.json` for Claude Code
  and `.codex/config.toml` for Codex. Each tool asks once before trusting project servers.
- **Compose Hot Reload MCP server** (`kotlin compose-hot-reload-mcp-server`). It talks to a running
  `kotlin run --compose-hot-reload` desktop session. It is useful while iterating on builder UI, but it is only
  meaningful with a live session and its command differs on Windows (`kotlin.bat`). Add it locally when needed
  (`claude mcp add --scope local ...`) instead of committing it.
- **Token budget.** Prefer `kotlin show settings -m <module>` and `show dependencies` over reading generated files.
  Prefer the skills' migration checklists over re-deriving Toolchain semantics.

## Migration log

- **K1 (this increment).**
  - Wrappers pinned.
  - Every Gradle module except `benchmarks/runtimeStorage` has a `module.yaml`; all sources were moved to the
    Toolchain layout without content changes.
  - Templates and local plugins added.
  - Gradle reads the new layout.
  - The CI `kotlin-toolchain` job and an iOS Toolchain step were added.
  - Skills and MCP were configured.
- **Remaining:**
  - K2: Toolchain becomes the required CI check.
  - K4: Gradle removal, except recorded exceptions.
  - K5–K6: Release Manager build service.

  See the [plan](plans/2026-11-20-engine-foundation-revision.md#kotlin-toolchain-track-k).
