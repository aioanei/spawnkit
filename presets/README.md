# Preset games

Each folder holds one preset game offered in **Project → New game** (C10). `project.json` is a normal SpawnKit
project file, the same format the builder saves, embedded into the app by `core/presets` as `EmbeddedPresets`.

| Folder | Game |
|---|---|
| `coin-dash` | Coin Dash: move and collect every coin |
| `tap-targets` | Tap Targets: tap the moving targets before time runs out |
| `maze-run` | Maze Run: reach the exit without touching a wall |
| `aura-farmer` | Aura Farmer: tap the Aura Toaster fast enough to farm 50 aura in 15 seconds |
| `npc-dodge` | NPC Dodge: survive 20 seconds while NPCs ricochet around |
| `sky-hopper` | Sky Hopper (complete game, C17): a platformer with three levels, physics, enemies and camera follow |
| `star-defender` | Star Defender (complete game, C17): shoot spawned invaders across three waves; buy lives in the shop |
| `toaster-tycoon` | Toaster Tycoon (complete game, C17): tap, buy upgrades, unlock the Bakery, reach 5000 toast in 3 minutes |
| `forest-quest` | Forest Quest (C21): collect three coins, push a crate, and reach a flag in a top-down forest |
| `pixel-peaks` | Pixel Peaks (complete game, good_ideas #10): two pixel-art levels built only from Kit pieces: hearts, a key and a door, a checkpoint, slimes, a bat, water, dialogue, a kept score and a test-purchase shop |
| `haunted-manor` | Haunted Manor (complete game, good_ideas #3): a top-down escape through the Hall, the Library and the Cellar: keys and doors, chasing ghosts, a checkpoint and the cellar clock |
| `gem-mine` | Gem Mine (complete game, good_ideas #3): a side-view dig: a ladder up a cliff, a crate to push against a wall, spikes, water, a plank, bats, a tall key door and the treasure chest |
| `village-errands` | Village Errands (complete game, good_ideas #3): give lost keys back to villagers, who tell you what they lost and thank you, on the Farm, at the Market and in the Festival square against the clock |
| `slime-stampede` | Slime Stampede (complete game, good_ideas #3): grab every star on a ranch while a herd of slimes stampedes along lanes, three waves, each bigger and faster |

The four good_ideas #3 games share one shape (`KitGames.kt`): hearts in every level and Lives kept across levels.
Running out of hearts, falling or a clock reaching 0 costs a life and starts the level again at its checkpoint; with
no lives left the game goes to Game over. Their endings show the kept score and start the next run fresh, and their
shops sell an extra life as a test purchase or for 30 score. `KitGamesTest` plays each one to its win scene and loses it.

Every scene of every preset has background music (#147): the Music kit piece (Spooky music for Star Defender), with a
tempo and scale that suit the game; NPC Dodge plays it fast in a minor scale. The same song in every scene carries on across scene changes.

Every preset's title screen has a How it works button. It opens a scene that explains the rules and suggests one
change to try. `GamePresets` lists the blocks and gameplay features each example teaches, and a test checks that
the examples use them.

The files were made with the builder's own calls (object presets, catalog operations, rule operations and "Add
title screen") in `app/shared/test@jvm/dev/spawnkit/app/presets/PresetRecipes.kt`. The recipe test checks that every
file still matches its recipe. To rewrite the files after changing a recipe, run the test with
`SPAWNKIT_WRITE_PRESETS=1`:

```sh
SPAWNKIT_WRITE_PRESETS=1 ./gradlew :app:shared:jvmTest --tests "*PresetRecipesTest*"
```

A preset can also be opened in the builder, changed and saved over its file; then update its recipe the same way so
the check passes again. Older files keep loading through the project format's migrations.
