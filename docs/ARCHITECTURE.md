# SpawnKit Architecture

This document describes the system as built. Decisions and their reasons live in [ADRs](adr/); the product vision
and roadmap live in the [original design document](design/2026-11-19-spawnkit-design.md).


## At a glance (2026-12-06)

SpawnKit is one Kotlin Multiplatform codebase: a 2D game engine, a no-code builder and the players that run the
games. The builder runs on Android, desktop, iOS and the web, and creators release games from it. About 95% of
the Kotlin that ships in the apps is common code (`python tools/shared-kotlin.py`).

This section is the map as of 2026-12-06; the [module table](../AGENTS.md#module-map) and the linked docs have the
detail. The sections after it record how the engine was built, increment by increment.

### Layers

```mermaid
flowchart TD
    runtime["core/runtime<br/>world, components, scheduler, checkpoints"]
    program["core/program<br/>typed programs, resumable VM"]
    graphics["core/graphics<br/>transforms, shapes, sprites, text, camera, render lists"]
    editing["core/editing<br/>workspace, typed operations, undo, catalog"]
    gameplay["core/gameplay<br/>StandardEngine, rule blocks, physics, kit"]
    presets["core/presets<br/>preset games"]
    render["render<br/>RuntimeCanvas (Compose)"]
    playerKit["player/playerKit<br/>PlaySession, GamePlayer"]
    ai["ai<br/>agent toolbox, Koog adapter, replay"]
    app["app/shared + app/*App<br/>the builder"]
    web["player/webPlayer<br/>exported web player"]
    server["server (Ktor)<br/>Arcade, accounts, sync, hosted AI"]

    program --> runtime
    graphics --> runtime
    editing --> runtime & graphics & program
    gameplay --> editing
    presets --> editing
    render --> graphics
    playerKit --> gameplay & render
    ai --> gameplay & presets
    app --> ai & playerKit & presets
    web --> playerKit
    server --> gameplay & ai
```

`core/*` modules build for every target (JVM, Android, iOS, JS, Wasm, Windows and Linux native). Compose modules
leave out the two native desktop targets. The server is JVM only.

### From a project to pixels

1. **Project.** A game is a `Project`: scenes of objects, each with component values and rules. JSON is only how it
   is stored ([project files](project-persistence.md)).
2. **Operations.** Every change goes through a typed, validated `EditOperation` that can be undone. The builder's
   controls and AI agents call the same operations ([operation catalog](operation-catalog.md)).
3. **World.** Play builds a fresh `World` from a scene. Components come from installed descriptors, and rules are
   compiled `core/program` handlers that run in a resumable VM
   ([programs](runtime-programs.md), [descriptors](runtime-descriptors.md)).
4. **Tick.** `StandardEngine` steps the world at a fixed 60 Hz: input actions, controls, physics, movers, rules,
   then requests such as sounds, scene changes, purchases and dialogue ([gameplay](gameplay.md)).
5. **Frame.** `core/graphics` turns the world into a render list, and `render`'s `RuntimeCanvas` draws it with
   Compose on every platform.

### One model for hands and agents

Rule blocks, operations and component properties carry catalog metadata: name, help, parameters, limits and
examples. That metadata generates the builder's forms and the agent's JSON-Schema tools, so a new capability
arrives in both at once ([ADR-0009](adr/0009-agentic-parity.md)). `OperationParityTest` applies every catalog
operation both ways and compares the results. AI changes are staged against a workspace revision, checked in the
real engine, applied as one undo step and can be reverted ([AI Studio](ai-studio.md)).

### Players and releases

- **`player/playerKit`.** `PlaySession` and `GamePlayer` run every game, in the builder's Play and in exports, so a
  released game behaves as it did while being made.
- **Web.** `player/webPlayer` is the WebAssembly player that loads `game.spawnkit.json` beside its page. The
  Release Manager saves it with the game as a ZIP, and the Arcade serves it ([release](release.md)).
- **Android.** The release workspace builds a standalone player app from one game
  ([tools/android-release](../tools/android-release/README.md)).
- **Server.** The Ktor server hosts the Arcade, email accounts, project sync and the hosted AI proxy with spending
  limits ([hosting](arcade-hosting.md)).

### Build

The Kotlin Toolchain is the primary build ([ADR-0008](adr/0008-kotlin-toolchain.md),
[Toolchain guide](kotlin-toolchain.md)). Gradle remains the required CI check until K4 retires it
(#61). Commands are in the [README](../README.md#run-from-a-checkout) and [AGENTS.md](../AGENTS.md#commands).

### Rules that keep it together

- The simulation is deterministic: fixed ticks, a small set of math operations and a seeded random number generator.
  Golden state hashes recorded on the JVM must match on every target (for example `InputTest`).
- `core/*` use explicit API mode with warnings as errors, and every public declaration has KDoc.
- Builder screens use `StudioTheme` and the `dev.spawnkit.app.ui` controls; `ThemeGuardTest` checks it.
- Shipped dependencies are Apache-2.0 or MIT only ([third-party notices](THIRD_PARTY.md)).

## Accepted target and documentation checkpoint

On 2026-11-20 the owner confirmed a SpawnKit-owned general-purpose engine, guided visual creation for people
without programming knowledge, optional AI and milestone-based delivery without contest-driven constraints.
The [new design](design/2026-11-20-general-purpose-engine.md), [revised sequence](plans/2026-11-20-engine-foundation-revision.md)
and [ADR-0006](adr/0006-general-purpose-engine-and-editor.md) record the accepted requirements. The R1a code below
implements an initial headless boundary; the full engine/editor is unfinished. R1 still selects focused dependencies using evidence.

The diagram/layers below describe the retained platformer baseline. Its mandatory player, closed component set,
fixed gameplay systems and document compiler are not the target general engine contract. See the revision's audit
and migration gates for what is retained, extracted or replaced. Unfinished player shells are preserved at `b2bf830`
on `feat/6-player-shells`; they remain separate from this implementation branch.

## First general runtime increment (R1a)

`core/runtime` now supplies provisional, headless world/component registration and lifecycle APIs, with a stable
phased system schedule and deferred structural edits. It has no dependency on the document model or platformer
engine. A separately compiled `samples/runtimeProbe` registers custom state and runs it through the public API.
The legacy compiler, physics, renderer and golden remain unchanged. See [runtime foundation](runtime-foundation.md)
for execution/failure contracts and an example that does not load JSON or require a player.

The [R1b checkpoint increment](runtime-checkpoints.md) adds explicit component/private-system capture, fresh-world
restore with entity-reference remapping and canonical replay fingerprints. Missing state contracts fail rather
than being silently omitted. Snapshots are runtime-scoped and in-memory; native hooks remain trusted.

The [R1c storage decision](runtime-storage.md) keeps a SpawnKit-owned store, replacing per-component hash maps
with sparse-set columns behind the unchanged `World` API. Fleks was rejected at screening for missing published
JS/iOS artifacts. A golden recorded on the original store, plus cross-target benchmarks, document equivalence and
measured results.

The [R1d program executor](runtime-programs.md) adds `core/program`: typed portable programs (functions, state,
lists, loops, queries, typed host calls, events, waits, effects) checked with source diagnostics and run by a
resumable bytecode VM. Execution is bounded by deterministic limits, each segment is atomic, and suspended waits
are checkpointed. QuickJS, Chasm and Luak failed required-target screening.

The [R2a descriptors](runtime-descriptors.md) add typed authoring metadata for components: value kinds,
constraints, defaults, help and visibility. They also add a runtime catalog, a headless generic inspector model and
validated, undo-ready edits, proven with a separately compiled extension component.
The [R2b increment](runtime-hierarchy.md) adds an ordered scene hierarchy, typed per-world resources and a
deterministic `SeededRandom`. All three are checkpointed, and existing hashes are unchanged.
In R2c, programs can bind component descriptors directly, so rule writes obey the same constraints as inspector
edits.
[R2d input](runtime-input.md) adds registered actions and axes, host-submitted per-tick input frames, edges, and
checkpointed, replayable input.

## General presentation, builder and persistence (C1–C5)

`core/graphics` provides general transforms, shapes, sprites, text, cameras and render lists. `render/RuntimeCanvas`
draws those lists in the builder and generic players. `core/gameplay` installs tag/number/contact/input facilities
and the standard rule blocks; it compiles friendly blocks to the same portable handlers used by advanced tools.

`core/editing` owns immutable project/scene/object/component/rule data, typed operations and undo/redo. `app/shared`
supplies the compact and expanded Compose builder: viewport, hierarchy, generated inspector, Rules panel and isolated
Play. C1–C4 are merged; [builder](builder.md), [editing](editing.md) and [gameplay](gameplay.md) document the slice.

C5 adds a separately versioned [project-file codec and recovery journal](project-persistence.md) in `core/editing`.
Platform adapters in `app/shared` supply local storage and Android/desktop file pickers. The builder decodes before
replacing a workspace, preserves missing-capability data, blocks unsupported execution, and autosaves authoring state.
World handles, platform permission handles and play state are not stored in portable project files.

C7a adds the [operation and rule block catalogs](operation-catalog.md) required by
[ADR-0009](adr/0009-agentic-parity.md). Parameter metadata in `core/editing` generates builder controls and
JSON-Schema agent tools. `core/gameplay` contributes rule operations and depends on `core/editing`, as an extension
that adds editor capabilities would. A Compose parity test checks every entry by hand and by agent tool.

C21 adds [movement, physics and views](gameplay.md#movement-physics-and-views-c21). The fixed-tick schedule runs rules
and steady movement, then Controls and Mover, collision physics, camera follow and animation. Play-state fields
live on checkpointed components. The camera's projection and parallax affect draw lists and screen-to-world
conversion. Physics and rule positions stay in the same 2D world coordinates in every view.

C7b adds the [AI Studio core](ai-studio.md) in `ai`. Agents propose `StagedChanges` against the workspace revision
through the derived catalog tools. They inspect, check and trace rules in the real engine. The creator accepts a
proposal as one undoable step or rejects it. Koog 1.3.0 provides live models; labelled replays need no keys.

C7c adds the assistant UI in `app/shared` (`AssistantState`, `AssistantPanel`): compact and expanded layouts, Ask AI,
a labelled keyless scripted demo (`DemoModel`), and keys in a platform `SecretStore` (Android Keystore, Windows DPAPI,
macOS keychain, Linux Secret Service). Publishing to the Arcade asks for confirmation.

C14a adds [kept numbers, randomness, income and spawning](gameplay.md#game-wide-values-randomness-economy-and-spawning-c14a).
`StandardEngine.playProject` leaves authored templates out of play. After each tick, `handleRequests` instantiates
copies through `core/editing` with their hierarchy, authored identity and independent programs. The shared player
also carries kept numbers by tag between fresh scene worlds; its memory belongs to one play session. These are open
component properties and catalog blocks, so existing project files require no schema migration. Physics and camera
follow remain C14b.

This is still a subset of R4–R5. Per-resource storage, dependency locks, broader extension proof, complete language
authoring and the novice usability studies remain acceptance gates in the revised plan.

## Build system and release pipeline (Kotlin Toolchain)

[ADR-0008](adr/0008-kotlin-toolchain.md) makes the Kotlin Toolchain SpawnKit's primary build system.

- `project.yaml` lists the modules. Each module's `module.yaml` declares its product (`kmp/lib`, `android/app`,
  `jvm/app`, `wasm-js/app`) and applies templates from `toolchain/`.
- Local plugins in `plugins/` generate the embedded templates, run ktlint and package the universal Wasm player.
- Sources use the Toolchain layout, which Gradle also reads while the two builds coexist.
- Gradle remains the required CI check, plus numbered exceptions, until the K2 gate. See
  [Kotlin Toolchain](kotlin-toolchain.md) for verified evidence per target.

The Android and desktop Release Manager and the Ktor Arcade share the prebuilt Wasm player. The builder checks
components, settings and authored rules before exporting or uploading. The Arcade repeats those checks and assigns
each accepted package its own immutable play URL. See the [release flow and service limits](release.md).
K5–K6 cover compiled releases on remote workers. See the
[Release Manager build architecture](design/2026-11-20-release-manager-kotlin-toolchain.md).

## Big picture

```
                 ┌──────────────────────── Game Document (GameProject JSON) ─────────────────────────┐
                 │  scenes · tile layers · entities/components · variables · rules · characters     │
                 └───────────────▲───────────────────────────────▲─────────────────────▲────────────┘
                                 │ typed commands                │ typed commands      │ load
             ┌───────────────────┴──────┐         ┌──────────────┴─────────┐   ┌───────┴─────────┐
             │ Creator app (Compose MP) │         │ AI Studio (Koog agents)│   │ Player / Arcade │
             │ editor · preview · undo  │◀─diff──▶│ spec → commands →      │   │ Android · iOS · │
             └────────────┬─────────────┘         │ validate → repair      │   │ desktop · web   │
                          │ compile               └──────────┬─────────────┘   └───────┬─────────┘
                          ▼                                  │ headless                │ compile
                 ┌────────────────────────────────────────────▼───────────────────────▼──────────┐
                 │ core/engine: WorldCompiler → RuntimeWorld → fixed 60 Hz deterministic step    │
                 │ core/validation: reachability, playtest bot, economy check (same engine)      │
                 └───────────────────────────────────────────────────────────────────────────────┘
```

## Layers

1. **Document** (`core/model`): immutable, serializable authoring data. Stable string IDs; `schemaVersion` with
   `JsonElement` migrations. Nothing in the document is executable code.
2. **Runtime** (`core/engine`): `WorldCompiler.compile(project, scene)` resolves IDs to array indices and merges prefab
   components into a mutable `RuntimeWorld`. `GameSession.step(InputFrame)` advances one
   1/60 s tick and returns `GameEvent`s. Rendering never mutates simulation state.
3. **Presentation** (`render`): `GameView` drives `FixedStepClock` from `withFrameNanos`, collects keyboard, mouse
   and touch input, and paints the world with Compose `Canvas` inside a letterboxed virtual viewport.
   Previous entity positions and interpolation live in the renderer; rendering never changes simulation state.
   The camera follows the interpolated player position, clamps to scene bounds and centers smaller scenes.
   Arrow keys/A/D move, Space/W/Up jump, S/Down and E/Enter map to down/action; Android and iOS show hold buttons
   by default. Internal focus changes, host window focus loss, and lifecycle pause/stop/destroy clear held input.
   The lifecycle path is necessary on Wasm, where Compose's window-focus value is constant. Pausing resets the
   clock and input; session replacement starts fresh.
   The HUD follows `GameSettings.hud` order and uses the bundled Apache-2.0 font Chewy, including on Wasm.
4. **Shells**: `player/*` (exported games) and `app/*` (creator) are thin platform entry points over shared UI.
5. **Services** (`server`): publish and serve game bundles; validate them with `core/validation` before accepting.

## Determinism

The simulation uses only IEEE-754 operations that give identical results on every Kotlin target. A golden test runs
a scripted input sequence through a template level and compares `RuntimeWorld.stateHash()` with a constant on JVM,
JS, Wasm, mingwX64, linuxX64 and the iOS simulator. See [ADR-0004](adr/0004-determinism.md).

## Status

| Area | State |
|---|---|
| Build, CI, conventions | done (M0); Kotlin Toolchain dual build K1 (all modules but benchmarks; Gradle still required in CI) |
| Document model, platformer engine, determinism clock and golden test | merged (M1, PRs #14–#17) |
| Renderer: viewport, camera, keyboard/touch, interpolation, HUD | merged [PR #18](https://github.com/aioanei/spawnkit/pull/18); browser smoke and visual evidence retained |
| Exported-game shells | unfinished checkpoint `b2bf830`, preserved for R6 adaptation |
| General runtime world/component/scheduler | R1a–R1c evidence: lifecycle, checkpoints/replay, selected sparse-set store; separate public-API consumer |
| Portable program executor | R1d proof slice in `core/program`; checkpointed waits, atomic segments, cross-target golden |
| Capability descriptors and inspector | R2a in `core/runtime`; generated Compose controls in the Android/desktop builder |
| Responsive builder and visual rules | C1–C4 merged: general presentation, typed operations, phone/desktop editor and executable blocks |
| Project files and recovery | C5: versioned workspace codec, atomic journal, Android/desktop pickers and explicit recovery |
| Engine/editor/programming/extension foundation | broader R1 comparisons and R2–R9 work remain unfinished |
| Guided creation, accessibility and novice-usability release gate | builder slice exists; complete novice study and remaining accessibility gates are not claimed |
| Browser deployment, editor, validation, AI Studio, publishing | preserved roadmap, revised R0–R9 dependency order |
| Agentic parity: every manual capability (rules first) operable by prompt | accepted requirement ([ADR-0009](adr/0009-agentic-parity.md)); planned with C7/R7, not implemented |

The targeted [renderer browser smoke check](../tools/render-smoke/README.md) runs an isolated headless Chrome
against the real Wasm preview. It checks keyboard/coin/jump behavior, actual tab focus loss, simultaneous touch
points and cancellation. Captures and the last verified report are in [media](media/README.md).
