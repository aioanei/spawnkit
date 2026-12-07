# Gameplay facilities and the standard engine — C4a

Tracked by [issue #49](https://github.com/aioanei/spawnkit/issues/49). This is item C4a of the
[contest delivery track](plans/2026-11-20-engine-foundation-revision.md#contest-delivery-track). It gives
[portable programs](runtime-programs.md), and therefore the visual rules of C4b, the general facilities that real
no-code mechanics need. Examples are collecting items, tapping for coins, passive income and showing a score. There
are no genre-specific opcodes: every mechanic is an ordinary rule built from these pieces.

## `core/gameplay`

| Piece | What it is |
|---|---|
| `Tag` (`gameplay:tag`) | A group name such as `player`, `coin` or `enemy`, compared ignoring case and surrounding spaces. Rules find and test objects by tag. |
| `NumberValue` (`gameplay:number`) | A whole number kept by an object: a score, coins, lives. |
| `gameplay:random` | Each world's `SeededRandom`, started from the engine seed and checkpointed with the world. |
| `Gameplay.bounds` | An object's world box: its shape (else sprite, else text) size, moved and scaled by it and its parents. |
| `StandardEngine` | Installs 2D presentation, gameplay, the standard input actions and rules. The builder uses it, and exported players will construct the same engine. |

### What rules can use

`Gameplay.bind` adds these to a `ProgramHostBuilder`. `StandardEngine` also adds the
[input functions](runtime-programs.md#input-functions-r2e) for the standard actions.

**Properties** come from the component descriptors, so rules obey the same limits as the inspector:

- `x`, `y`, `rotation`, `scaleX`, `scaleY`, `depth`;
- `shape_…`, `sprite_…`, `text_…` and `camera_…` (for example `shape_width`, `text_text`);
- `tag` and `number`;
- `body_…`, `solid_…`, `controls_…`, `climbable_…`, `mover_…`, `animate_…`, `health_…` and `hearts_…`, plus
  `health_damage` and `health_healing`, which hold the damage and healing asked for this moment (#134).

Colors are not yet available to rules.

**Functions:**

| Function | Result |
|---|---|
| `touching(tag)` | Yes when this object's box overlaps (or meets) another object with the tag. An object never touches itself; objects without a shape, sprite or text cannot be touched; hidden shapes still count, like invisible walls. |
| `tapped()` | Yes when a pointer went down on this object this tick: pressed now, not pressed by the same pointer on the previous tick, inside the box. Holding does not repeat. |
| `firstTagged(tag)` | The first object with the tag in scene order; faults with a clear message when there is none. |
| `countTagged(tag)` | How many objects have the tag. |
| `textOf(n)` | A whole number as text, for labels such as `"Score: " + textOf(n)`. |
| `random(min, max)` | A whole number from min to max inclusive, from the seeded generator. Both ends must be within ±10⁹, and min must not exceed max. |
| `tick()` | The current tick, 60 per second. The first tick is 1, so "every second" is `tick() % 60 == 0`. |
| `isDown`, `wasPressed`, `wasReleased` | The standard actions `input:left`, `input:right`, `input:up`, `input:down` and `input:jump`. |

### Determinism

Touching and tapping use only `+`, `*`, comparisons and `abs`, so every target makes the same decisions. Rotation
therefore does not turn an object's box. Pointer positions are world units: hosts convert screen positions through
the camera. Touching reads positions as they stand when the function is called, including earlier rules' committed
moves this tick, but not moves made earlier in the same rule run (those apply when the run finishes).

## Rule blocks (C4c)

`RuleBlocks` is the friendly block vocabulary of the standard engine, used by the builder's rule editor and available
to agents. A `Rule` is a When block, optional And-if blocks and Do blocks; it is checked every tick.

| Conditions (When / And if) | Actions (Do) |
|---|---|
| Every moment · Game starts · Every N seconds | Move left/right/up/down at a speed per second |
| Touching a tag · Tapped | Add to / take from a number (this object or a tagged one) |
| Holding / pressing a standard action | Set a number |
| A number compared with a value | Show a number in a text, after a prefix ("Score: n") |
| How many objects have a tag, compared with a value | Remove this object |
| Hearts compared with a value · Was hurt ([#134](#health-and-hearts)) | Set plain text on this object or a tagged one |
| | Play sound · Shake the camera · Flash the screen · Burst · Blink · Take damage · Heal ([#134](#game-feel-sound-effects-and-health-134)) |

- **One executable model.** `RuleBlocks.compile` turns rules into ordinary every-tick handlers (one `if` each). Every
  node of a block carries the block's node ID (`rule<i>.if<k>` or `rule<i>.do<k>`) and its plain description, so
  diagnostics and faults point at the block (`RuleBlocks.locate`).
- **Safe round trip.** `RuleBlocks.decompile` reads a handler as blocks only when compiling the recognised rule
  reproduces it exactly. Anything else, such as a rule written by an agent, is a `RuleItem.Advanced` rule: it is shown
  read-only and kept byte-for-byte when other rules change. The rule number comes from the handler's own node ID, so
  block rules stay blocks when rules around them are added or removed; recompiling renumbers them by position.
- **Timing.** The world counts ticks from 1: "Game starts" is `tick() == 1` and "Every N seconds" is
  `tick() % (60·N) == 0`.

## Scenes and "Go to scene" (C9)

- **The block.** `Action.GoToScene(sceneId)` compiles to a program effect request named `goToScene`, with the scene
  ID as its payload. It is checked every tick like any rule.
- **Switching.** After each tick, `StandardEngine.handleRequests(world, project, sceneId)` makes requested copies and
  returns the last scene request once.
  `PlaySession` (`player/playerKit`, created with `StandardEngine.playSession`) then switches to a fresh world of that
  scene. Builder Play, exported players and the web player all behave this way.
  - Going to the scene that is already playing restarts it.
  - Pointers pressed on the old scene are dropped.
  - Numbers marked **Keep across scenes** carry over by tag (C14a).
- **Missing scenes.**
  - Rule edits cannot add a "Go to scene" for a missing scene.
  - A target removed later is a rule problem on the block ("that scene was removed").
  - During play, such a request is ignored with a message.
- **Title screens.** The builder's "+ Title screen" applies one `Batch` of catalog operations:
  - a Title scene with a background, the game's name, and a Play button tagged `play-button`;
  - the button's rule "When tapped → Go to scene ⟨previous start scene⟩";
  - moving the Title scene to position 1, so it becomes the start scene.

  Everything is then edited with the normal inspector and rules. Since C15 it first asks for a layout (below).

## Home screen kit (C15a)

The first half of [#89](https://github.com/aioanei/spawnkit/issues/89), so a game gets a real home page made of
several objects. [Plan](plans/2026-11-23-c15a-home-screen-kit.md).

- **Palette pieces.** **Button**: a green shape with a Play label inside it and "When tapped → Go to scene ⟨the next
  scene⟩" (the first other scene after the last; no rule while the game has one scene). **Text**: words on the screen.
  A piece with parts is one undo step.
- **Grouping.** `move_into` puts an object inside another, or back at the top level, and keeps it where it is on
  screen. In the builder: "Move into…" under the object's name in the inspector, or hold a row of the scene list and
  drag it onto another row (or below the list for the top level).
- **Title screen layouts.** "+ Title screen" offers Play; Play + Levels; Play + Levels + Shop + How it works. Each
  extra button goes to a scene made in the same step: **Levels** has a button for every scene the game had, in one
  centred column for up to four levels, then two and three narrower columns, so it fits a phone held upright; **Shop** and **How it works** have a heading, texts to replace and a Back button. A Shop's items and purchases
  come with C12.

Tests: `MoveIntoTest` 4 (common); `HomeScreenKitTest` 7 checks that level buttons fit a phone and plays the full layout from the title to the levels, a level,
the shop and How it works and back; `HomeScreenKitUiTest` builds a button and text, groups them with Move into… and by
dragging, and adds the full layout, on phone and desktop; `OperationParityTest` adds `move_into`.

On the Android API 36 emulator, `tools/android-home-smoke.py` adds the full layout and a Text with real taps, moves the
Text into the Play button with Move into…, plays the home screen and opens Levels from its button. Screenshots:
[editing](media/android-home-edit.png), [home screen](media/android-home-play.png),
[levels](media/android-home-levels.png). Importing images, the Image piece and a logo come with C15b.
- **Evidence.** Android emulator screenshots: [editing](media/android-title-edit.png),
  [playing the title](media/android-title-play.png), [after tapping Play](media/android-title-level.png).

## Images in projects (C15b)

The second half of [#89](https://github.com/aioanei/spawnkit/issues/89). Decision:
[ADR-0012](adr/0012-images-in-projects.md); [plan](plans/2026-11-23-c15b-images.md).

- **Stored in the project.** `Project.images` keeps each PNG in Base64 with its SHA-256. The workspace file moved to
  schema 2; schema 1 files open with no images. Limits: 2048 × 2048 pixels and 512 KB per image, 4 MB per game, and a
  10 Mi-character project file. Saves, exports, the Arcade and the web player carry the images with the project.
- **Importing.** The Add panel's **Image…** piece chooses a picture on Android (the system picker) or desktop (a file
  dialog) and places it in the scene, as one undo step; **Import…** only adds it to the game's image list. Other
  formats and large photos are converted to a PNG whose longest side is at most 1024 pixels. iOS and the web builder
  have no picker yet.
- **Using.** A sprite's **Image** is chosen from the game's images in the inspector; **Pixelated** keeps pixel art
  crisp. The image list offers Add, Rename and Remove; an image a sprite shows cannot be removed.
- **Drawing.** `rememberProjectImages` decodes each picture once per hash and gives it to `RuntimeCanvas` in the
  builder, Play, exported players and the web player. Images never enter the simulation.

Tests: `ImagesTest` 10 (common: SHA-256 vectors, PNG checks, operations, catalog, schema 1 migration, damaged files);
`GamePackageTest` and the server's `ArcadeTest` carry an image through export and the Arcade; a render test shows a
pixelated sprite's hard edge; `ImagesUiTest` imports, places, picks and plays a picture on phone and desktop; parity
cases cover the three image operations, the sprite's image and Pixelated.

On the Android API 36 emulator, `tools/android-logo-smoke.py` pushes an original logo
(`tools/fixtures/spawnkit-logo.png`) to the device's pictures, adds a title screen, imports the logo with **Image…**
through the system photo picker, and plays the home screen with it. The photo picker hides file names, so the image is
called Picture. Screenshots: [picker](media/android-logo-picker.png), [editing](media/android-logo-edit.png),
[home screen with the logo](media/android-logo-play.png).

## Test ads with real counts (C12a)

The first half of [#77](https://github.com/aioanei/spawnkit/issues/77). [Plan](plans/2026-11-23-c12a-test-ads.md).

- **Settings.** `Project.ads` (workspace schema 3; older files open with ads off): a banner on the start scene and an
  interstitial between scenes every N scene changes. The Release Manager's **Test ads** card changes them with the
  `set_ads` operation, so agents can too.
- **Players.** `AdLayer` (`player/playerKit`) shows a labelled **TEST AD — SpawnKit** panel from `TestAdHost`; there is
  no ad SDK and no third-party call. `AdSchedule` never shows an interstitial on the first scene change, so never
  before the first play, and an interstitial pauses the game until it is closed. `AdHost` returns an explicit
  `AdResult`, so a real network (K6) can plug in later.
- **Counting.** Only the Arcade's web player has an `AdReporter`. It batches views and clicks to
  `POST /api/games/{slug}/ad-events` with a random play-session ID and numbered events, and no personal data. The
  server counts each session and number once, limits reports per address, and keeps totals per game and UTC day
  (database schema 2). Builder previews and offline web exports have no reporter, so they are never counted.
- **Statistics.** My games → **Ad statistics** (owner only, `GET /api/games/{slug}/ad-stats`) shows views, clicks
  and click-through rate per day, "Revenue: $0.00 — test ads earn nothing", and an optional What if line labelled "an
  estimate, not earnings".

Tests: `AdSettingsTest` 4 (common), `AdsTest` 4 (player), the server's `AdStatsTest` 3, `TestAdsUiTest` on phone and
desktop, and the `set_ads` parity case.

## Complete-game templates (C17)

[#91](https://github.com/aioanei/spawnkit/issues/91). Three complete games in **Project → New game**, listed under
**Complete games** above the starters. They are made from builder calls in `PresetRecipes` like the other presets and
use only general blocks (ADR-0006). Each has the full title layout (Play, Levels, Shop, How it works), kept values,
a shop with test purchases, test ads, and win and lose scenes. An ending resets the kept values, so the next run
starts fresh, while anything bought in the shop before playing is kept.

| Template | Kind | What it uses |
|---|---|---|
| **Toaster Tycoon** | Tycoon | Tapping, income per second (Add one number to another), upgrades bought with toast, the Bakery unlocked at 300 toast, a 3-minute shift; a 1000-toast crate as a test purchase |
| **Sky Hopper** | Platformer, 3 levels | Body and solid physics, gaps, patrolling enemies, a moving platform, camera follow with the HUD grouped inside the camera, coins and lives across levels; Super jump and an extra life as test purchases |
| **Star Defender** | Shooter, 3 waves | Invaders spawned from a template at random spots, shots spawned from the ship, Leaves the play area, score and lives across waves; extra lives as a test purchase or for 50 score |

`CompleteGamesTest` drives the real play session with scripted players: a tycoon reaches 5000 toast and an idle one
runs out of time, then restarts fresh; toast bought in the shop carries into play; a hopper clears three levels
(waiting at gaps and jumping over approaching enemies), one walking off the edge loses every life, and Super jump
jumps higher; a pilot clears three waves with the score kept, and an idle one loses the ship. `PresetGamesTest` checks
every preset loads without problems, uses the blocks it lists, and has working Play and How it works buttons, and the
picker test checks the groups in both layouts.

On the Android API 36 emulator, `tools/android-templates-smoke.py` opens each template from New game with real taps,
plays its title screen and starts the first level ([picker](media/android-templates-picker.png),
[Sky Hopper level 1](media/android-template-sky-play.png)). Known limit: in Sky Hopper, coins are kept when a level
restarts after a lost life, while the level's coins come back, so they can be collected again.

## Test purchases (C12b)

The second half of [#77](https://github.com/aioanei/spawnkit/issues/77), so a shop scene can sell things without
charging money.

- **The block.** "Test purchase ⟨product⟩ for $⟨price⟩, then add ⟨amount⟩ to ⟨number⟩" (`Action.TestPurchase`, in the
  catalog as `TestPurchase`). It compiles to a `purchase` effect; `StandardEngine.handleRequests` hands purchases to
  the player, and `StandardEngine.grant` adds the amount to the target's number, for example coins, lives or a
  game-wide value that unlocks a skin or a level.
- **Players.** `PlaySession.offer` pauses play, and `PurchaseLayer` asks "Buy ⟨product⟩ for ⟨price⟩?" under **TEST
  PURCHASE: no money is charged**. Buy grants the item; Cancel grants nothing. Builder Play shows the same dialog and
  never reports.
- **Counting.** The Arcade's web player reports completed purchases to `POST /api/games/{slug}/purchase-events`, with
  the same play-session ID and event numbers as ads, so each is counted once (database schema 3). Ad statistics show
  "Test purchases N — no money is charged" per day and product, and revenue stays $0.00.
- **Later.** Real payments (Google Play Billing, App Store, Stripe) can plug in behind the same purchase step after
  launch.

Tests: `TestPurchaseTest` 2 (common), `TestPurchasesTest` 2 (player), the server's purchase counting in `AdStatsTest`,
the statistics in `TestAdsUiTest`, and the `TestPurchase` parity case.

## Game-wide values, randomness, economy and spawning (C14a)

Blocks for complete games ([#88](https://github.com/aioanei/spawnkit/issues/88)), all general and all in the block
catalog, so the block dialog and the agent tools include them:

- **Game-wide values.** A Number with **Keep across scenes** carries its value to the object with the same tag in the
  next scene (`StandardEngine.carryKeptNumbers`, used by every play session). The session remembers values whose tag a
  scene lacks, so coins survive a shop scene without a coins label. A title screen's "Game starts → set Coins to 0"
  starts a fresh run. Existing number blocks (add, set, compare, show) work on kept numbers through their tag.
- **Set a random number** from a range, from the seeded generator, so a game always rolls the same way.
- **Add one number to another**, for income: "Every second, add Income to Coins".
- **Templates and Spawn a copy.** An object with the **Template** component stays in the builder but is left out of
  play. "Spawn a copy of ⟨tag⟩ at ⟨this object / an object with a tag / a point / a random spot⟩, moving ⟨direction⟩
  at ⟨speed⟩" asks for a copy; after the tick, players build it from the authored object, with its own rules, just as
  they handle "Go to scene". Copies that move get **Steady movement** (`gameplay:motion`), which the engine applies each
  tick after rules. A world stops spawning at 2,000 objects, including every child in a copy; a copy that does not fit
  is skipped as a whole. Spawning at this object or a tagged object includes its parents' translation and scale, and
  sees moves made earlier in the same rule.
- **Leaves the play area** is true when an object is wholly outside a box (40 × 24 units by default) around the first
  active camera, divided by its zoom. The box is the same on every screen, so play stays deterministic.

Common tests: `KeptNumbersTest` 4, `NumberBlocksTest` 4, `SpawnTest` 9 and `PlayAreaTest` 3;
`PlaySessionScenesTest` +2; `OperationParityTest` adds each new block and changes kept numbers, templates and steady
movement by hand and by the agent tool with the same result. `SpawningUiTest` builds a template, its cleanup rule
and a moving-copy rule with taps on phone and desktop, then plays them.

On the Android API 36 emulator, `tools/android-spawn-smoke.py` creates the template, its cleanup rule and a spawner
with real taps, then checks that the copy moves down. Screenshots: [rules](media/android-spawn-rules.png),
[playing](media/android-spawn-play.png), [after moving](media/android-spawn-moving.png).

## Platform physics and camera follow (C14b)

The rest of [#88](https://github.com/aioanei/spawnkit/issues/88), for platformers and levels wider than the screen.
[Plan](plans/2026-11-23-c14b-physics-camera.md).

- **Body** (`gameplay:body`): speed across and down, gravity (50 by default; 0 floats, for games seen from above),
  bounce (0 to 1) and fastest fall (20), in world units per second. Rules can read and set them as `body_vx`, `body_vy`
  and so on.
- **Solid** (`gameplay:solid`): bodies stand on it and cannot pass through it. The builder's Platform piece is solid.
- **One physics system** (`gameplay:physics`) runs after rules and steady movement. For each body in scene order:
  1. *Ride:* a body that stood on a solid moves with that solid's movement since the last moment, however the solid
     moved: steady movement or Move blocks with the patrol pattern (a number for the direction, edges that flip it).
  2. *Settle:* a body overlapping a solid, for example walked into a wall by a Move block or met by a rising platform,
     is pushed out the shorter way; exactly in the middle, it goes on top.
  3. *Gravity,* never beyond the fastest fall.
  4. *Across, then down,* in steps no longer than the body (at most a quarter unit), so fast bodies cannot pass
     through thin walls. A solid stops the body at its edge, and the speed reverses times the bounce; small rebounds
     stop, so bouncing bodies come to rest. Landing while moving down means **on the ground**.

  Edges that only meet do not count, so a body on the ground walks freely. Only `+ - * /`, comparisons, `abs`, `min`,
  `max` and `floor` are used, and the body's on-the-ground flag and each solid's last position are checkpointed, so a
  run repeats exactly on every target and from a checkpoint.
- **Blocks:** **On the ground** (condition); **Jump** at a speed, only from the ground (15 jumps a little over 2 units
  with normal gravity); **Set speed** in a direction, for springs, knock-back and dashes. Walking stays the Move block.
- **Follow** (`gameplay:follow`): keeps its object at the first object with a tag (player by default), across, up and
  down, or both. On a camera, the view follows the player; Leaves the play area then uses the moving camera. It runs
  after physics, so the camera never lags a moment behind.

Bodies collide with objects that have Solid, including other bodies with Solid. Collision boxes stay axis-aligned.
**On the ground** applies to bodies with downward gravity. A body on a platform at the very start rides from the
second moment, once its footing is known. **Leaves the play area** also fires for objects outside the camera's area
at the start. In wide levels, use it for shots and place enemies with other rules.

Common tests: `PhysicsTest` 14, `PhysicsBlocksTest` 4 and `FollowTest` 5; `OperationParityTest` adds the three blocks
and the Body, Solid and Follow properties; `PhysicsUiTest` builds a platform, a player with a body and a Jump rule, and a
following camera by taps on phone and desktop, then plays it: the player lands, jumps with the on-screen button or Space,
and lands again.

On the Android API 36 emulator, `tools/android-physics-smoke.py` builds the same game with real taps and checks that the
player stands on the platform and jumps. Screenshots: [rules](media/android-physics-rules.png),
[playing](media/android-physics-play.png), [jumping](media/android-physics-jump.png).

## Pixel kit (C20)

Tracked by [issue #120](https://github.com/aioanei/spawnkit/issues/120). A creator can add a character, an item, a
tile or a background that is pixel art and already plays, without drawing or wiring anything.

- **Art.** 34 original pixel-art sheets on one 16-colour palette, "SpawnKit 16" (`KitPalette`), drawn as text rows
  (`SheetRows`, `PixelSheet`, `KitArt`) in `core/gameplay/src/dev/spawnkit/gameplay/kit/`. `.` is transparent. 16 px
  is 1 world unit and kit sprites are always `pixelated`. All art is original to SpawnKit (Apache-2.0,
  [THIRD_PARTY](THIRD_PARTY.md)). Contact sheet: ![the kit](media/kit-contact-sheet.png)
- **Pieces.** `PixelKit` lists 35 ready-to-play pieces (37 from C21, with `slime-top` and `crate-top`) in categories (Tiles, Characters, Items, and more), each for
  the Side view or the Top-down view. A piece is a bundle of components and rules; the hero walks and jumps, a Coin
  adds to Score, and so on. The side-view hero's camera follows across but not down, so the hero also has a "Left the
  play area" rule: falling off the level plays the hit sound and starts the scene over, instead of leaving an empty
  screen (`PixelKitTest.aSideHeroThatFallsOffTheLevelStartsTheSceneOver`, `aSideHeroOnTheGroundDoesNotStartOver`).
- **Operation `add_kit_piece`** (scene, piece, x, y): one undo step. It reuses an image already in the game (matched
  by SHA-256) rather than adding a copy. It adds the Score, Lives and Keys labels a piece needs (stacked at x -2.5 and y -4.0,
  -3.3 and -2.6, text size 0.6, inside the first camera when there is one; from C21 on layer 100, above scenery), and a following camera for a hero when the scene has
  none. If the object ID counter is stale it refuses plainly instead of reusing an ID.
- **Fixed on the way.** `Editor.catalogContext()` and `StagedChanges.catalogContext()` now take the ID counter from
  `saveSnapshot()`, so place, undo, place no longer reuses an ID (regression tests in `EditorTest` and
  `StagedChangesTest`).
- **Kit shelf.** In the Add panel (`app/shared/.../editor/KitShelf.kt`): a view filter (All, Side, Top-down), one
  scrolling row of category chips, and a 4-column grid of thumbnails. Tapping one calls `EditorState.addKitPiece`.
  The shelf tries the view centre and takes up to ten steps to find a clear spot, alternating right and left by the
  piece's width plus half a unit. At each spot, a piece overlapping solid ground is raised to rest on it before checking
  for tagged objects. Spikes, water and the flag count as obstacles because they have tags. Solid tiles (grass ground,
  dirt, brick, plank, wall, fence, pond), floors and backgrounds stay at the centre so ground laid after a hero lies
  under it and physics lifts the hero onto it. Paintable tiles snap to the brush's whole-unit grid, so painted rows join
  them without a step (`KitShelfGridTest`). Agents pass their own x and y.
  On desktop the side column splits the palette and the scene list 50/50.

### Evidence (C20)

| Test | Count | Covers |
|---|---|---|
| `PixelPngTest` (`core/editing`) | 4 | the PNG is accepted by `ProjectImages.check`, the same pixels give the same bytes, the CRC-32 check value is right, a wrong pixel count is rejected |
| `PixelPngDecodeTest` | 3 | the PNG decodes back to the same pixels: indexed with transparent, opaque and half-transparent pixels, more than 256 colours, and an image larger than one stored deflate block |
| `SpriteSheetTest` (`core/graphics`) | 3 | a sprite without sheet fields keeps its old state hash, the sheet fields round-trip through the codec, and a frame or row outside the sheet wraps |
| `SpriteSheetRulesTest` (`core/gameplay`) | 1 | a rule can write `sprite_frame` |
| `RuntimeCanvasRenderTest` (`render`) | 6 (3 new) | only the chosen cell is drawn, mirroring flips the cell, and Repeat tiles at the cell's pixel size with the last tile clipped |
| `PixelSheetTest` | 7 | every sheet is a well-formed grid, sheet IDs are unique, every sheet is a small valid PNG, character sheets follow the row conventions, recolouring changes only the swapped colours, animated frames are distinct, and pixels are laid out row-major with transparent dots |
| `KitContactSheetTest` | 1 | writes the contact sheet (`build/kit/contact-sheet.png`, copied to `docs/media`) |
| `PixelKitTest` | 13 | every piece has a unique ID, applies as one undo step and plays without rule problems; a second coin reuses the image; a coin brings a Score label, labels stack and sit inside the camera; one undo removes everything; the side hero lands, walks and jumps; the top-down hero walks four ways and stops at walls; a coin adds to Score; water is tagged `hazard` and the flag `goal`; spikes restart the scene; an unknown piece and a stale ID counter are refused plainly |
| `KitUiTest` (`app/shared`) | 6 | on a phone (412x915) and a desktop (1440x900): build a level from the shelf (ground, hero, coin, camera, Score label), play it and check the hero rests on the ground; the view filter hides top-down pieces; water placed after the hero steps clear of it; a hero placed after water and the flag lands on neither; ground placed after the hero goes at the centre and the hero stands on it after a second of Play |
| `OperationParityTest` | `add_kit_piece` case, sprite sheet case | `add_kit_piece` and all six sheet properties (Columns, Rows, Frame, Row, Mirror, Repeat as tiles) give the same result by hand and by the agent tool |

Android: [`tools/android-kit-smoke.py`](../tools/android-kit-smoke.py) adds grass, the Side-view hero and a coin from
the shelf with real taps, plays, jumps and walks right to the coin ([play](media/android-kit-play.png),
[score](media/android-kit-score.png)).

## Catalog and rule operations (C7a)

[`RuleBlockCatalog`](operation-catalog.md#rule-block-catalog-coregameplay-ruleblockcatalog) describes every block:
its name, help, parameters with limits and starting values, and examples. The builder's block dialog is generated
from it, and agents receive the same entries as tool parameters. `RuleOperations` adds, changes, moves, duplicates
and removes rules and blocks as one `SetRules` step each, for the Rules panel and agents alike.
`StandardEngine.operations` is the combined operation catalog. Rule numbers in the catalog start at 1.

## Evidence

`GameplayTest` (common, all core targets):

- **A coin-collect game authored as rules.** The player moves while `input:right` is held. Each coin that touches the
  player adds a point to the object tagged `score`, updates its label to `Score: n`, and removes itself. After 12
  ticks the score is 2, the label reads `Score: 2`, and no coins remain.
- **Replay.** The same game restored from a mid-game checkpoint and fed the same input reaches the same state hash.
- **Tapping and passive income.** Taps inside a button earn coins; holding, pressing outside, and releasing do not.
  Income arrives once per 60 ticks. Exact totals are asserted.
- **Touching semantics:** meeting edges, self-exclusion, parent position and scale, shapeless objects, hidden shapes.
- **Random:** the same seed gives the same rolls in two worlds, rolls stay in range, the generator position survives a
  checkpoint, and an inverted range faults the rule.
- **Text and lookups:** `textOf` formatting, and `firstTagged` faulting with the missing tag's name.
- **Catalog:** the standard engine exposes these properties, functions, actions and components.

`RuleBlocksTest` (common, all core targets): every block round-trips; every block prepares against the standard
engine; non-block and re-identified handlers stay advanced and unchanged; block locations and descriptions (including
oversized IDs); a Score + collect game built only from blocks plays; text blocks update labels; timed conditions fire
on schedule.

## Not yet

- Blocks for sounds; rules with their own state. Copies start from the authored template, not its current state.
- Colors in rules and multiple tags per object. Solid objects and gravity come with C14b.
- A per-game random seed setting.

## Movement, physics and views (C21)

Add **Controls** to an object to move it with the keyboard or the on-screen arrows. Choose **Side view** for walking
and jumping, **Top-down** for four or eight directions, or **Isometric** to map the arrows to the diamond grid.
Set **Acceleration** to ease into movement and slow down when the input is released. Add a **Body** so walls can
stop it, and set **Gravity** to 0 for movement from above. Side-view bodies can **Wall jump** and climb objects
with **Climbable**.

- **Ladders.** Holding Up while overlapping a ladder grabs it; so does holding Down in the air. Standing at its foot
  or falling past it does not. A climber stays on while it overlaps the ladder, moving at its speed while Up or Down
  is held and staying still otherwise. It lets go when it jumps (Jump works from a ladder), lands on the ground, or
  leaves the ladder's box.
- **Wall jumps.** After a wall jump, Left and Right are ignored for 12 ticks (0.2 seconds), so the push away from
  the wall carries even while the player still holds toward it. The count is play state (`wallJumpTicks`), saved
  only while it runs.

**Friction** slows a body that has neither Controls nor Mover. **Only from above** lets the player jump through a
platform from below and land on top. Turn on **Can be pushed** on a Solid to let a body slide it until it meets
another solid. Give a side-view crate a Body so it falls after being pushed off the edge. Two bodies with Solid
stop each other.

Add **Mover** for **Patrol**, **Chase**, **Flee** or **Wander**. Patrols turn at their start and end points, at walls,
and optionally at the edge of a platform. Chase and Flee look for the first object with the chosen tag within range.
Wander chooses a direction from the world's seeded random stream. **Animate** chooses the sprite sheet's row,
frame and facing from its actual movement. In side view every row plays, the idle row too, and the frame count
starts again when the row changes; in top-down view a character that stands still shows frame 0.

Controls and Mover drive velocity before physics. Use the Move and Set speed blocks on objects whose movement
you want to drive from rules. When an object has both Controls and Mover, Controls drives it.

The Kit shelf ships these behaviors on its heroes, enemies, villager, ladder, plank and crate. Pieces with a falling
Body are Side-view pieces; the top-down shelf has its own **Top-down slime** (`slime-top`, patrols across without
gravity) and **Top-down crate** (`crate-top`, a pushable crate without gravity), and no Top-down or Any-view piece
carries a Body with gravity (`PixelKitTest` checks this). Neither the top-down hero nor the villager is Solid, so a
wandering villager can overlap the hero but never shoves it, and enemies reach the hero and restart the scene. Open **Forest Quest**
from **New game** to try top-down movement, movable crates, enemy patrols and a camera whose **View** puts lower
objects in front. You can change the camera to **Isometric 2.5D** and play again with the same level. Use isometric
Controls when you want the arrows to follow the screen axes. See [2D graphics](graphics-2d.md#camera-views-and-parallax-c21).

Collision boxes stay axis-aligned. Limits:

- no slopes: surfaces are flat;
- pushing is one level deep: a crate pushes no second crate;
- moving platforms carry bodies standing on them only when the body has gravity; a body with gravity 0 is never
  carried;
- a moving Solid body pushes a non-solid body out of itself, even into a wall; keep such a character non-solid (as the
  kit's villager is) so it cannot shove anyone;
- upright sprites are tapped at their foot in isometric view, and objects with a Distance below 1 are tapped where
  they would be without parallax ([2D graphics](graphics-2d.md#camera-views-and-parallax-c21));
- rotation still does not turn collision boxes.

### Evidence (C21)

- Common gameplay tests cover Controls (14: walking, jumping, four, eight and isometric directions, acceleration,
  the wall jump and its 12-tick push, jumping from a ladder's foot, falling past a ladder, climbing while holding Up
  and jumping off, climbing and stopping, no body, replay), physics upgrades (9), Mover (9), Animate (7, including the
  idle row playing in side view) and the same simulated run in three views (`ViewsGameplayTest`, 1).
- `PixelKitTest` adds 6 tests for C21 (19 in all): the side hero animates while walking, the top-down hero faces where
  it walks, a slime patrols without falling off its platform, the hero pushes a crate, no Top-down or Any-view piece
  has a falling Body, and a top-down room keeps its crate and slime in place for 2 seconds while the hero pushes the
  crate.
- `ViewsTest` (8) covers the pre-C21 transform and camera fingerprint, parallax and its children, the depth view's
  order, layers before depth, the isometric diamond, `toWorld` inverting `worldToScreen`, upright sprites on their foot
  point, and the camera's labels keeping their offset and size in isometric view, tapped where they are drawn.
- **ForestQuestTest** (4) wins by collecting all three coins and pushing the crate. A separate 30-second idle run
  stays in the forest with a score of zero. Fences beside the path stop a hero who goes round the crate, and an idle
  hero is never moved by the wandering villager in a minute. **MovementUiTest** (2) builds and plays a room on phone
  and desktop.
  **OperationParityTest** exercises the new components and settings through the inspector and the derived agent tools.
- On the API 36 emulator, `tools/android-movement-smoke.py` opens Forest Quest from the picker, plays it with touch
  controls, changes the camera view in the inspector, and builds a scene with the parallax Sky kit piece.
  [Depth view](media/android-forest-depth.png) · [Isometric view](media/android-forest-isometric.png) ·
  [Sky parallax](media/android-sky-parallax.png).

## Game feel: sound, effects and health (#134)

Bundle A of the [tools plan](design/2026-12-02-game-tools-proposal.md), approved by the owner on 2026-12-02.

### Sound effects maker

The **Play sound** block (Sound category) plays a sound made by SpawnKit's own synthesizer. Pick a starting sound,
then change it:

- **Sound.** Coin, Jump, Hit, Power-up, Explosion, Laser or Click.
- **Pitch.** From 12 semitones lower to 12 higher.
- **Length.** From 25% to 400% of the starting sound.
- **Crunch.** From 0 (clean) to 100 (rough, like an old console).
- **Variation.** 0 is the starting sound; any other number from 1 to 999 is a slightly different version, always the
  same for the same number.

In the block dialog, **Play** lets the creator hear the sound, and **New variation** picks a new variation number.

- **No audio files.** A sound is these five settings, stored in the rule. `SoundSynth` (in `player/playerKit`)
  renders them to 16-bit mono samples at 22,050 Hz, up to 3 seconds. It uses square, saw, triangle, sine and noise
  waves with a pitch slide, a jump in pitch, vibrato and an envelope. All of it is SpawnKit's own code, so it is
  Apache-2.0, and no sample pack is involved.
- **Platforms.** On the web, a WAV data URI plays in an `Audio` element; on Android, a static `AudioTrack`; on the
  desktop, Java Sound on a background thread; on iOS, `AVAudioEngine` with four player nodes, in the ambient category
  so it follows the silent switch. Without a sound device, or when a browser blocks sound, the game stays silent
  instead of failing. The JVM property `spawnkit.sound=off` silences the desktop player.
- **Hosts and tests.** `LocalSoundOutput` chooses the output. UI tests provide a recorder; `SilentSound` plays nothing.
- **Music.** Not yet, by the owner's choice: background music, a small step sequencer, comes later.

### Screen effects

| Block | What it does |
|---|---|
| Shake the camera | Moves the view by up to a tenth of a unit per strength point (1 to 10), fading out over the seconds. |
| Flash the screen | Covers the screen in a colour that fades out over the seconds. |
| Burst | Throws 1 to 50 small squares of a colour out from this object, falling under gravity for 0.6 seconds. |
| Blink | Hides this object every other 4 moments for the seconds. |

Effects never change the game: they are drawn over it by players (`PlayEffects`, kept per play session and advanced
once per tick), so a game plays out the same with or without them, and checkpoints do not include them. A burst
records where its object was when the rule ran, so a coin that bursts and removes itself in the same rule still
sparkles where it was.

### Health and hearts

- **Health** (`gameplay:health`): most hearts, hearts at the start, seconds of safety after a hit (default 1) and
  knockback (default 8).
- **Take damage** and **Heal** ask for a change to an object's hearts. After the rules of that moment, the engine
  applies it:
  - a hit takes the hearts, unless the object is still safe from the last hit;
  - it pushes a body up, and back against the way it was moving;
  - it makes the object safe, and blinking, for the safe time.

  Healing never goes past the most hearts. Hurting an object without Health does nothing, and the rule keeps running.
- **Was hurt** is true for one moment after a hit, for a hit sound or a shake.
- **Health is** compares the hearts with a value: Health is = 0 means no hearts left.
- **Hearts display** (`gameplay:hearts`): it shows the hearts of the first object with a tag by making its sprite as
  wide as that many hearts. With **Repeat** on, the sprite shows one heart picture per heart. With no hearts left, it
  is hidden.

Damage and healing are play state in the Health component (`damage`, `healing`, `safeTicks`, `hurt`), saved only
when set. The new components keep the saved-state fingerprint of worlds without them (`hashWhenEmpty = false`), and
the health step runs inside the movement system rather than as a new system, so existing checkpoints keep their
hashes (`PhysicsUpgradesTest.oldBodiesAndSolidsCaptureAsBefore`).

### The kit with game feel

- **Sounds on kit pieces.**
  - Coins, gems, stars, hearts and keys play a sound and burst as they are collected.
  - The flag plays a power-up.
  - The side-view hero plays a jump sound when it jumps from the ground.
  - Enemies, spikes and water play a hit before starting the scene over.
- **The Hearts piece** (Items) puts a three-heart display at the top right, inside the camera, and gives the scene's
  player Health. It adds two rules to the player: Was hurt plays the hit and shakes the camera, and Health is = 0
  starts the scene over. It also switches every enemy, spike and water piece already in the scene from starting over
  to taking a heart.
- **Pieces added later.** Hazards placed after the Hearts piece take a heart as well, a heart piece gives a heart
  back, and a hero added after it gets hearts.
- **Undo.** One undo takes back the display, the Health and the switched rules together.

### Requests from removed objects

Rules ask players for sounds, effects, copies, purchases and scene changes through effect requests kept with the
object's rules. `StandardEngine.takeRequests` now remembers the rules it saw on its last call for the same world. It
still delivers the requests of objects removed since then, such as a coin that plays a sound and removes itself in
the same moment. `playSession` watches each new world from its start.

### Evidence (#134)

- **`GameFeelTest` (8).** The new blocks round-trip and describe themselves. Sounds and bursts reach players without
  changing the game. Damage respects the safe time, healing stops at the most hearts, and hurting an object without
  health keeps the rule running. A hit knocks a body up and back, the hearts display follows the hearts, and limits
  are explained.
- **`KitHeartsTest` (6).** Collectibles sound and sparkle, and spikes without hearts still restart with a hit sound.
  Hearts switch existing and later hazards, and the heart piece heals. One undo takes it all back, a hero added
  after the hearts gets them, and in play a player on spikes loses one heart per hit, with three hit sounds in all,
  before the scene starts over.
- **`GameFeelPlayerTest` (5).** Every preset is audible, short and repeatable, and pitch, length, crunch and
  variation each change the sound. WAV files have a standard header. A collected coin's sound and burst reach the
  session. Shakes and flashes fade, and a hit player blinks half the time while safe.
- **`GameFeelUiTest` (2), phone and desktop.** The creator gives an object hearts, makes a Hit sound (hears it, then
  rolls a variation), adds a shake, and hears the game's sound in Play.
- **`OperationParityTest`.** Every new block and the Health component, by hand and through the agent tools.

## Building faster: tile brush, copy and paste, play from here (#135)

Bundle B of the [tools plan](design/2026-12-02-game-tools-proposal.md).

### Tile brush

In the Kit shelf's **Tiles** category, choose a mode:

- **Add** places a tile as before.
- **Paint**: tap a tile, such as Brick, Dirt, Grass ground, Water or Wall, then drag on the scene.
- **Erase**: drag over tiles to remove them.

A banner on the scene says what a drag does, with **Done** to go back to selecting and moving.

- **The grid.** A cell is one world unit: cell (i, j) covers x from i to i + 1 and y from j to j + 1, matching the
  builder's grid. A stroke collects every cell the finger passes, sampled every quarter unit so a quick drag leaves no
  gaps, and shows them until the finger lifts. A second finger cancels the stroke and pans or zooms as usual.
- **One undo step per stroke.** Lifting paints or erases the cells as one step.
- **Small levels.** Each unbroken stretch of a row becomes one object of repeating tiles, as wide as the stretch,
  with the piece's usual parts: a painted brick is solid, and painted spikes and water keep their rules. Cells
  already covered by the same tile are skipped.
- **Erasing.** It removes top-level objects of repeating tiles. A one-row run on the grid is split around the
  erased cells, and each part keeps its rules; anything else is removed whole.
- **Which pieces paint.** Only Tiles pieces drawn as repeating tiles can be painted (`KitPiece.paintable`). A crate
  cannot, because it is one pushable box.
- **Operations.** `PixelKit.paint` and `TileBrush.erase` build the steps. Agents use `paint_tiles` and `erase_tiles`,
  one row of cells per call.

### Copy and paste

- **Copy object** remembers the selected object. On the desktop that is Ctrl+C or the **More** menu; on a phone it
  is the object menu.
- **Paste object** (Ctrl+V) copies it, with everything inside it, its components and its rules, to the top level of
  the scene being edited, as one undo step. Pasting into the same scene moves the copy one unit right and down.
- **Duplicate** (Ctrl+D) still copies within a scene.
- **Agents** use `copy_to_scene`.

### Move an object to another scene

Select the object and choose **Move object to scene…** from the desktop **More** menu or the phone object menu.
Choose a destination. The builder opens that scene with the moved object selected. One **Undo** puts the object back.
The move takes the object, everything inside it, its components and its rules. A grouped object arrives at the top
level with its authored position and scale. If its rules use tags on objects in the original scene, check that the
destination has objects with the same tags. Agents use `move_object_to_scene`.

### Play from here and show boxes

- **Play from here** (in the same menus) asks for a tap on the scene. Play then starts with the first object tagged
  `player` at that spot. Only the play world moves; the game is not changed.
- **Boxes**, a toggle beside Stop while playing, outlines every object's box: the box touching and tapping use.
  `CanvasStyle.showBoxes` draws it; players pass `PlaySurface(showBoxes = true)`.

### Evidence (#135)

- `TileBrushTest` (8):
  - cells group into runs, and a stroke becomes one tiled object per run in one undo step;
  - painting over painted cells fills only the gaps, and spikes keep their rules;
  - only tiles paint;
  - erasing the middle splits a row and keeps its rules, and erasing empty cells is explained;
  - a painted floor holds a hero.
- `CopyToSceneTest` (3): an object arrives in another scene with its children and rules, pasting into the same
  scene moves the copy aside, and a removed object cannot be pasted.
- `BuildingFasterUiTest` (2, phone and desktop):
  - one drag paints a row of bricks, and erasing the middle and undoing work;
  - copy and paste reach a new scene;
  - Play from here starts the hero at the tap, and Boxes turns on while playing.
- `OperationParityTest`: `paint_tiles`, `erase_tiles` and `copy_to_scene`, by hand and through the agent tools.

## Story and progress: timers, dialogue, keys, doors and checkpoints (#136)

Bundle C of the [tools plan](design/2026-12-02-game-tools-proposal.md).

### Timers

- **After … seconds** (Time) is true once, that many whole seconds after the scene starts: tick `60 · N`.
- **Countdown** (`gameplay:countdown`) counts an object's number down by one every few seconds (**Every**, default 1)
  until it reaches 0. "Number is = 0" then tells that time is up. Its moments since the last step are play state,
  saved only when set. Like Health, it runs inside the movement system and is fingerprint-neutral for worlds without
  it.

### Dialogue

**Say** (Story) shows a box at the bottom of the game, with the speaker's name (up to 40 characters, or none for a
narrator) and the words (up to 200).

- **Waiting.** The game waits while a line shows. A tap anywhere, Jump, or Space closes it.
- **Several lines.** Lines asked for together show one after another, with up to 20 waiting.
- **Changing scene** clears any lines still waiting.
- **Where it appears.** The box is `DialogueLayer`: in exported players and in the builder's Play. It is announced
  politely to screen readers.

### Keys, doors and checkpoints

- **Save a checkpoint here** (Story) remembers where its object is. When the scene starts again ("Go to scene" to the
  same scene, as hazards and Health is = 0 do), the first object tagged `player` starts there. Going to another
  scene forgets the checkpoint.
- **Door** (kit Items): a solid door, with a new door picture. Touching it with at least one key takes a key, plays a
  sound, bursts and opens. It brings the Keys label when the scene has none, and a kit key adds to Keys.
- **Checkpoint** (kit Items): the flag picture. The first time the player touches it, it saves the checkpoint, plays
  a sound and bursts. A number on it remembers that it was reached.
- **Timer** (kit Items): "Time: 30" at the top centre, inside the camera, with a new hourglass picture beside it. It
  counts down and starts the scene again at 0.
- **The villager** now says "Hello! Lovely day for an adventure." when the player presses Jump beside it. Forest
  Quest's file was regenerated for this.

**Changed from the proposal.** Keys are the kit's existing Keys number rather than a separate inventory list: a key
adds to Keys and a door uses one. A general inventory with "has item" can come later if templates need more than
keys.

### Evidence (#136)

- `StoryTest` (4) covers:
  - the blocks round trip and their descriptions, with Game starts still itself;
  - After N seconds is true exactly once;
  - a countdown steps down to 0 and stops;
  - lines and checkpoints reach players.
- `KitStoryTest` (4) covers:
  - a key opens the door and is used up;
  - without a key, the door stops the hero;
  - the timer reaches "Time: 0" and starts the scene over;
  - the villager talks, and the checkpoint saves.
- `StoryPlayerTest` (2) covers:
  - lines show in turn while play waits, and Jump shows the next;
  - a restarted scene starts the player at the checkpoint.
- `StoryUiTest` (2, phone and desktop): a creator makes a sign that says two lines when the game starts, plays it,
  reads both while the game waits, taps them away, then adds the Timer piece.
- `OperationParityTest`: After seconds, Say, Save a checkpoint here and the Countdown component.

## Background music (#147)

The tools plan left music for a second step after sound effects: a tiny step sequencer.

### The Music component

- **Tracks.** A Music component holds a short song in three tracks of 16 steps each, played as eighth notes at its
  tempo (60 to 200 beats a minute):
  - **Melody** and **Bass:** `1` to `8` are the notes of the scale, low to high, and `.` is a rest.
  - **Drums:** `k` is a kick, `s` a snare, `h` a hi-hat, and `.` is silence.
- **Scale.** Bright (major), dark (minor) or calm (pentatonic).
- **Volume.** From 0 to 100. It changes the music only, not sound effects.
- **When it plays.** While an object with Music is in the scene being played, players loop its song
  (`StandardEngine.music`, `PlaySession.music`). The first such object wins. Going to a scene without music, or
  removing the object, stops it, so rules control music with blocks they already have.
- **Output only.** The component has no per-tick logic and does not change the saved-state fingerprint of worlds
  without it.

### Sound

- **Synth.** `SoundSynth.renderSong` renders one loop with SpawnKit's own synthesizer: a square-wave melody, a
  triangle bass, and drums made from a pitch-dropping sine and noise. A note that rings past the end continues at the
  start, so the loop has no seam.
- **Platforms.** `SoundOutput.music` loops the song:
  - desktop: a looping Java Sound `Clip`;
  - Android: a static `AudioTrack` with loop points;
  - iOS: an `AVAudioPlayerNode` buffer scheduled to loop;
  - web: a looping `Audio` element.

  The same song again keeps playing. Leaving Play stops it, and so does putting the app or tab away. It keeps playing
  while play waits for a dialogue line, an ad or a purchase.

### In the builder

- **The step grid.** The inspector shows a step grid: three tracks, eight steps to a line, so a step is big enough to
  tap on a phone. Tapping a step selects it; the choices below set it.
  - Each change is the `set_property` change agents make, with the same undo label.
  - **Listen** loops the song while the grid is shown.
  - The tracks as text are under advanced options.
- **Kit pieces.** **Music** (a cheerful song) and **Spooky music** (slow, minor). Each replaces the scene's other
  music in one undo step. They have no picture, so they are not seen in the game.
- **Assistant.** The advice explains the track format. The wizard asks for the music piece that suits the mood.

### Evidence (#147)

- `MusicTest` (5): track parsing, the scene's song, kit pieces replacing music in one undo (and only taking Music off
  objects that are more than music), and the descriptor.
- `MusicPlayerTest` (4): loop length follows the tempo, rendering repeats, silence stays silent, and the session's song
  changes with the scene.
- `MusicUiTest` (2, phone and desktop): a creator adds the Music piece, sets a melody step and a drum step, undoes
  one and listens.
- `OperationParityTest`: adding the Music component, and a melody step by hand and by agent tool.

## Can it be finished? (#9)

`Reachability.check` (core/gameplay) plays a scene headlessly in the real engine and searches for inputs that make a
rule take the player to another scene: a flag, an open door, a collected set of coins.

- **The search.** Short moves: walk, jump while walking, jump in place, climb and wait.
  - The world is saved after each move, and every move is tried again from the most promising new place first: the one
    farthest to the right.
  - Only the keys the scene reads are tried (`InputUse`).
  - Places differ by the player's half-unit cell, whether it stands, how many objects remain, and where solids are.
    Collecting a coin, a lift moving or a crate being pushed each make a new place.
  - A move that starts the scene over ends that branch.
- **The answer.** It names the scene the player reaches, so a way out that only leads to a losing scene shows as one.
  Otherwise it says how far right the player stood. Moves have fixed lengths, so "no way found" is not proof that
  there is none.
- **Who uses it.** It is one capability for hands and agents (ADR-0009):
  - **Creators:** the **Can it be finished?** action in the Scene tools runs the search off the main thread and shows
    the answer.
  - **AI:** `check_game` adds the same sentence for every scene with a player. The Game Architect is told to fix levels
    it cannot finish, and to check that the way out leads to the next level.
- **Evidence.**
  - `ReachabilityTest`: a jumpable gap, a gap too wide, a ledge that needs a ladder, a scene without a player.
  - `PresetReachabilityTest`: every keyboard level of Coin Dash, Maze Run, Pixel Peaks, Sky Hopper and Forest Quest
    leads to its next scene, in 0.03 to 1.2 s each on a desktop JVM. NPC Dodge's quickest way out is being caught, and
    the answer says so.
  - `FinishableUiTest`: the Scene tools' answer on a phone equals `check_game`'s.

