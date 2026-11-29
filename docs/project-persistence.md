# Project files and recovery — C5

[Issue #56](https://github.com/aioanei/spawnkit/issues/56) delivers the persistence slice of R5. The workspace and
runtime remain executable APIs independent of storage. `core/editing` owns the project-file boundary; the legacy
platformer codec in `core/model` remains a separate format.

## In the builder

Open **Project** in the toolbar on either a phone or desktop:

- **New game…** opens a picker: **Blank**, or one of the preset games (see below).
- **Open project file…** imports a `.spawnkit` file through the system picker.
- **Save** writes to the selected file, or asks for a location the first time.
- **Save a copy…** chooses another location and writes a portable project file.
- **Save to my account** keeps the game in the signed-in SpawnKit account (C11c): a new game the first time, then a
  new version of the same one. If another device saved that game since, nothing is overwritten: this device's version
  is kept as a separate game, which the builder saves to from then on, and it says so. A game kept in the account
  counts as saved when New or Open asks about unsaved changes.
- **Open from my account…** lists the account's games with when they were saved (UTC) and their version, with
  **Open** and **Delete** (asked first). Opening asks about unsaved changes, like Open project file. Deleting removes
  only the account's copy. Signed out, both entries open the account screen.
- **Rename game…** changes the game name as one undoable editor operation.

On narrow phones, **☰** opens Project and **⋯** opens the selected object's Duplicate/Delete actions. Both controls
have accessible descriptions. Some Android document providers append `.json` to `.spawnkit`; either name opens.

### Preset games (C10)

The picker lists Blank and five preset games. Each has a picture of its game scene, a one-line pitch and the rule
blocks it uses ("Uses: Tapped · Every … seconds · …", named as in the rule editor). Phones show one column; wider
screens show two.

| Preset | Game | Uses |
|---|---|---|
| Coin Dash | Move with the arrows and collect every coin; the last coin leads to "You win". | Key held, Touching, Count is |
| Tap Targets | Tap the moving targets before the 20-second timer runs out. | Tapped, Every second, Number is |
| Maze Run | Reach the exit; touching a wall restarts the maze. | Key held, Touching, Go to scene |
| Aura Farmer (C10b) | Tap the Aura Toaster to farm 50 aura in 15 seconds: MAX AURA, or Negative aura. | Tapped, Add to a number, Number is, Every second |
| NPC Dodge (C10b) | Survive 20 seconds while NPCs bounce along lanes and columns, or "You got NPC'd". | Key held, Touching, Number is, Set a number |

- **Ordinary projects.** Each preset is a normal project file in `presets/<id>/project.json` with a title screen. It
  is embedded into the app by `core/presets` (`EmbeddedPresets`, listed by `GamePresets`).
- **Guidance (C10b).** Every title screen has a **How it works** button. It opens a scene that explains, in short
  lines, which object has which rule. The scene ends with one "Try this" change in yellow and a Back button to the
  title. A test checks that every block a picker card lists is really used by that preset.
- **Original characters.** Aura Farmer and NPC Dodge are brain-rot style on purpose: loud colours and meme-style
  text. Their characters are original, with no third-party meme characters, because the contest requires work the
  entrant owns.
- **How they were made.** With the builder's own calls: palette presets, catalog operations, rule operations and
  "Add title screen". The recipes are in `app/shared/test@jvm/.../presets/PresetRecipes.kt`, and a test checks the
  files against them ([presets/README.md](../presets/README.md)).
- **Only today's blocks.** Edge walls and bouncing targets are built from Touching, Move and Set number. Spawning,
  random placement and game-wide numbers need new blocks, so games that depend on them are not presets yet.
- **A copy with no file.** Choosing a preset asks about unsaved changes like New and Open. It then loads a fresh copy
  that opens on its title screen, with a new undo history. Save asks where to keep it, so a file opened earlier is
  never overwritten, and autosave covers it from the start. A preset that cannot be read keeps the current game and
  says so.
- **Outside the editing catalog.** Starting from a preset is a project-file action like New and Open, so it has no
  agent tool and no parity case (ADR-0009). An agent builds the same content through the catalog's operations.
- **Evidence.** [Desktop picker](media/presets-picker-desktop.png). On the Android emulator,
  `tools/android-preset-smoke.py` used real taps: [the picker](media/android-presets-picker.png), then
  [Coin Dash's title screen playing](media/android-presets-title-play.png). Holding the on-screen Right arrow then
  [collected a coin](media/android-presets-coin.png).
- **Evidence for C10b.**
  - [Phone picker with all five presets](media/presets-picker-phone.png).
  - `tools/android-brainrot-smoke.py` used real taps on the emulator. It opened Aura Farmer from New game, then
    [How it works](media/android-aura-how.png) and Back.
  - Twelve taps on the toaster then showed [Aura: 12](media/android-aura-tapped.png).

New and Open ask before replacing unsaved changes. Save and continue, Discard changes, and Cancel are explicit.
Cancelling a picker, opening a bad file, and a failed write keep the current project and its undo history. Opening a
valid file starts a new undo history. Play uses an isolated world and never writes play state into the project.

Changes, including undo/redo, autosave after 500 ms of idle time. Lifecycle stop and disposal also flush the current
workspace. At startup, **Restore draft** resumes local work; **Start new** is explicit. If the newest draft is damaged,
the previous valid draft is offered and the damaged contents are retained separately. Autosave failures say to save a
project file. Abrupt termination inside the debounce interval may lose edits that have not yet flushed.

Android uses the Storage Access Framework; desktop uses a Swing file chooser. Locations and permission handles stay
in the host session, outside project files. Restoring a draft asks for a file location on the next Save. No cloud
account, model key or credentials are involved.

## File format

`ProjectCodec` reads and writes schema version **1**, identified by `format: "spawnkit-project"`. JSON is the initial
storage codec, not the engine contract. A portable file contains the game name and ID counter, scenes/objects in
authoring order, stable IDs and parents, component IDs and authored values, and rule handlers with source labels and
node IDs. Every current handler expression/statement kind is represented.

Whole numbers and decimals have separate tags, preserving signed 64-bit integers and doubles, including negative
zero. Booleans, strings and opaque JSON property data also round-trip. Missing components need not be installed to
save their values. Host function/property/event/effect names remain open strings. Incomplete advanced rules are kept
and checked by Play; the codec does not replace program type checking.

Runtime entity handles cannot be portable literals: saving them fails with a suggestion to use this object, tags or
queries. Entity-valued expressions and typed lists remain supported. Workspace rules are handlers; per-object
function/state authoring remains planned rather than being invented by the format.

Files are limited to 4,194,304 UTF-16 characters and 128 nested JSON containers. Platform readers enforce the character
limit while reading. Object ancestry is bounded to 128 levels before recursive editor presentation. Unsupported
versions, fields, instructions and invalid structures fail before replacing the
editor. Newer data is never silently ignored. Future breaking schema changes require an explicit migration; the
initial version has no predecessor. Legacy `GameProject` files are not silently reinterpreted.

`Editor.saveSnapshot()` keeps the counter above IDs retired by undo. Reopening a snapshot cannot reuse them. Undo
history and transient selection/camera/play state are not part of the portable file.

## Missing capabilities

An opened project keeps unavailable components and unsupported property values. Its preview omits unavailable
components and uses defaults for unsupported values; this projection never changes the project. The inspector names
unavailable components. Play is blocked with an object-specific explanation until the matching capability is installed
or the affected setting is corrected. `Project.capabilityProblems(runtime)` supplies the same check to headless callers.

## Game packages for release (C6)

A game package is what a SpawnKit player runs without the creator app, for web export, the Arcade and the Kotlin
Toolchain release service (issue #64, [Release Manager build architecture](design/2026-11-20-release-manager-kotlin-toolchain.md)).
`GamePackage.of(project, title, startScene)` validates the release fields, and `GamePackageCodec` encodes them:

```json
{"format":"spawnkit-game","packageVersion":1,"runtimeVersion":1,"title":"Coin Run","startScene":"scene-1",
 "requiredComponents":["gameplay:tag","graphics:shape","graphics:transform"],
 "project":{"format":"spawnkit-project","schemaVersion":1, "...": "..."}}
```

- The project is the unchanged project-file document, so decoding reuses all project validation.
- `runtimeVersion` identifies the player compatibility level. The first v1 packages omitted this field and use level 1.
  The player explains when a release requires a different runtime.
- `requiredComponents` is derived from the project. A package whose list disagrees with its contents is reported as
  damaged instead of being trusted.
- Players call `missingComponents(runtime)` before running, and explain which capabilities they lack.
- Foreign files, newer package versions, unknown start scenes, malformed JSON and oversized input fail with
  player-facing messages. Parser details are not shown.
- The Release Manager and Arcade call `releaseProblem(runtime, host)` to validate component settings and compile
  the rules for every scene against the destination player's installed capabilities before publishing.

## Recovery boundary

`DraftStore` supplies atomic per-key storage. `ProjectJournal` uses three keys:

| Key | Contents |
|---|---|
| `draft` | Newest complete project snapshot |
| `previous` | Previous valid draft, written before replacing `draft` |
| `damaged` | Last unreadable draft, archived before replacement |

Encoding finishes before storage changes. A backup failure prevents replacement of the current draft; a failed atomic
replacement retains its old contents. Recovery inspection is read-only. Starting a new/restored session archives
unreadable current data before replacing it.

| Platform | Local recovery | Project files |
|---|---|---|
| Desktop | `~/.spawnkit/recovery/`, synced temporary file and atomic rename | Swing chooser, atomic replacement |
| Android | App-private `files/recovery/`, Android `AtomicFile` | Document picker/provider; an internal draft precedes external writes |
| Browser JS/Wasm | Origin-local `localStorage`, subject to browser quota | File import/export remains planned |
| iOS | App-local preferences adapter | Document picker remains planned; compilation checked in CI |

Desktop filesystems must support atomic rename; failures are reported. Android providers control external writes, so
a failed provider may leave a partial external file; the internal autosave remains available. Local recovery is not
an off-device backup. Quota and storage errors preserve the open workspace. iOS sudden-termination durability has not
been device-validated.

## Evidence

`ProjectPersistenceTest` covers all portable handler node shapes, typed values, missing capabilities, malformed/future
files, runtime-handle rejection, stable IDs after undo/restart, write failure, fallback and damaged-data retention.

`ProjectUiTest` uses actual temporary desktop files and recovery storage. Test pickers choose files deterministically.
Phone and desktop layouts save, reopen and play a score rule; cancellation, bad files, write failures, missing
capabilities, restart recovery, and undo/redo autosaves are exercised. This does not claim automated desktop OS-dialog
interaction.

The Android API 36 emulator ran the native document flow with real `adb` taps: save the tap-built Score + collect
game, start blank, reopen the file and collect to **Score: 1**. Add Circle, wait for autosave, force-stop the process,
relaunch and restore all four authored objects. `tools/android-projects-smoke.py` follows
`tools/android-rules-smoke.py`; its optional `--resume-after-save` resumes the documented saved/blank stage after an
interrupted harness run. UI-tree readiness and visible text take precedence over ambiguous accessibility descriptions.

| Android file picker | Reopened game playing | Recovery after process restart |
|---|---|---|
| ![Picker](media/android-project-picker.png) | ![Score after reopen](media/android-project-reopened-play.png) | ![Recovery](media/android-project-recovery.png) |

[Saved file](media/android-project-saved.png) · [Restored workspace](media/android-project-restored.png) ·
[Desktop menu](media/project-menu-desktop.png) · [360 dp / 130% text](media/project-toolbar-compact.png)

Per-resource directories, assets, dependency locks, legacy import, cloud sync and extension migrations remain in R5.
The full novice usability gate and physical-device checks remain separate acceptance evidence.

### Games kept in the account (C11c)

- `SyncedProjectsTest` 5 (server): a kept game opens as the same document; each save is a revision and an older base
  is refused without overwriting; another account cannot see, open, save or delete it; only real projects are kept
  and the quota holds; deleting a game or the account removes it.
- `AccountClientTest` +1: the builder's client against the real routes, including the conflict with the newer copy.
- `CloudProjectsTest` 6: first save and later versions; a conflict keeps both copies; opening asks about unsaved
  changes; cancelling keeps the game and deleting forgets the copy; signed out nothing is sent; times shown in UTC.
- `SyncUiTest` 4: save to the account and open another game on a phone and a desktop; delete asks first; signed out,
  the menu opens the account screen.
- Android API 36 (2026-11-29), `tools/android-sync-smoke.py` against a local server, with real taps: sign-up, save a
  renamed game twice (versions 1 and 2), start a blank game, open the kept game from the account and find its name
  back. Screenshots: [saved](media/android-sync-saved.png), [Open from my account](media/android-sync-open.png),
  [opened](media/android-sync-opened.png).
