# Four more complete games (good_ideas #3)

**Status:** approved by the owner on 2026-12-07 ("start building them").

## Why

The owner wants more complete games: as New game templates and as games for the Arcade. They should be real games
that play for several minutes, not single-feature demos, so creators and players see what SpawnKit makes.

## What "complete" means here

The bar Pixel Peaks and Sky Hopper set (C17). Each game has:

- a full title screen (Play, Levels, Shop, How it works);
- three levels that get harder, each adding a twist, and a finale;
- hearts in every level, Lives and Score kept across levels, checkpoints where a level is long, a win scene and a
  Game over scene (endings reset the run);
- a shop with test purchases, test ads and music in every scene;
- a bot test that plays from the title to the win scene, plus one that loses.

## The games

| Game | View | Levels | Finale |
|---|---|---|---|
| Haunted Manor | top-down | Hall (one ghost, one key and door) → Library (two ghosts, two doors, a checkpoint) → Cellar (a countdown) | the chest in the cellar |
| Gem Mine | side | Shaft (a ladder up a cliff) → Caverns (push a crate to climb a wall, spikes, a key door) → Flooded mine (water, planks, bats) | the treasure chest |
| Village Errands | top-down | Farm (2 lost keys back to villagers, left to right) → Market (3) → Festival square (4, against the clock) | the festival |
| Slime Stampede | arena | three waves on a fenced ranch: grab every star while a herd of slimes stampedes along lanes, bigger and faster each wave | the last star of wave 3 |

## Approaches considered

1. **Recipes through the builder's own operations (chosen).** Each game is a function in `PresetRecipes.kt` that
   drives `EditorState` with catalog operations, kit pieces and rule operations, and its `project.json` is generated
   from it. Everything stays editable in the builder and operable by the assistant (ADR-0009), and the recipe test
   keeps the files honest.
2. Hand-written `project.json` files. Rejected: AGENTS.md requires presets made with the builder's operations, and the
   recipe test would fail.
3. A new "game generator" engine feature. Rejected: no new capability is needed; the Kit and rule blocks already cover
   every mechanic, and a generator would be a predefined-game path the architecture rules out.

## Decisions

- Kit pieces first: heroes, ghosts, slimes, bats, villagers, keys, doors, checkpoints, timers, hearts, ladders,
  crates, planks, water and spikes. Layout constants live beside the recipe so bots read the same numbers.
- Lives are a kept number. Running out of hearts, or falling, costs a life and restarts the level at its checkpoint;
  no lives left goes to Game over. (Kit hearts belong to one level; Lives carry across.)
- The Cellar's timer and the Festival's clock cost a life at 0 instead of only restarting.
- Arcade: publishing to the live Arcade is outward-facing and waits for the owner's go-ahead.
- Merge timing: the contest tag is due today; the branch is not merged until the owner says whether it belongs in the
  contest build.

## Found while building

- The AI's `check_game` runs the reachability search (#9) on every scene. It tells places apart by the player's cell and
  how many objects remain, so spawning that never stops, or a handover that changes nothing countable, keeps it from
  finishing. Slime Stampede therefore uses a fixed herd on lanes instead of endless spawning, and villagers leave after
  saying thank you. Levels run left to right where they can, since the search tries the rightmost places first.
- Village villagers say what they lost when first met, instead of on Jump: no key to learn, and the search skips
  pointless jump moves in a top-down game.

## Left to the builder

Exact coordinates, speeds and texts, tuned until the bots finish every game and the phone-width text check passes.
