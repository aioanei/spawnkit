# C20 Pixel Kit and C21 Movement, Physics and Views — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or
> superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

## Context

The owner wants new features until the contest deadline (**7 Dec 2026**). Today every preset game is flat coloured
rectangles (`"images":[]` in all eight `presets/*/project.json`), and creators must draw or import every picture
themselves. Physics is side-view only (C14b): no top-down walking, bodies never push each other, and characters
never animate. The owner's decisions (2026-11-30):

- **First, an asset kit:** original **16×16 pixel art** whose pieces drop in **ready to play** (a Hero walks and
  jumps; a Coin adds to Score). Shipped media must be Apache-2.0 or MIT, so all art is drawn for SpawnKit in this
  repository (no CC0 packs).
- **Then, more physics for every view:** top-down walking, top-down depth sorting, isometric 2.5D, side-view
  upgrades (one-way platforms, ladders, wall jumps). Also bodies that collide and push crates, acceleration and
  friction, enemy movement (patrol, chase, flee, wander), and animated characters.

The work ships as **two PRs**, each usable on its own: **C20 Pixel kit** (Tasks 1–6), then **C21 Movement, physics
and views** (Tasks 7–12, which also delivers #92/C18). A top-down showcase game (Task 12) gives C8 its second
"mechanically different game".

**Goal:** Creators build good-looking side-view, top-down and isometric games from ready-to-play pixel-art pieces,
with deterministic movement, collisions and animation, by hand or from the AI chat.

**Architecture:**
- Art is text: each sheet is rows of 16-character strings over one shared palette. A new common-code PNG writer
  turns it into deterministic PNG bytes, which become ordinary `Project.images` entries, reused by SHA-256.
- `Sprite2D` gains sprite-sheet cells, mirroring and tiling, so one image holds a whole walk cycle.
- Kit pieces and the `add_kit_piece` operation live in `core/gameplay`, so the builder's Kit shelf and the agent
  tool use the same typed operation (ADR-0009).
- C21 adds the components `Controls`, `Mover`, `Animate` and `Climbable` and extends `Body` and `Solid`. Its systems
  run in a fixed order around the existing physics system.
- Views are drawing only: parallax depth on transforms, and a camera view mode (flat, depth or isometric) applied in
  `renderList` and `ViewTransform`. Gameplay never changes with the view.

**Tech Stack:** Kotlin Multiplatform (all core targets), Compose Multiplatform builder, `kotlin.test`, the Gradle
coexistence build and the Kotlin Toolchain.

**Issues:** [#120](https://github.com/aioanei/spawnkit/issues/120) (C20), [#121](https://github.com/aioanei/spawnkit/issues/121) (C21).

**Spec:** this plan's Context, plus the owner's answers of 2026-11-30 (pixel art 16×16; all four views; bodies
collide, acceleration and friction, animated characters, enemy movement; ready-to-play pieces). For isometric
drawing: issue #92 (C18). On execution, copy this file to
`docs/plans/2026-11-30-c20-c21-pixel-kit-movement.md` (the repository's plan folder).

**Execution (owner, 2026-11-30):** subagent-driven (superpowers:subagent-driven-development). A fresh implementer
per task, a fresh reviewer gate after each task, and a review of the whole branch before each of the two PRs.

## Global Constraints

- **Deterministic simulation (ADR-0004).** Doubles use only `+ - * /`, `sqrt`, `floor`, `abs`, `min`, `max` and
  comparisons. No `pow`, trigonometry or `exp`. Randomness comes only from the world's `gameplay:random`. 60 ticks
  per second.
- **Media.** Shipped media is Apache-2.0 or MIT: all kit art is original to SpawnKit (Apache-2.0) and gets a row in
  `docs/THIRD_PARTY.md`.
- **Pixel scale.** 16 px = 1 world unit. Sprites from the kit are always `pixelated`. The palette char `.` is
  transparent.
- **Old saves stay identical.** Every new component field is written by its codec only when it differs from its
  default, as `SpriteCodec` does for `pixelated`. Saved games, presets and state hashes from before stay
  byte-identical.
- **`core/*` rules.** `explicitApi()`, `allWarningsAsErrors`, and KDoc on every public declaration.
- **Parity.** Every new operation, component property or block has catalog metadata and an `OperationParityTest`
  case (ADR-0009). Builder screens are tested on a phone (412×915) and a desktop (1440×900).
- **Builder styling.** The Kit shelf uses existing builder controls and styling. The visual redesign (C19, #98,
  #113) is the owner's.
- **Fixed names.** Existing `DefaultPresets` names stay unchanged (`PresetRecipes` looks them up by name).
- **Gates before each PR.** `./gradlew spotlessApply`; then, separately,
  `./gradlew spotlessCheck allJvmAndWebTests` and `./gradlew localNativeTests`; then `./kotlin.bat check ktlint`
  and `./kotlin.bat test -p jvm -p android -p mingwX64`. Never run `-p wasmJs` locally.
- **Compose play tests.** Set `mainClock.autoAdvance = false` and advance with `advanceTimeBy`. `waitForIdle()`
  after Play hangs. On phones, call `showPalette()` before `add:*` taps.
- **Branches.** Branch from the current `chore/apache-mit-only` (stacked, like the recent checkpoints):
  `feat/120-pixel-kit`, then `feat/121-movement-views` on top. The owner merges.

## Review Focus

1. **Placing a piece whose picture is already in the game** must reuse that image. Today `AddImage` refuses a
   duplicate hash ("already in the game as …"), so a second Coin would fail. Test:
   `PixelKitTest.placingASecondCoinReusesItsImage` (Task 4).
2. **Saved games and presets from before C20** must load and hash exactly as before, with sprites, transforms,
   cameras, bodies and solids unchanged. Tests: `SpriteSheetTest.aSpriteWithoutSheetFieldsCapturesAsBefore`
   (Task 2), `PhysicsUpgradesTest.oldBodiesAndSolidsCaptureAsBefore` (Task 8),
   `ViewsTest.oldTransformsAndCamerasCaptureAsBefore` (Task 11), and the unchanged `PresetRecipesTest`.
3. **One undo removes a whole piece:** its images, object, extra Score label, camera and rules. Test:
   `PixelKitTest.oneUndoRemovesEverythingAPiecePlaced` (Task 4).
4. **A frame or row outside the sheet,** for example a rule setting `sprite_frame` to 99, wraps around instead of
   crashing or drawing garbage. Test: `SpriteSheetTest.framesAndRowsOutsideTheSheetWrap` (Task 2).
5. **A top-down body (gravity 0) pushed out of a wall** never reports On the ground, so Jump rules never fire in
   top-down games. Test: `PhysicsUpgradesTest.aTopDownBodyPushedOutOfAWallIsNotOnTheGround` (Task 8).

## Schedule and cut line

| Day | Tasks |
|---|---|
| Mon 30 Nov – Tue 1 Dec | 1–3 |
| Wed 2 Dec | 4–6 → **PR C20** |
| Thu 3 Dec | 7–8 |
| Fri 4 Dec | 9–10 |
| Sat 5 Dec | 11 |
| Sun 6 Dec | 12 → **PR C21** |
| Mon 7 Dec | Buffer for C8 (the submission) |

If behind, drop in this order:
1. Task 11b (isometric);
2. Task 7's wall jump and ladders;
3. the second-priority art in Task 3.

---

## Part 1 — C20 Pixel kit

### Task 1: PNG writer for common code

**Files:**
- Create: `core/editing/src/dev/spawnkit/editing/PixelPng.kt`
- Test: `core/editing/test/dev/spawnkit/editing/PixelPngTest.kt`, and
  `core/editing/test@jvm/dev/spawnkit/editing/PixelPngDecodeTest.kt` (uses `javax.imageio`, a platform API under
  test)

**Interfaces:**
- Produces: `public object PixelPng { public fun encode(width: Int, height: Int, argb: IntArray): ByteArray }`.
  The output is deterministic, so equal pixels give equal bytes and an equal SHA-256.

- [x] **Step 0:** Copy this plan to `docs/plans/2026-11-30-c20-c21-pixel-kit-movement.md`. Open two issues:
  "feat(gameplay): Pixel kit (C20)" and "feat(gameplay): movement, physics and views (C21)", the second linking
  #92. Create the branch `feat/120-pixel-kit`.
- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun encodesAPngThatProjectImagesAccepts() {
    val png = PixelPng.encode(3, 2, IntArray(6) { if (it % 2 == 0) 0xFFD63C3C.toInt() else 0 })
    val info = ProjectImages.check(png)
    assertEquals(3, info.width); assertEquals(2, info.height)
}
@Test fun samePixelsGiveTheSameBytes() =
    assertContentEquals(PixelPng.encode(2, 2, IntArray(4) { -1 }), PixelPng.encode(2, 2, IntArray(4) { -1 }))
@Test fun crc32MatchesTheStandardCheckValue() =
    assertEquals(0xCBF43926L, PixelPng.crc32("123456789".encodeToByteArray()))   // internal
@Test fun rejectsAWrongPixelCount() { assertFailsWith<IllegalArgumentException> { PixelPng.encode(2, 2, IntArray(3)) } }
// test@jvm
@Test fun decodesBackToTheSamePixels()  // ImageIO.read(...).getRGB(x, y) == argb[i] for an image with
                                        // transparent, opaque and half-transparent pixels, ≤256 and >256 colours
```

- [ ] **Step 2:** Run `./gradlew :core:editing:jvmTest --tests "dev.spawnkit.editing.PixelPng*"`. Expected: FAIL
  (unresolved `PixelPng`).
- [ ] **Step 3: Implement `PixelPng.encode`.** Use colour type 3 (indexed, 8-bit, `PLTE` plus `tRNS`) when there
  are at most 256 distinct colours, otherwise colour type 6 (RGBA 8-bit). Use filter 0 on every row. Write zlib
  with stored (uncompressed) deflate blocks of at most 65,535 bytes, Adler-32 and a table CRC-32. Keep
  `internal fun crc32(bytes: ByteArray): Long`. Chunks: `IHDR`, `PLTE`/`tRNS` (indexed only), `IDAT`, `IEND`.
  These survive `ProjectImages.stripMetadata`.
- [ ] **Step 4:** Run the same command. Expected: PASS (5 tests).
- [ ] **Step 5:** Commit `feat(editing): deterministic PNG writer for generated pixel art (C20)`.

### Task 2: Sprite sheets, mirroring and tiles

**Files:**
- Modify: `core/graphics/src/dev/spawnkit/graphics/Graphics2D.kt` (`Sprite2D`, `spriteDescriptor`, `SpriteCodec`)
- Modify: `core/graphics/src/dev/spawnkit/graphics/RenderList.kt` (`DrawItem.Sprite`, `renderList`)
- Modify: `render/src/dev/spawnkit/render/RuntimeCanvas.kt` (`drawSprite`)
- Test: `core/graphics/test/dev/spawnkit/graphics/SpriteSheetTest.kt` and
  `render/test@jvm/dev/spawnkit/render/RuntimeCanvasRenderTest.kt` (add cases)

**Interfaces:**
- Produces: these `Sprite2D` fields, which rules read and write as `sprite_<id>`:

  | Field | Default | Kind and visibility | Name and help |
  |---|---|---|---|
  | `columns: Long` | 1 | 1..64, Advanced | "Columns", the sheet's cells across |
  | `rows: Long` | 1 | 1..64, Advanced | "Rows" |
  | `frame: Long` | 0 | 0..1000, Basic | "Frame", the column shown |
  | `row: Long` | 0 | 0..1000, Basic | "Row", the row shown |
  | `flipX: Boolean` | false | Basic | "Mirror", faces the other way |
  | `repeat: Boolean` | false | Basic | "Repeat as tiles", draws the cell at its pixel size (16 px = 1 world unit) to fill the size |

- Produces: `DrawItem.Sprite` gains the same six fields, defaulted, with `frame` and `row` already wrapped
  (`frame % columns`, `row % rows`).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun aSpriteWithoutSheetFieldsCapturesAsBefore()  // capture(Sprite2D(asset="img-1", 1.0, 1.0)) has exactly the
                                                       // pre-C20 field set; restore(capture(s)) == s
@Test fun sheetFieldsRoundTripThroughTheCodec()        // columns=4, rows=4, frame=2, row=1, flipX, repeat survive
@Test fun framesAndRowsOutsideTheSheetWrap()           // columns=4, frame=9 → DrawItem.Sprite.frame == 1;
                                                       // rows=4, row=6 → 2
@Test fun rulesCanSetTheFrame()                        // a rule "Every moment: sprite_frame = 3" leaves frame 3
// RuntimeCanvasRenderTest additions (2-cell sheet: left cell red, right cell blue):
@Test fun drawsOnlyTheChosenCell()      // frame=1 → sampled centre pixel is blue
@Test fun mirroringFlipsTheCell()       // a cell red-left/blue-right drawn with flipX → left half blue
@Test fun repeatTilesOncePerUnit()      // 3×1 sprite, repeat → three identical cells, no stretching
```

- [ ] **Step 2:** Run `./gradlew :core:graphics:jvmTest --tests "*SpriteSheetTest" :render:jvmTest --tests "*RuntimeCanvasRenderTest"`.
  Expected: FAIL.
- [ ] **Step 3:** Add the fields, descriptor properties and codec entries (written only when non-default). Carry them
  into `DrawItem.Sprite`.
- [ ] **Step 4: Update `drawSprite`.**
  - Source rectangle: the cell `(frame·w/columns, row·h/rows, w/columns, h/rows)`.
  - Mirroring: mirror the destination around the box centre when `flipX`.
  - Tiling: when `repeat`, draw one cell at its pixel size ÷ 16 world units across the box, clipping the last partial cell's source
    rectangle.
  - Keep `FilterQuality.None` for pixelated sprites, and keep the missing-image placeholder.
- [ ] **Step 5:** Run Step 2's command. Expected: PASS. Then run `./gradlew :app:shared:jvmTest --tests "*OperationParityTest"`.
  It fails until parity cases for the six new sprite properties are added next to `choosingASpritesImage…`. Add
  them, then rerun: PASS.
- [ ] **Step 6:** Commit `feat(graphics): sprite sheets, mirroring and tiling (C20)`.

### Task 3: Pixel sheets and the art

**Files:**
- Create: `core/gameplay/src/dev/spawnkit/gameplay/kit/PixelSheet.kt` (`PixelSheet`, `KitPalette`, `SheetRows`)
- Create the art, one file per group: `KitCharacters.kt`, `KitItems.kt`, `KitTiles.kt`, `KitNature.kt`, and
  `KitArt.kt` (the list), all in `core/gameplay/src/dev/spawnkit/gameplay/kit/`
- Test: `core/gameplay/test/dev/spawnkit/gameplay/kit/PixelSheetTest.kt`, and
  `core/gameplay/test@jvm/dev/spawnkit/gameplay/kit/KitContactSheetTest.kt` (writes the review image)

**Interfaces:**
- Produces:

```kotlin
public class PixelSheet(
    public val id: String, public val name: String,
    public val cellWidth: Int, public val cellHeight: Int, public val columns: Int,
    public val palette: Map<Char, Long>,          // ARGB; '.' is always transparent
    public val cells: List<List<String>>,          // row-major; each cell is cellHeight strings of cellWidth chars
) {
    public val rows: Int
    public fun pixels(): IntArray                   // (columns·cellWidth) × (rows·cellHeight), ARGB
    public fun png(): ByteArray                     // PixelPng.encode, computed once
    public fun recolored(id: String, name: String, swap: Map<Char, Long>): PixelSheet
}
public object KitPalette { public val colors: Map<Char, Long> }   // the shared 16 colours below
public object SheetRows {                                         // row conventions Animate relies on (Task 10)
    public const val SIDE_IDLE: Int = 0; public const val SIDE_WALK: Int = 1
    public const val SIDE_JUMP: Int = 2; public const val SIDE_FALL: Int = 3
    public const val TOP_DOWN: Int = 0; public const val TOP_LEFT: Int = 1
    public const val TOP_RIGHT: Int = 2; public const val TOP_UP: Int = 3
}
public object KitArt { public val all: List<PixelSheet>; public fun sheet(id: String): PixelSheet }
```

**Palette.** "SpawnKit 16" is original to this kit, plus `.` for transparent:

| Char | Colour | Char | Colour | Char | Colour | Char | Colour |
|---|---|---|---|---|---|---|---|
| `k` outline | FF1B1B2F | `w` | FFFFF8E7 | `r` | FFD63C3C | `o` | FFF28C28 |
| `y` | FFFFD447 | `l` | FF9BE15D | `g` | FF3FA34D | `f` | FF22693A |
| `u` | FF2F6FDB | `c` | FF6EC6FF | `m` | FF8B4FC9 | `n` | FF8A5A3B |
| `N` | FF5B3A29 | `e` (skin) | FFF2B48C | `s` | FFA8B3C2 | `S` | FF5F6B7A |

**Art direction.**
- Characters and items have a 1-pixel `k` outline, with light from the top left.
- Silhouettes must read at 48 px per unit.
- Side-view characters face right.
- Top-down sheets use the row order in `SheetRows`; frame 0 is standing.
- Animated cells loop cleanly.

**Sheets.** Cells are 16×16 unless noted. **Bold** sheets come first; the rest follow if the day allows.

| Group | Sheets (columns × rows) |
|---|---|
| Characters | **`hero-side` 4×4** (idle, walk, jump, fall); **`hero-top` 4×4** (down, left, right, up); `villager-top` (a `recolored` `hero-top`); **`slime` 4×1**; `bat` 4×1; `ghost` 4×1 |
| Items | **`coin` 4×1** (spin); **`gem` 4×1**; **`heart` 4×1**; `key` 1×1; `star` 4×1; `chest` 2×1; **`flag` 4×1** |
| Side tiles | **`grass-ground`**; `dirt`; **`brick`**; **`plank`** (16×8); `ladder`; **`spikes`**; **`water` 2×1**; **`crate`**; `cloud` (32×16); **`hills`** (32×16) |
| Top-down and nature | **`grass-floor`**; `path`; `stone-floor`; **`wall`**; **`tree`** (16×32); `rock`; `bush`; `flowers` 2×1; `fence`; `house` (32×32); `stars` |

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun everySheetIsWellFormed()          // for each KitArt.all: every cell has cellHeight lines of cellWidth chars,
                                            // cells.size == columns * rows, every char is in the palette or '.'
@Test fun sheetIdsAreUnique()
@Test fun everySheetIsAValidSmallPng()      // ProjectImages.check(sheet.png()) succeeds; each ≤ 8 KB; all together ≤ 160 KB
@Test fun characterSheetsFollowTheRowConventions()  // hero-side, hero-top and villager-top have 4 rows
@Test fun recoloringChangesOnlyTheSwappedColours()
@Test fun animatedCellsDiffer()             // in coin, slime and the walk rows, no two consecutive frames are identical
// test@jvm: KitContactSheetTest writes build/kit/contact-sheet.png (every sheet, 4× scale, labelled grid order)
```

- [ ] **Step 2:** Run `./gradlew :core:gameplay:jvmTest --tests "dev.spawnkit.gameplay.kit.*"`. Expected: FAIL.
- [ ] **Step 3:** Implement `PixelSheet`, `KitPalette`, `SheetRows` and `KitArt`. Draw the bold sheets.
- [ ] **Step 4:** Run the command. Expected: PASS. Open `core/gameplay/build/kit/contact-sheet.png` and check every
  sheet by eye: outlines, readable at 3×, clean loops. Redraw any that fail.
- [ ] **Step 5:** Draw the remaining sheets. Rerun: PASS. Copy the contact sheet to `docs/media/kit-contact-sheet.png`.
- [ ] **Step 6:** Commit `feat(gameplay): SpawnKit pixel art sheets (C20)`.

### Task 4: Kit pieces and the `add_kit_piece` operation

**Files:**
- Create: `core/gameplay/src/dev/spawnkit/gameplay/kit/PixelKit.kt` (pieces, placement, catalog)
- Modify: `core/gameplay/src/dev/spawnkit/gameplay/StandardEngine.kt:77` to add `+ PixelKit.catalog` to `operations`
- Test: `core/gameplay/test/dev/spawnkit/gameplay/kit/PixelKitTest.kt`; a parity case in
  `app/shared/test@jvm/dev/spawnkit/app/OperationParityTest.kt`

**Interfaces:**
- Consumes: `KitArt.sheet(id)`, `PixelSheet.png()`, `ProjectImages.encode`, `RuleBlocks.compile`, and
  `EditOperation.AddImage`/`AddObject(sceneId, name, parent, components)`/`SetRules`/`Batch`.
- Produces:

```kotlin
public enum class KitCategory { Characters, Enemies, Items, Tiles, Nature, Backgrounds }
public enum class KitView { Side, TopDown, Any }
public class KitPiece(public val id: String, public val name: String, public val help: String,
    public val category: KitCategory, public val view: KitView,
    public val sheet: PixelSheet)   // its picture and thumbnail; sky shows hills, night shows stars
public object PixelKit {
    public val pieces: List<KitPiece>
    public fun piece(id: String): KitPiece?
    /** One Batch labelled "Add <name>"; throws IllegalArgumentException with a plain message. */
    public fun place(project: Project, sceneId: String, pieceId: String, x: Double, y: Double): EditOperation
    public val catalog: OperationCatalog   // "add_kit_piece": scene, piece (ValueKind.Choice of piece ids/names), x, y
}
```

**Placement rules.**
- **Images.** Reuse an image whose `hash` equals the sheet PNG's SHA-256 (`ProjectImages`' digest). Otherwise add
  it with `AddImage(name = sheet.name, provenance = "SpawnKit pixel kit")`.
- **IDs.** Predict new IDs from `project.nextId` exactly as `EditorState.importImage` does (`img-$next`, then
  `obj-${next+1}`, …).
- **Sprites.** The sprite gets the sheet's `columns`/`rows` and is pixelated; tiles also get `repeat`.
- **HUD labels.** A piece that adds to a number makes that number's label when no object in the scene has its tag:
  - Score (tag `score`, text `"Score: 0"`, `gameplay:number`), Lives or Keys.
  - The label is added as a child of the first camera at local (−3.0, −4.0) when the scene has a camera, otherwise
    at world (−3.0, −4.0).
- **Camera.** Hero pieces add a camera at the hero's position with `gameplay:follow` when the scene has none:
  across only for side view, both directions for top-down.

**Pieces (C20 behaviour; Task 10 upgrades the ones marked †).**

| ID | View | Size (units) | Comes with |
|---|---|---|---|
| `hero-side`† | Side | 1×1 | tag `player`; Body; hold Left/Right → Move 5; press Jump → Jump 15; camera |
| `hero-top`† | TopDown | 1×1 | tag `player`; Body with gravity 0; hold each arrow → Move 4 that way; camera |
| `villager`† | TopDown | 1×1 | tag `npc`, Solid |
| `slime`†, `bat`†, `ghost`† | Any / Any / TopDown | 1×1 | tag `enemy`; Touching `player` → Go to scene (this scene) |
| `coin`, `gem`, `star` | Any | 0.6 / 0.7 / 0.8 | tag of its own; Touching `player` → change Score by 1 / 5 / 10, show `Score: `, Remove this |
| `heart`, `key` | Any | 0.7 | the same pattern with Lives / Keys (+1) |
| `flag` | Any | 1×1 | Touching `player` → Go to the next scene (the Button piece's `nextScene` logic; no rule with one scene) |
| `chest` | Any | 1×1 | Solid |
| `crate`† | Any | 1×1 | Solid |
| `grass-ground`, `dirt`, `brick` | Side / Side / Any | 6×1 / 1×1 / 1×1 | Solid, repeat |
| `plank`† | Side | 3×0.5 | Solid, repeat |
| `ladder`† | Side | 1×3 | repeat, layer −5 |
| `spikes` | Side | 1×1 | tag `hazard`, repeat; Touching `player` → Go to scene (this scene) |
| `water` | Side | 4×1 | repeat; Touching `player` → this scene |
| `pond` (sheet `water`) | TopDown | 3×3 | Solid, repeat |
| `grass-floor`, `stone-floor`, `path` | TopDown | 10×10 / 6×6 / 1×4 | repeat, layer −10 (`path` −9) |
| `wall`, `fence`, `rock`, `tree`, `house` | TopDown / TopDown / Any / TopDown / TopDown | 1×1, 1×1, 1×1, 1×2, 2×2 | Solid (`wall`, `fence` repeat) |
| `bush`, `flowers` | Any / TopDown | 1×1 | decoration (`flowers` layer −8) |
| `cloud` | Side | 2×1 | layer −50 |
| `sky` | Side | 40×24 | a sky shape (`c`, layer −100) with a `hills` child (repeat 40×2 at the bottom, layer −90) |
| `night` | Any | 40×24 | a dark shape (`k`) with a `stars` child (repeat, layer −90) |

- [ ] **Step 1: Write the failing tests** (use `Editor`, `StandardEngine` and `buildSceneWorld`, as `PhysicsTest`
  does)

```kotlin
@Test fun everyPieceApplies()                       // each piece placed into a blank scene → OperationResult.Applied
@Test fun placingASecondCoinReusesItsImage()        // two coins → project.images.size == 1
@Test fun aCoinInAnEmptySceneBringsAScoreLabel()    // one object tagged score; a second coin adds none
@Test fun theScoreLabelGoesInsideTheCamera()        // after hero-side, a coin's Score label's parent is the camera
@Test fun oneUndoRemovesEverythingAPiecePlaced()    // undo → project equals the one before (images, objects, rules)
@Test fun theSideHeroLandsWalksAndJumps()           // hero-side over grass-ground: lands, holding right moves +x,
                                                    // Jump rises
@Test fun theTopDownHeroWalksFourWaysAndStopsAtWalls()  // hero-top, wall at x+2: holding right stops at the wall
@Test fun collectingACoinAddsToScore()              // the hero walks into a coin → Score number 1, label "Score: 1",
                                                    // coin gone
@Test fun spikesRestartTheScene()                   // touching spikes → handleRequests returns this scene
@Test fun unknownPieceIsRefusedPlainly()            // place(..., "dragon", ...) → IllegalArgumentException mentioning
                                                    // the piece
```

- [ ] **Step 2:** Run `./gradlew :core:gameplay:jvmTest --tests "dev.spawnkit.gameplay.kit.PixelKitTest"`.
  Expected: FAIL.
- [ ] **Step 3:** Implement `PixelKit`, the piece table above, and the `add_kit_piece` spec (category "Objects", the
  examples "Add a coin at 2, 0" and "Add the side-view hero"). Wire the catalog into `StandardEngine.operations`.
- [ ] **Step 4:** Run the command. Expected: PASS (10 tests).
- [ ] **Step 5:** Add the parity case: `add_kit_piece` by hand (`EditorState.applyCatalog`) and by agent tool gives
  equal projects. Run `./gradlew :app:shared:jvmTest --tests "*OperationParityTest"`. Expected: PASS (the
  "Every catalog operation needs a parity case" check included).
- [ ] **Step 6:** Commit `feat(gameplay): ready-to-play pixel kit pieces and add_kit_piece (C20)`.

### Task 5: The Kit shelf in the Add panel

**Files:**
- Create: `app/shared/src/dev/spawnkit/app/editor/KitShelf.kt`
- Modify: `app/shared/src/dev/spawnkit/app/editor/EditorScreen.kt`, in `Palette(state)` (around line 399): show
  `KitShelf(state)` above the existing pieces
- Modify: `app/shared/src/dev/spawnkit/app/editor/EditorState.kt` to add `fun addKitPiece(pieceId: String)`, which
  applies `add_kit_piece` through `applyCatalog` at the spot existing palette pieces use and selects the new object
- Test: `app/shared/test@jvm/dev/spawnkit/app/KitUiTest.kt`

**Interfaces:**
- Consumes: `PixelKit.pieces`, `KitPiece.sheet.png()`, and the PNG decoding used by
  `player/playerKit/.../ProjectImageCache.kt`.
- Produces these test tags:
  - `kit-view:Side`, `kit-view:TopDown` and `kit-view:All` (the view filter, default All);
  - `kit-cat:<KitCategory>` (the category chips);
  - `kit:<piece id>` (one thumbnail per piece, showing cell (0,0) scaled pixelated, with the piece name).

  The piece's help is its content description.

- [ ] **Step 1: Write the failing UI tests**

```kotlin
@Test fun aPhoneCreatorBuildsALevelFromTheKit() = check(compact = true)
@Test fun aDesktopCreatorBuildsALevelFromTheKit() = check(compact = false)
// check(): showPalette(); tap kit-view:Side, kit-cat:Tiles, kit:grass-ground; kit-cat:Characters, kit:hero-side;
// kit-cat:Items, kit:coin. Assert 3 objects + a camera + a Score label; project.images.size == 3.
// Press Play (autoAdvance=false, advanceTimeBy 1500 ms): the hero rests on the ground (y unchanged over the last 500 ms).
// Screenshot to build/screenshots/kit-<phone|desktop>.png.
@Test fun theViewFilterHidesTopDownPieces()   // kit-view:Side → no node tagged kit:hero-top
```

- [ ] **Step 2:** Run `./gradlew :app:shared:jvmTest --tests "*KitUiTest"`. Expected: FAIL.
- [ ] **Step 3:** Implement `KitShelf`: a filter row, a category row, and a lazy grid with 4 columns on phones and 6
  on desktop. Cache thumbnails per piece ID with `remember`.
- [ ] **Step 4:** Run the command. Expected: PASS. Check both screenshots by eye.
- [ ] **Step 5:** Commit `feat(app): Kit shelf in the Add panel (C20)`.

### Task 6: AI, docs and evidence → PR C20

**Files:**
- Modify: `ai/src/dev/spawnkit/ai/AgentSession.kt` (`SYSTEM`, around line 331) and
  `ai/test/dev/spawnkit/ai/GameArchitectTest.kt:173`
- Modify: `docs/gameplay.md` (new section "Pixel kit (C20)"), `docs/graphics-2d.md` (sprite sheets and tiles),
  `docs/operation-catalog.md`, `docs/ai-studio.md`, `docs/THIRD_PARTY.md`, `PROGRESS.md` and `AGENTS.md` (the
  Done/Now lines)
- Create: `tools/android-kit-smoke.py`

- [ ] **Step 1:** Add a GameArchitectTest assertion: `assertTrue("add_kit_piece" in AgentSession.SYSTEM)`. Run
  `./gradlew :ai:jvmTest --tests "*GameArchitectTest"`. Expected: FAIL.
- [ ] **Step 2:** Add this sentence to `SYSTEM`, verbatim: "For characters, items, tiles and backgrounds, prefer
  add_kit_piece: kit pieces are pixel art that come ready to play (the Hero walks and jumps, a Coin adds to Score).
  Use plain shapes only for what the kit lacks." Rerun: PASS. The server reuses the prompt
  (`HostedAi.kt:65`); rerun `./gradlew :server:test` and expect PASS.
- [ ] **Step 3:** Add a THIRD_PARTY row: "SpawnKit pixel kit — original 16×16 art drawn for SpawnKit
  (`core/gameplay/.../kit/`) — Apache-2.0". Write the doc sections, listing each test with its count.
- [ ] **Step 4:** Write `tools/android-kit-smoke.py`, modelled on `tools/android-physics-smoke.py`: real taps add
  the ground, hero and coin from the Kit shelf, then Play. Save screenshots to `docs/media/android-kit-*.png`. Run it
  on `Medium_Phone_API_36`.
- [ ] **Step 5:** Run the Global Constraints gates. All must be green. Commit
  `docs: pixel kit (C20) and Android evidence`, open **PR C20** (`Closes #120`) with the test counts, the contact
  sheet and the screenshots.

---

## Part 2 — C21 Movement, physics and views

Branch `feat/121-movement-views` from the C20 branch.

**System order:**
`program:execute → gameplay:controls → gameplay:mover → gameplay:motion → gameplay:physics → gameplay:follow → gameplay:animate`

### Task 7: Controls — "Moves with the arrows"

**Files:**
- Create: `core/gameplay/src/dev/spawnkit/gameplay/Controls.kt` (`Controls`, `Climbable`, codecs, `ControlsSystem`)
- Modify: `core/gameplay/src/dev/spawnkit/gameplay/Gameplay.kt` to register the components, descriptors,
  `controls_`/`climbable_` rule properties and the system, as at lines 198 and 314
- Modify: `core/gameplay/src/dev/spawnkit/gameplay/Physics.kt` (Body play state `wall`, `climbing`; skip gravity
  while climbing)
- Create: `core/gameplay/test/dev/spawnkit/gameplay/PlayHarness.kt`, moving `PhysicsTest`'s private helpers there
  (`add`, `body`, `solid`, `ground`, `play`, `tick`, `x`, `y`) plus `hold(vararg actionIds)`, which wraps
  `world.submitInput(InputFrame(down = …))` as `GameplayTest.holdRight` does
- Test: `core/gameplay/test/dev/spawnkit/gameplay/ControlsTest.kt`

**Interfaces:**
- Produces:
  - `Controls(style: String = "side", speed: Double = 5.0, acceleration: Double = 0.0, jump: Double = 15.0,
    wallJump: Boolean = false)` as `gameplay:controls`. `style` is a `ValueKind.Choice` of `side` ("Side view: walk
    and jump"), `four` ("Top-down, 4 directions"), `eight` ("Top-down, 8 directions") and `isometric` ("Isometric:
    up moves up the screen").
  - `Climbable(enabled: Boolean = true)` as `gameplay:climbable`.
  - `Body` play state (codec only, written when non-default): `wall: Long = 0` (−1 or +1 when last blocked moving
    left or right) and `climbing: Boolean = false`.
- **Behaviour** (no body: move the transform by v/60; with a body: set `vx`/`vy`):
  - **Target velocity from held actions:**
    - `side`: x only, from Left and Right.
    - `four`: one axis; horizontal wins when both are held.
    - `eight`: both axes, diagonals × 0.7071067811865476.
    - `isometric`: Up = (−1,−1), Down = (1,1), Left = (−1,1), Right = (1,−1), each × 0.7071067811865476, summed
      and capped to length 1 with `sqrt`.
  - **Acceleration** 0 sets the target at once. Otherwise each axis moves toward the target by acceleration/60 per
    tick, starting and stopping alike.
  - **`side` jump:** `wasPressed(JUMP)`, or `wasPressed(UP)` when not overlapping a Climbable, while `onGround` →
    `vy = −jump`. With `wallJump`, when
    not on the ground and `wall != 0` → `vy = −jump`, `vx = −wall · speed`.
  - **`side` ladders:** overlapping an enabled Climbable while holding Up or Down → `climbing = true` and
    `vy = ∓speed`. Overlapping it with neither held → `climbing = true` and `vy = 0`. Otherwise `climbing = false`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun sideWalksAtItsSpeed()                 // hold right 60 ticks on ground → x advanced 5.0 ± 0.1
@Test fun sideJumpsOnlyFromTheGround()          // press jump mid-air → vy unchanged
@Test fun fourWayIgnoresTheSecondAxis()         // hold right+down → y unchanged
@Test fun eightWayDiagonalsAreNotFaster()       // hold right+down 60 ticks → sqrt(dx²+dy²) = 5.0 ± 0.1
@Test fun isometricUpMovesUpTheScreen()         // hold up → dx < 0, dy < 0, dx == dy
@Test fun accelerationRampsUpAndDown()          // acceleration 10, speed 5 → vx 2.5 after 15 ticks; 0 15 ticks after release
@Test fun wallJumpPushesAway()                  // airborne against a wall on the right, press jump → vx = −5, vy = −15
@Test fun laddersLetYouClimbWithoutGravity()    // overlapping a ladder, hold up 30 ticks → y decreased 2.5 ± 0.1
@Test fun noBodyMovesTheTransform()             // controls without a body, hold left → x decreases speed/60 per tick
@Test fun controlledRunReplaysFromACheckpoint() // snapshot mid-run, same inputs → equal stateHash
```

- [ ] **Step 2:** Run `./gradlew :core:gameplay:jvmTest --tests "*ControlsTest" --tests "*PhysicsTest"`. Expected:
  ControlsTest FAILS; PhysicsTest still PASSES on the shared harness.
- [ ] **Step 3:** Implement as specified. Set `wall` in `PhysicsSystem.moveAxis` when blocked horizontally, and reset
  it at the start of each body's step.
- [ ] **Step 4:** Run the command. Expected: PASS. Add parity cases for the Controls and Climbable properties, then
  run `./gradlew :app:shared:jvmTest --tests "*OperationParityTest"`. Expected: PASS.
- [ ] **Step 5:** Commit `feat(gameplay): Controls for side, top-down and isometric walking, ladders, wall jumps (C21)`.

### Task 8: Physics upgrades — friction, one-way platforms, pushable crates, bodies that bump

**Files:**
- Modify: `core/gameplay/src/dev/spawnkit/gameplay/Physics.kt` (Body, Solid, descriptors, codecs, `PhysicsSystem`)
- Test: `core/gameplay/test/dev/spawnkit/gameplay/PhysicsUpgradesTest.kt`

**Interfaces:**
- Produces:
  - `Body.friction: Double = 0.0` (0..1000, "Friction", "slows it by this much per second when nothing drives
    it"). It applies only to bodies without Controls or Mover: on x when on the ground, and on both axes when
    gravity is 0.
  - `Solid.oneWay: Boolean = false` ("Only from above").
  - `Solid.pushable: Boolean = false` ("Can be pushed").
- **One-way:** it counts only when moving down and the body's bottom was at or above the solid's top
  (ε 1e-9) at the start of the moment. Settle ignores one-way solids.
- **Pushable:** when `moveAxis` hits a pushable solid, try to move it by the blocked remainder against the other
  solids (excluding itself and the pusher, one level deep). Move its transform by what fits, update its entry in this
  moment's solid snapshot, and stop the pusher at its new edge. A pushable solid that also has a Body keeps falling
  under its own gravity.
- **Bumping:** two bodies that are both Solid already block each other (each skips only itself). Pin this with a
  test, document it, and give `villager`, `crate` and the Task 10 enemies Solid where intended.
- **Fix:** Settle sets `onGround` only when `gravity > 0`.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun oldBodiesAndSolidsCaptureAsBefore()                // default Body()/Solid() capture == pre-C21 field sets
@Test fun frictionStopsASlidingBody()                        // gravity 0, vx 5, friction 10 → still after 30 ticks, x
                                                             // advanced 1.25 ± 0.05
@Test fun aBodyJumpsUpThroughAOneWayPlatformAndLandsOnIt()
@Test fun aBodyStandingOnAOneWayPlatformStaysOnIt()
@Test fun walkingIntoACratePushesIt()                        // crate moves right with the pusher, no overlap
@Test fun aCrateAgainstAWallStopsThePusher()
@Test fun aPushedCrateFallsOffALedge()                       // pushable + body crate past the edge → y increases
@Test fun twoSolidBodiesWalkingTogetherNeverOverlap()        // top-down, facing each other at speed 4 → gap ≥ 0 after 120 ticks
@Test fun aTopDownBodyPushedOutOfAWallIsNotOnTheGround()     // gravity 0, Move into a wall from below → onGround false
```

- [ ] **Step 2:** Run `./gradlew :core:gameplay:jvmTest --tests "*PhysicsUpgradesTest" --tests "*PhysicsTest"`.
  Expected: the new tests FAIL; the 14 old ones PASS.
- [ ] **Step 3:** Implement. Keep `+ - * /`, `abs`, `min`, `max` and `floor` only.
- [ ] **Step 4:** Run the command. Expected: all PASS. Add parity cases for `friction`, `oneWay` and `pushable`.
  Expected: PASS.
- [ ] **Step 5:** Commit `feat(gameplay): friction, one-way platforms and pushable crates (C21)`.

### Task 9: Mover — patrol, chase, flee, wander

**Files:**
- Create: `core/gameplay/src/dev/spawnkit/gameplay/Mover.kt` (`Mover`, codec, `MoverSystem`)
- Modify: `core/gameplay/src/dev/spawnkit/gameplay/Gameplay.kt` (register it, with `mover_` properties)
- Test: `core/gameplay/test/dev/spawnkit/gameplay/MoverTest.kt`

**Interfaces:**
- Produces:
  - `Mover(pattern: String = "patrol", speed: Double = 2.0, distance: Double = 3.0, axis: String = "across",
    target: String = "player", range: Double = 6.0, every: Double = 2.0, turnAtEdges: Boolean = true)` as
    `gameplay:mover` ("Moves by itself").
  - Play state (codec only): `tracked`, `originX`, `originY`, `heading: Long = 1`, `timer: Long = 0`.
  - `pattern` choices: `patrol`, `chase`, `flee`, `wander`. `axis` choices: `across`, `updown`.
- **Behaviour** (with a body, set velocity; without one, move the transform by v/60; a body with gravity > 0 gets
  x only):
  - **patrol:** the origin is fixed on the first tick. It moves along `axis` at `heading · speed` and flips
    `heading` when any of these holds:
    - it is `distance` past its origin in the heading's direction;
    - `body.wall == heading`;
    - `turnAtEdges`, gravity > 0, it is on the ground, and no solid contains the point (leading x + 0.05·heading,
      bottom + 0.05).
  - **chase / flee:** take the first object tagged `target`. At a distance (`sqrt`) of at least 0.05 and at most
    `range`, move toward it (chase) or away (flee) at `speed`, normalised. Otherwise stand still.
  - **wander:** every `every` seconds (`timer`), draw from the world's `gameplay:random`: stop, left, right, up or
    down (stop, left or right when gravity > 0).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun patrolTurnsAtItsDistance()        // speed 2, distance 3 → x within [0, 3] over 600 ticks, both ends reached
@Test fun patrolTurnsAtAWall()
@Test fun patrolTurnsAtALedgeInsteadOfFalling()
@Test fun chaseClosesInWithinRange()        // target 4 away → distance smaller after 60 ticks
@Test fun chaseIgnoresATargetOutOfRange()   // target 10 away, range 6 → still
@Test fun fleeMovesAway()
@Test fun wanderIsTheSameForTheSameSeed()   // two worlds, same seed → equal positions after 600 ticks
@Test fun moverRunReplaysFromACheckpoint()
```

- [ ] **Step 2:** Run `./gradlew :core:gameplay:jvmTest --tests "*MoverTest"`. Expected: FAIL.
- [ ] **Step 3:** Implement.
- [ ] **Step 4:** Rerun. Expected: PASS. Add parity cases for the Mover properties. Expected: PASS.
- [ ] **Step 5:** Commit `feat(gameplay): Mover for patrolling, chasing, fleeing and wandering (C21)`.

### Task 10: Animate, and the kit pieces upgraded

**Files:**
- Create: `core/gameplay/src/dev/spawnkit/gameplay/Animate.kt` (`Animate`, codec, `AnimateSystem`)
- Modify: `Gameplay.kt` (register it, with `animate_` properties); `kit/PixelKit.kt` (the † pieces)
- Test: `core/gameplay/test/dev/spawnkit/gameplay/AnimateTest.kt`; `kit/PixelKitTest.kt` (update)

**Interfaces:**
- Consumes: `SheetRows`, `Sprite2D.frame`/`row`/`flipX`, `Body.onGround`/`vy`.
- Produces:
  - `Animate(style: String = "side", fps: Double = 8.0)` as `gameplay:animate` ("Animated character"). Styles:
    `side`, `topdown`.
  - Play state: `tracked`, `lastX`, `lastY`, `clock: Long`.
- **Behaviour.** Movement is the change in world position since the last moment, so it works with Controls, Mover,
  Move blocks and physics alike. It counts as moving when |d| > 1e-6.
  - `frame = floor(clock · fps / 60) mod columns`; `clock` counts ticks.
  - **side:** `flipX = dx < 0`, unchanged when dx = 0. Row:
    - in the air with a body → `SIDE_JUMP` if vy < 0, else `SIDE_FALL`;
    - otherwise moving → `SIDE_WALK`;
    - otherwise `SIDE_IDLE`.
  - **topdown:** the row follows the dominant axis (`TOP_LEFT`, `TOP_RIGHT`, `TOP_UP`, `TOP_DOWN`; ties go to
    horizontal). When not moving: frame 0, row kept, `clock = 0`.
- **Piece upgrades:**

  | Piece | Becomes |
  |---|---|
  | `hero-side` | Controls `side` + Animate `side`; its Move/Jump rules are removed |
  | `hero-top` | Controls `eight` + Animate `topdown`; rules removed |
  | `villager` | Body (gravity 0) + Mover `wander` + Animate `topdown` + Solid |
  | `slime` | Body + Mover `patrol` + Animate `side` |
  | `bat` | Mover `chase` (range 5, no body) |
  | `ghost` | Mover `chase` (range 4) |
  | `crate` | Body + Solid `pushable` |
  | `plank` | Solid `oneWay` |
  | `ladder` | Climbable |

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun walkingRightUsesTheWalkRowAtItsFps()   // fps 8: frame advances every 7.5 ticks (0,0,…,1 at tick 8)
@Test fun walkingLeftMirrors()
@Test fun risingThenFallingUsesJumpThenFallRows()
@Test fun standingStillInTopDownShowsFrameZero()
@Test fun walkingUpInTopDownUsesTheUpRow()
@Test fun animationReplaysFromACheckpoint()
// PixelKitTest updates: theSideHeroAnimatesWhileWalking (row SIDE_WALK while holding right);
// theTopDownHeroFacesWhereItWalks; aSlimePatrolsWithoutFallingOffItsPlatform; theHeroPushesACrate
```

- [ ] **Step 2:** Run `./gradlew :core:gameplay:jvmTest --tests "*AnimateTest" --tests "*PixelKitTest"`. Expected:
  FAIL.
- [ ] **Step 3:** Implement Animate and upgrade the pieces.
- [ ] **Step 4:** Rerun. Expected: PASS. Add Animate parity cases. Rerun `*OperationParityTest`: PASS.
- [ ] **Step 5:** Commit `feat(gameplay): animated characters; kit pieces walk, patrol and chase (C21)`.

### Task 11: Views — parallax and depth sort (11a); isometric (11b, the cut line)

**Files:**
- Modify: `core/graphics/src/dev/spawnkit/graphics/Graphics2D.kt` (`Transform2D.depth`, `Camera2D.view`,
  descriptors, codecs)
- Modify: `core/graphics/src/dev/spawnkit/graphics/RenderList.kt` (`ViewMode`, `CameraView.mode`, `renderList`,
  `ViewTransform`)
- Modify: `render/src/dev/spawnkit/render/RuntimeCanvas.kt` only if needed. Upright items are already ordinary
  transforms.
- Test: `core/graphics/test/dev/spawnkit/graphics/ViewsTest.kt`; `RuntimeCanvasRenderTest` (an isometric
  screenshot); `core/gameplay/test/.../ViewsGameplayTest.kt`

**Interfaces:**
- Produces:
  - `Transform2D.depth: Double = 1.0` (0..1, Basic, "Distance": 1 normal, below 1 farther away, 0 fixed to the
    screen).
  - `Camera2D.view: String = "flat"` (Choice of `flat` "As drawn", `depth` "Top-down: lower objects in front",
    `isometric` "Isometric 2.5D").
  - `public enum class ViewMode { Flat, Depth, Isometric }` and `CameraView.mode: ViewMode = ViewMode.Flat`.
- **11a, parallax:** a root object's drawn translation gains `camera.center × (1 − depth)`, and its children inherit
  it.
- **11a, depth sort:** in `Depth` and `Isometric` modes, items in the same layer are ordered by their world bottom
  edge (y + height/2; in isometric, x + y of the bottom centre). Ties keep scene order. Layers still come first.
- **11b, isometric:** `iso(x, y) = (x − y, (x + y) / 2)`.
  - **Ground items** (shapes and `repeat` sprites) are drawn through `iso ∘ world`.
  - **Upright items** (other sprites and text) keep their own size: they are translated so their bottom centre lands
    on `iso(bottom centre)`.
  - `ViewTransform.worldToScreen` composes `iso`, and `toWorld` inverts it, so taps map to the ground point. An
    upright sprite is tapped at its foot. Document this limit.

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun oldTransformsAndCamerasCaptureAsBefore()
@Test fun parallaxOffsetsByDepth()                  // camera at (10, 0): depth 1 → drawn x 0; depth 0.5 → 5; depth 0 → 10
@Test fun depthViewDrawsLowerObjectsInFront()       // same layer, tree bottom 2.0 vs hero bottom 2.5 → hero after tree
@Test fun depthNeverCrossesLayers()                 // a lower object on a lower layer still draws first
@Test fun isometricMapsTheGroundToADiamond()        // the unit square's corners map to (0,0), (1,0.5), (0,1), (−1,0.5)
@Test fun isometricToWorldInvertsWorldToScreen()    // round trip of 5 points within 1e-9
@Test fun uprightSpritesStandOnTheirFootPoint()
// ViewsGameplayTest: the same scripted Forest-style run gives an equal stateHash under flat, depth and isometric views
```

- [ ] **Step 2:** Run `./gradlew :core:graphics:jvmTest --tests "*ViewsTest" :core:gameplay:jvmTest --tests "*ViewsGameplayTest"`.
  Expected: FAIL.
- [ ] **Step 3:** Implement 11a. Rerun: the 11a tests PASS. Commit
  `feat(graphics): parallax depth and depth-sorted top-down view (C21)`.
- [ ] **Step 4:** Implement 11b. Rerun: all PASS, plus the isometric render screenshot. Add parity cases for `depth`
  and `view`. Expected: PASS.
- [ ] **Step 5:** Give the kit's `sky` hills child depth 0.6 and the `cloud` piece depth 0.3. Rerun `*PixelKitTest`:
  PASS. Commit `feat(graphics): isometric camera view (C21)`.

### Task 12: Forest Quest, the builder test, the AI and evidence → PR C21

**Files:**
- Modify: `app/shared/test@jvm/dev/spawnkit/app/presets/PresetRecipes.kt`:
  - add a `kit(pieceId, x, y)` helper that calls `applyCatalog("add_kit_piece", …)`;
  - add a `forestQuest()` recipe.
- Modify: `core/presets/src/dev/spawnkit/presets/GamePresets.kt` to add
  `GamePreset("forest-quest", "Forest Quest", …, complete = false)`.
- Create: `presets/forest-quest/project.json` (generated with `SPAWNKIT_WRITE_PRESETS=1`); `presets/README.md` row
- Test: `app/shared/test@jvm/dev/spawnkit/app/presets/ForestQuestTest.kt`;
  `app/shared/test@jvm/dev/spawnkit/app/MovementUiTest.kt`
- Modify: `AgentSession.SYSTEM` plus its GameArchitectTest assertion; `docs/gameplay.md` ("Movement, physics and
  views (C21)"); `docs/graphics-2d.md`; `PROGRESS.md`; `AGENTS.md`
- Create: `tools/android-movement-smoke.py`

**Forest Quest** (a top-down starter, camera view `depth`) is built only from kit pieces and general blocks:
- a grass floor, a path, walls and fences around the edge, trees and a house;
- `hero-top`, a wandering villager, two patrolling slimes and a chasing ghost;
- three coins and a pushable crate that blocks the path to a `flag`;
- the flag goes to a Win scene with a "You found the way!" text and a Play again button.

Its `teaches` list: "Controls", "Mover", "Animate", "Camera view", "Pushable crate".

- [ ] **Step 1: Write the failing tests**

```kotlin
// ForestQuestTest (drives the real PlaySession, like CompleteGamesTest)
@Test fun aScriptedWalkCollectsTheCoinsPushesTheCrateAndWins()   // Win scene reached; Score 3
@Test fun anIdlePlayerNeverWins()                                // 30 s idle → never the Win scene; Score stays 0
// MovementUiTest (phone + desktop)
@Test fun aPhoneCreatorBuildsATopDownRoom() = check(compact = true)
@Test fun aDesktopCreatorBuildsATopDownRoom() = check(compact = false)
// check(): kit-view:TopDown, kit:grass-floor, kit:hero-top, kit:wall (placed right of the hero); set the camera's
// View to "Top-down: lower objects in front" in the inspector; Play; hold control:input:right 2 s →
// the hero stops at the wall and sprite_row == SheetRows.TOP_RIGHT. Screenshot.
```

- [ ] **Step 2:** Run `./gradlew :app:shared:jvmTest --tests "*ForestQuestTest" --tests "*MovementUiTest" --tests "*PresetRecipesTest"`.
  Expected: FAIL.
- [ ] **Step 3:** Write the recipe. Regenerate with
  `SPAWNKIT_WRITE_PRESETS=1 ./gradlew :app:shared:jvmTest --tests "*PresetRecipesTest"`. Then add the preset entry.
- [ ] **Step 4:** Rerun Step 2. Expected: PASS. Also run `./gradlew :core:presets:jvmTest` (`PresetGamesTest`).
  Expected: PASS.
- [ ] **Step 5:** Add this sentence to `SYSTEM`, verbatim: "For top-down games use the top-down Hero (Controls) with
  a camera whose view is depth; enemies and villagers move with the Mover component, and characters animate with
  Animate." Assert `"Mover" in SYSTEM` in GameArchitectTest. Run `./gradlew :ai:jvmTest :server:test`. Expected:
  PASS.
- [ ] **Step 6:** Write `tools/android-movement-smoke.py`: open Forest Quest from New game, play it, and hold the
  on-screen Right. Save screenshots to `docs/media/android-forest-*.png`, plus an isometric screenshot made by
  switching the camera view. Run it on `Medium_Phone_API_36`.
- [ ] **Step 7:** Write the docs, with each test and its count and the limits:
  - no slopes;
  - one-level pushing;
  - upright sprites are tapped at their foot in isometric view;
  - rotation still does not turn boxes.
- [ ] **Step 8:** Run all the Global Constraints gates. All must be green. Commit
  `docs: movement, physics and views (C21) with Android evidence`. Open **PR C21** with
  `Closes #121, Closes #92`.

---

## Verification (end to end)

1. **Gates per PR:**
   - `./gradlew spotlessApply`;
   - then `./gradlew spotlessCheck allJvmAndWebTests`;
   - then `./gradlew localNativeTests`;
   - then `./kotlin.bat check ktlint` and `./kotlin.bat test -p jvm -p android -p mingwX64`.

   Take exact native counts from `*/build/test-results/*/*.xml`.
2. **Desktop by hand:** `./kotlin.bat run -m desktopApp`.
   - New game → Blank → Add → Kit: build a side level (ground, plank, hero, coins, slime, flag) and play it. The hero
     animates, the slime turns at the ledge, and coins update Score.
   - Then build a top-down room (floor, walls, trees, crate, hero) with camera view Depth: walk behind a tree and
     push the crate.
   - Switch the camera view to Isometric and play again. Movement follows the screen and the gameplay is unchanged.
3. **Android:** `python tools/android-kit-smoke.py` and `python tools/android-movement-smoke.py` on
   `Medium_Phone_API_36`, with screenshots checked by eye.
4. **AI:** in the builder chat, ask "make a top-down forest game with coins and a slime". The applied changes use
   `add_kit_piece`, and the game plays.
5. **Old games unchanged:** `PresetRecipesTest` passes with no JSON changes to the existing eight presets, and
   `CompleteGamesTest` passes.
