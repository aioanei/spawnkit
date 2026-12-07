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
SPAWNKIT_WRITE_PRESETS=1 ./kotlin test -m shared -p jvm --include-classes "*PresetRecipesTest*"
```

A preset can also be opened in the builder, changed and saved over its file; then update its recipe the same way so
the check passes again. Older files keep loading through the project format's migrations.
