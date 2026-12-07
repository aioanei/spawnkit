package dev.spawnkit.presets

import dev.spawnkit.editing.Project
import dev.spawnkit.editing.ProjectCodec

/**
 * A ready-made game offered by Project → New game (C10). Each is a normal project file in `presets/<id>/`, made with
 * the builder's own operations, so creators can change everything in it.
 */
public class GamePreset(
    /** Folder name under `presets/`. */
    public val id: String,
    /** Game name, the same as the project's name. */
    public val name: String,
    /** One line that tells creators what the game is. */
    public val pitch: String,
    /** Features the preset shows how to use, by their names in the builder. */
    public val teaches: List<String>,
    /**
     * Whether this is a complete game (C17): a full home screen, levels or areas, kept values, a shop with test
     * purchases, test ads, and win and lose scenes. Others are starters that show a few blocks.
     */
    public val complete: Boolean = false,
) {
    /** A fresh copy of the preset's project. Throws [IllegalArgumentException] when the embedded file cannot be read. */
    public fun project(): Project =
        ProjectCodec.decode(EmbeddedPresets.all[id] ?: throw IllegalArgumentException("Preset '$id' is missing"))
}

/** The preset games, in the order the New game picker lists them: within each group, the most striking first. */
public object GamePresets {
    /** Every preset. */
    public val all: List<GamePreset> =
        listOf(
            GamePreset(
                "coin-dash",
                "Coin Dash",
                "Move with the arrows and collect every coin.",
                listOf("Holding a key", "Touching", "Add to a number", "Count of objects", "Go to scene", "Music"),
            ),
            GamePreset(
                "tap-targets",
                "Tap Targets",
                "Tap the moving targets before time runs out.",
                listOf("Tapped", "Every … seconds", "Number is", "Set a number", "Go to scene"),
            ),
            GamePreset(
                "maze-run",
                "Maze Run",
                "Find the exit without touching a wall.",
                listOf("Holding a key", "Touching", "Go to scene"),
            ),
            GamePreset(
                "aura-farmer",
                "Aura Farmer",
                "Tap the Aura Toaster fast enough to farm 50 aura in time.",
                listOf("Tapped", "Add to a number", "Show a number", "Number is", "Every … seconds", "Go to scene"),
            ),
            GamePreset(
                "npc-dodge",
                "NPC Dodge",
                "Survive 20 seconds while NPCs ricochet around you.",
                listOf("Holding a key", "Touching", "Number is", "Set a number", "Every … seconds", "Go to scene"),
            ),
            GamePreset(
                "haunted-manor",
                "Haunted Manor",
                "Escape three haunted rooms: find keys, open doors and dodge ghosts before the cellar clock runs out.",
                listOf(
                    "Controls",
                    "Mover",
                    "Animate",
                    "Touching",
                    "Take damage",
                    "Save a checkpoint here",
                    "Say",
                    "Test purchase",
                    "Music",
                ),
                complete = true,
            ),
            GamePreset(
                "village-errands",
                "Village Errands",
                "Find the villagers' lost keys and walk them back, from the Farm to the Festival square.",
                listOf(
                    "Controls",
                    "Animate",
                    "Say",
                    "Touching",
                    "Number is",
                    "Add to a number",
                    "Test purchase",
                    "Music",
                ),
                complete = true,
            ),
            GamePreset(
                "slime-stampede",
                "Slime Stampede",
                "Grab every star on the ranch while slimes stampede across it, in three ever faster waves.",
                listOf("Controls", "Mover", "Animate", "Count of objects", "Take damage", "Test purchase", "Music"),
                complete = true,
            ),
            GamePreset(
                "pixel-peaks",
                "Pixel Peaks",
                "Two pixel-art levels: hearts, a key and a door, a checkpoint, slimes, a bat and water. Every piece came from the Kit.",
                listOf(
                    "Controls",
                    "Animate",
                    "Mover",
                    "Touching",
                    "Take damage",
                    "Save a checkpoint here",
                    "Say",
                    "Test purchase",
                    "Music",
                ),
                complete = true,
            ),
            GamePreset(
                "gem-mine",
                "Gem Mine",
                "Climb a ladder, push a crate, jump the water and dodge bats to reach the treasure in three mines.",
                listOf("Controls", "Animate", "Mover", "Touching", "Take damage", "Save a checkpoint here", "Test purchase", "Music"),
                complete = true,
            ),
            GamePreset(
                "sky-hopper",
                "Sky Hopper",
                "Hop across three levels wider than the screen; buy a Super jump in the shop.",
                listOf("Holding a key", "Pressing a key", "Jump", "Touching", "Leaves the play area", "Test purchase", "Go to scene"),
                complete = true,
            ),
            GamePreset(
                "star-defender",
                "Star Defender",
                "Shoot the invaders across three waves; buy extra lives in the shop.",
                listOf(
                    "Holding a key",
                    "Pressing a key",
                    "Spawn a copy",
                    "Touching",
                    "Leaves the play area",
                    "Test purchase",
                    "Go to scene",
                    "Music",
                ),
                complete = true,
            ),
            GamePreset(
                "toaster-tycoon",
                "Toaster Tycoon",
                "Toast, buy upgrades, unlock the Bakery and build a toast empire before the shift ends.",
                listOf(
                    "Tapped",
                    "Every … seconds",
                    "Add one number to another",
                    "Add to a number",
                    "Number is",
                    "Test purchase",
                    "Game starts",
                    "Go to scene",
                ),
                complete = true,
            ),
            GamePreset(
                "forest-quest",
                "Forest Quest",
                "Collect three coins, push a crate out of the way, and reach the flag in a top-down forest.",
                listOf("Controls", "Mover", "Animate", "Camera view", "Pushable crate"),
            ),
        )
}
