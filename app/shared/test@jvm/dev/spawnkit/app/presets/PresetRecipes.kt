package dev.spawnkit.app.presets

import dev.spawnkit.app.editor.DefaultPresets
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.app.editor.TitleLayout
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.Project
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Comparison
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.Direction
import dev.spawnkit.gameplay.Music
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleItem
import dev.spawnkit.gameplay.RuleOperations
import dev.spawnkit.gameplay.SoundEffect
import dev.spawnkit.gameplay.SoundPreset
import dev.spawnkit.gameplay.SpawnPlace
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.gameplay.Target

/**
 * How the preset games in `presets/` were made (C10). Every step is a call the builder's own controls make: object
 * presets from the palette, catalog operations for the inspector and scene list, rule operations for the rule editor
 * and "Add title screen". `PresetRecipesTest` checks the files against these recipes and rewrites them on request.
 */
internal object PresetRecipes {
    /** Recipes by preset folder, in picker order. */
    val all: Map<String, () -> Project> =
        linkedMapOf(
            "coin-dash" to { withMusic(coinDash(), "music") },
            "tap-targets" to { withMusic(tapTargets(), "music", "tempo" to 140L) },
            "maze-run" to { withMusic(mazeRun(), "music", "scale" to Music.PENTATONIC, "tempo" to 100L) },
            "aura-farmer" to { withMusic(auraFarmer(), "music", "tempo" to 130L) },
            "npc-dodge" to { withMusic(npcDodge(), "music", "scale" to Music.MINOR, "tempo" to 150L) },
            "haunted-manor" to { withMusic(KitGames.hauntedManor(), "music-spooky", "tempo" to 96L) },
            "village-errands" to { withMusic(KitGames.villageErrands(), "music", "scale" to Music.PENTATONIC, "tempo" to 112L) },
            "slime-stampede" to { withMusic(KitGames.slimeStampede(), "music", "tempo" to 150L) },
            "pixel-peaks" to { withMusic(pixelPeaks(), "music", "scale" to Music.PENTATONIC, "tempo" to 120L) },
            "gem-mine" to { withMusic(KitGames.gemMine(), "music", "scale" to Music.MINOR, "tempo" to 124L) },
            "sky-hopper" to { withMusic(skyHopper(), "music", "scale" to Music.PENTATONIC, "tempo" to 130L) },
            "star-defender" to { withMusic(starDefender(), "music-spooky", "tempo" to 110L) },
            "toaster-tycoon" to { withMusic(toasterTycoon(), "music", "tempo" to 110L) },
            "forest-quest" to { withMusic(forestQuest(), "music", "scale" to Music.PENTATONIC, "tempo" to 100L) },
        )

    /**
     * [project] with background music (#147), as a creator adds it: the [piece] kit piece in every scene, so one song
     * carries on across scenes without starting over, then [changes] to its Music properties.
     */
    private fun withMusic(
        project: Project,
        piece: String,
        vararg changes: Pair<String, Any>,
    ): Project {
        val state = EditorState().apply { loadProject(project) }

        fun ok(result: OperationResult) = result as? OperationResult.Applied ?: error((result as OperationResult.Rejected).message)
        for (scene in project.scenes) {
            state.selectScene(scene.id)
            val added = ok(state.applyCatalog("add_kit_piece", mapOf("scene" to scene.id, "piece" to piece, "x" to 0.0, "y" to 0.0)))
            val music = added.createdIds.first()
            for ((property, value) in changes) {
                ok(
                    state.applyCatalog(
                        "set_property",
                        mapOf(
                            "scene" to scene.id,
                            "object" to music,
                            "component" to "gameplay:music",
                            "property" to property,
                            "value" to value,
                        ),
                    ),
                )
            }
        }
        return state.project
    }

    fun forestQuest(): Project =
        Recipe("Forest Quest").run {
            renameScene("Forest")
            val forest = sceneId
            val win = endScene("Win", "You found the way!", "Three coins and a clear path.", "Play again", forest, 0xFF124B36)
            open(forest)
            kit("grass-floor", 0.0, 0.0)
            val path = kit("path", 0.0, 2.0)
            set(path, "graphics:sprite", "width", 8.0)
            set(path, "graphics:sprite", "height", 1.0)
            for (x in listOf(-4.5, 4.5)) {
                set(kit("wall", x, 0.0), "graphics:sprite", "height", 9.0)
            }
            for (y in listOf(-4.5, 4.5)) {
                set(kit("fence", 0.0, y), "graphics:sprite", "width", 10.0)
            }
            kit("house", -3.0, -2.7)
            kit("tree", -1.6, -2.2)
            kit("tree", 1.2, -2.8)
            kit("tree", 3.4, -0.8)
            kit("flowers", -3.7, 0.7)
            kit("flowers", 2.2, 0.3)
            kit("hero-top", -3.5, 2.0)
            val camera =
                state.scene.objects
                    .single { it.component("graphics:camera") != null }
                    .id
            set(camera, "graphics:camera", "view", "depth")
            set(camera, "graphics:camera", "zoom", 0.8)
            kit("villager", -3.0, -0.9)
            for ((x, y) in listOf(-1.5 to -0.5, 0.0 to -3.5)) {
                val slime = kit("slime-top", x, y)
                set(slime, "gameplay:mover", "distance", 1.2)
                set(slime, "gameplay:mover", "speed", 1.6)
            }
            kit("ghost", 3.0, -3.4)
            listOf(-2.2, -0.8, 0.5).forEach { x -> kit("coin", x, 2.0) }
            kit("crate-top", 1.5, 2.0)
            // Fences line the path from the crate to the flag, so the crate truly blocks the way.
            for (y in listOf(1.0, 3.0)) {
                set(kit("fence", 2.5, y), "graphics:sprite", "width", 3.0)
            }
            val flag = kit("flag", 3.2, 2.0)
            ok(
                state.applyCatalog(
                    "remove_rule",
                    mapOf("scene" to sceneId, "object" to flag, "rule" to 1L),
                ),
            )
            rule(
                flag,
                Rule(
                    Condition.Touching("player"),
                    alsoIf = listOf(Condition.NumberIs(Target.Tagged("score"), Comparison.AtLeast, 3)),
                    actions = listOf(Action.GoToScene(win)),
                ),
            )
            titleScreen(
                0xFF124B36,
                "Collect three coins and reach the flag.",
                listOf(
                    "Controls move the hero.",
                    "Animate chooses the sprite.",
                    "Mover directs the creatures.",
                    "Push the crate along the path.",
                    "Three coins unlock the flag.",
                ),
                listOf("Try this: change the camera", "view to Isometric 2.5D."),
            )
        }

    /**
     * Pixel Peaks (good_ideas #10): a two-level platformer made only of kit pieces, to show what the kit does together.
     * The Meadow has gaps, a plank with a gem, a patrolling slime, a checkpoint, spikes and a key that opens the door
     * before the flag; the Night has water in its gaps, a bat, stars and a chest. The hero has three hearts in both
     * levels, the score is kept across them, and the shop sells score with a test purchase.
     */
    fun pixelPeaks(): Project =
        Recipe("Pixel Peaks").run {
            renameScene("Meadow")
            val meadow = sceneId
            val night = addScene("Night")
            completeTitle(
                0xFF37474F,
                "Run, jump, find the key, reach the flag.",
                listOf(
                    "Left and Right walk; Jump jumps.",
                    "Every piece came from the Kit.",
                    "Three hearts: a slime, spikes",
                    "or water take one each.",
                    "The key opens the door.",
                    "The checkpoint saves your place.",
                    "Falling starts the level over.",
                ),
                listOf("Try this: paint more ground", "with the tile brush."),
            )
            val title =
                state.project.scenes
                    .first()
                    .id
            val win = endScene("Summit", "Summit reached!", "Both peaks climbed.", "Play again", title, 0xFF263238)

            open(meadow)
            // Raised so the hills stand just behind the ground rather than below it.
            kit("sky", PEAKS_MIDDLE, -2.0)
            for ((left, right) in MEADOW_GROUND) {
                val ground = kit("grass-ground", (left + right) / 2, PEAKS_GROUND_Y)
                set(ground, "graphics:sprite", "width", right - left)
                // Earth under the grass, so the ground reads as land and the gaps as pits.
                val earth = kit("dirt", (left + right) / 2, PEAKS_EARTH_Y)
                set(earth, "graphics:sprite", "width", right - left)
                set(earth, "graphics:sprite", "height", PEAKS_EARTH)
            }
            val hero = kit("hero-side", PEAKS_START, PEAKS_STAND_Y)
            kit("hearts", 0.0, 0.0)
            rule(hero, Rule(Condition.GameStarts, actions = listOf(Action.Say("Pip", "The key opens the door. Off we go!"))))
            listOf(0.0, 1.5, 3.0, 10.0).forEach { kit("coin", it, PEAKS_ITEM_Y) }
            keepScore()
            kit("checkpoint", 9.0, PEAKS_STAND_Y)
            kit("plank", 12.5, -0.6)
            kit("gem", 12.5, -1.6)
            kit("slime", 14.0, PEAKS_STAND_Y)
            kit("key", 20.5, PEAKS_ITEM_Y)
            kit("spikes", MEADOW_SPIKES, PEAKS_STAND_Y)
            kit("coin", 25.0, PEAKS_ITEM_Y)
            kit("door", 26.5, PEAKS_STAND_Y)
            goal(kit("flag", 28.0, PEAKS_STAND_Y), night)

            open(night)
            kit("night", PEAKS_MIDDLE, 0.0)
            for ((left, right) in NIGHT_GROUND) {
                // Brick columns as deep as the Meadow's earth, with their top where the grass is.
                val ground = kit("brick", (left + right) / 2, PEAKS_GROUND_Y + PEAKS_EARTH / 2)
                set(ground, "graphics:sprite", "width", right - left)
                set(ground, "graphics:sprite", "height", 1.0 + PEAKS_EARTH)
            }
            for ((left, right) in NIGHT_GROUND.zipWithNext { a, b -> a.second to b.first }) {
                val water = kit("water", (left + right) / 2, PEAKS_GROUND_Y + 0.5)
                set(water, "graphics:sprite", "width", right - left)
            }
            kit("hero-side", PEAKS_START, PEAKS_STAND_Y)
            kit("hearts", 0.0, 0.0)
            listOf(2.0, 9.0, 11.0, 13.0, 20.0, 22.0).forEach { kit("star", it, PEAKS_ITEM_Y) }
            keepScore()
            set(kit("bat", 12.0, -2.5), "gameplay:mover", "range", 3.0)
            kit("spikes", NIGHT_SPIKES, PEAKS_STAND_Y)
            goal(kit("flag", 27.0, PEAKS_STAND_Y), win)
            kit("chest", 28.5, PEAKS_STAND_Y)

            open(
                state.project.scenes
                    .single { it.name == "Shop" }
                    .id,
            )
            kept("Score", "score", 0.0, -1.6, "Score: ", 0, 0.5, true)
            val pack = box("Star pack", 0.0, 0.6, 4.4, 1.0, 0xFF5E35B1, tag = "star-pack")
            label("Star pack label", 0.0, 0.6, "Star pack +10: $0.49", 0.42)
            rule(pack, Rule(Condition.Tapped, actions = listOf(Action.TestPurchase("Star pack", 49, Target.Tagged("score"), 10))))
            set(named("Shop text"), "graphics:text", "text", "Test purchases: no money is charged.")
            set(named("Shop text"), "graphics:text", "size", 0.45)
            set(named("Shop hint"), "graphics:text", "text", "Your score is kept between levels.")

            open(win)
            kept("Score", "score", 0.0, 0.8, "Score: ", 0, 0.5, true)
            open(title)
            state.editor.saveSnapshot()
        }

    /** Pixel Peaks' ground stretches in the Meadow, as left and right edges; the hero jumps the gaps between them. */
    val MEADOW_GROUND = listOf(-5.0 to 6.0, 8.0 to 16.0, 18.0 to 29.0)

    /** Pixel Peaks' brick stretches at Night; water fills the gaps. */
    val NIGHT_GROUND = listOf(-5.0 to 5.0, 7.0 to 15.0, 17.0 to 29.0)

    /** Where the spikes stand in each Pixel Peaks level. */
    const val MEADOW_SPIKES = 23.0

    /** Where the spikes stand at Night. */
    const val NIGHT_SPIKES = 24.5

    /** Centre height of Pixel Peaks' ground, which is one unit tall: its top is at y 1. */
    private const val PEAKS_GROUND_Y = 1.5

    /** How deep the earth (Meadow) and bricks (Night) go under the ground's top row. */
    private const val PEAKS_EARTH = 3.0

    /** Centre height of the earth under the Meadow's grass. */
    private const val PEAKS_EARTH_Y = PEAKS_GROUND_Y + 0.5 + PEAKS_EARTH / 2

    /** Centre height of a one-unit piece standing on the ground. */
    private const val PEAKS_STAND_Y = 0.5

    /** Centre height of pickups, a little above the ground. */
    private const val PEAKS_ITEM_Y = 0.4

    /** Where the hero starts in both levels. */
    private const val PEAKS_START = -2.0

    /** Centre of the backdrops, so they cover the whole level. */
    private const val PEAKS_MIDDLE = 12.0

    private val keyMoves =
        listOf(
            StandardActions.LEFT to Direction.Left,
            StandardActions.RIGHT to Direction.Right,
            StandardActions.UP to Direction.Up,
            StandardActions.DOWN to Direction.Down,
        )

    fun coinDash(): Project =
        Recipe("Coin Dash").run {
            renameScene("Level")
            val level = sceneId
            box("Grass", 0.0, 0.0, 8.6, 7.6, 0xFF2E7D32, layer = -1)
            box("Left edge", -4.45, 0.0, 0.3, 8.2, 0xFF5D4037, tag = "edge-left")
            box("Right edge", 4.45, 0.0, 0.3, 8.2, 0xFF5D4037, tag = "edge-right")
            box("Top edge", 0.0, -3.95, 9.2, 0.3, 0xFF5D4037, tag = "edge-top")
            box("Bottom edge", 0.0, 3.95, 9.2, 0.3, 0xFF5D4037, tag = "edge-bottom")
            val score = place("Score", "Coins", -2.6, -3.3)
            set(score, "graphics:text", "text", "Coins: 0")
            set(score, "graphics:text", "size", 0.6)

            val player = place("Player", "Player", -3.0, 0.0)
            keyMoves.forEach { (key, direction) ->
                rule(player, Rule(Condition.KeyHeld(key), actions = listOf(Action.Move(direction, 4.0))))
            }
            // Edges push back as hard as the arrows push, so the player stops at the edge of the field.
            listOf(
                "edge-left" to Direction.Right,
                "edge-right" to Direction.Left,
                "edge-top" to Direction.Down,
                "edge-bottom" to Direction.Up,
            ).forEach { (edge, back) -> rule(player, Rule(Condition.Touching(edge), actions = listOf(Action.Move(back, 4.0)))) }

            val coin = place("Coin", "Coin", -1.0, -2.0)
            rule(
                coin,
                Rule(
                    Condition.Touching("player"),
                    actions =
                        listOf(
                            Action.ChangeNumber(Target.Tagged("score"), 1),
                            Action.ShowNumber(Target.Tagged("score"), "Coins: "),
                            Action.RemoveSelf,
                        ),
                ),
            )
            listOf(1.5 to -2.5, 3.0 to -0.5, 2.0 to 2.0, -0.5 to 2.5, 0.5 to 0.0, -2.5 to 2.6).forEach { (x, y) -> duplicateAt(coin, x, y) }

            val win = endScene("You win", "You win!", "Every coin collected.", "Play again", level, 0xFF1B5E20)
            open(level)
            rule(score, Rule(Condition.CountIs("coin", Comparison.Equal, 0), actions = listOf(Action.GoToScene(win))))
            titleScreen(
                0xFF1B5E20,
                "Arrow keys or the on-screen arrows move you.",
                listOf(
                    "Arrow keys move the Player.",
                    "Edges push the Player back.",
                    "A Coin touching the Player",
                    "adds 1 to Coins, then goes.",
                    "When no coin is left,",
                    "Coins goes to scene You win.",
                ),
                listOf("Try this: select Player, open", "Rules and make Move speed 6."),
            )
        }

    fun tapTargets(): Project =
        Recipe("Tap Targets").run {
            renameScene("Play")
            val play = sceneId
            box("Sky", 0.0, 0.0, 8.6, 7.6, 0xFF283593, layer = -1)
            box("Left wall", -4.45, 0.0, 0.3, 7.6, 0xFF7986CB, tag = "wall-left")
            box("Right wall", 4.45, 0.0, 0.3, 7.6, 0xFF7986CB, tag = "wall-right")
            val score = place("Score", "Score", -2.4, -3.3)
            set(score, "graphics:text", "size", 0.6)
            val timer = place("Score", "Timer", 2.4, -3.3)
            set(timer, "gameplay:tag", "tag", "timer")
            set(timer, "gameplay:number", "number", COUNTDOWN)
            set(timer, "graphics:text", "text", "Time: $COUNTDOWN")
            set(timer, "graphics:text", "size", 0.6)
            rule(
                timer,
                Rule(
                    Condition.EverySeconds(1),
                    actions = listOf(Action.ChangeNumber(Target.Self, -1), Action.ShowNumber(Target.Self, "Time: ")),
                ),
            )

            val slow = target("Target", -3.0, -2.3, 2.5, 0xFFE53935)
            val fast = target("Fast target", 2.0, -1.4, 4.0, 0xFFFF9800)
            listOf(1.0 to -0.5, -2.0 to 1.3).forEach { (x, y) -> duplicateAt(slow, x, y, direction = 1) }
            listOf(-1.0 to 0.4, 3.0 to 2.2).forEach { (x, y) -> duplicateAt(fast, x, y, direction = 1) }

            val win = endScene("You win", "You win!", "Every target hit in time.", "Play again", play, 0xFF1B5E20)
            val timesUp = endScene("Time's up", "Time's up!", "Try to hit them all faster.", "Try again", play, 0xFFB71C1C)
            open(play)
            rule(timer, Rule(Condition.NumberIs(Target.Self, Comparison.AtMost, 0), actions = listOf(Action.GoToScene(timesUp))))
            rule(score, Rule(Condition.CountIs("target", Comparison.Equal, 0), actions = listOf(Action.GoToScene(win))))
            titleScreen(
                0xFF4A148C,
                "Tap each target before the timer runs out.",
                listOf(
                    "Each Target's number is its",
                    "direction: 0 right, 1 left.",
                    "Touching a wall flips it.",
                    "Tapping a Target adds 1 to",
                    "Score and removes it.",
                    "Timer counts down each second;",
                    "at 0 it goes to Time's up.",
                ),
                listOf("Try this: select Timer and", "set its Number to 10."),
            )
        }

    fun mazeRun(): Project =
        Recipe("Maze Run").run {
            renameScene("Maze")
            val maze = sceneId
            box("Floor", 0.0, 0.0, 8.0, 7.0, 0xFF263238, layer = -1)
            val wall = 0xFF90A4AE
            box("Top wall", 0.0, -3.5, 8.3, 0.3, wall, tag = "wall")
            box("Bottom wall", 0.0, 3.5, 8.3, 0.3, wall, tag = "wall")
            box("Left wall", -4.0, 0.0, 0.3, 7.3, wall, tag = "wall")
            box("Right wall", 4.0, 0.0, 0.3, 7.3, wall, tag = "wall")
            box("Wall A", -2.0, -1.0, 0.3, 5.0, wall, tag = "wall")
            box("Wall B", 0.0, 1.0, 0.3, 5.0, wall, tag = "wall")
            box("Wall C", 2.0, -1.0, 0.3, 5.0, wall, tag = "wall")
            box("Exit", 3.0, -2.5, 0.8, 0.8, 0xFF66BB6A, tag = "exit")

            val player = place("Player", "Player", -3.0, -2.5)
            set(player, "graphics:shape", "width", 0.6)
            set(player, "graphics:shape", "height", 0.6)
            keyMoves.forEach { (key, direction) ->
                rule(player, Rule(Condition.KeyHeld(key), actions = listOf(Action.Move(direction, 3.0))))
            }
            rule(player, Rule(Condition.Touching("wall"), actions = listOf(Action.GoToScene(maze))))

            val escaped = endScene("You escaped", "You escaped!", "You found the way out.", "Play again", maze, 0xFF1B5E20)
            open(maze)
            rule(player, Rule(Condition.Touching("exit"), actions = listOf(Action.GoToScene(escaped))))
            titleScreen(
                0xFF37474F,
                "Reach the green exit. Walls send you back!",
                listOf(
                    "Arrow keys move the Player.",
                    "Touching a wall goes to scene",
                    "Maze: the maze starts again.",
                    "Touching the exit goes to",
                    "scene You escaped.",
                ),
                listOf("Try this: add a Box, give it", "the tag wall, make a new path."),
            )
        }

    /** Brain-rot style clicker (C10b): tap the Aura Toaster to farm aura before the timer ends. Original characters. */
    fun auraFarmer(): Project =
        Recipe("Aura Farmer").run {
            renameScene("Farm")
            val farm = sceneId
            box("Background", 0.0, 0.0, 8.6, 7.6, 0xFF311B92, layer = -1)
            label("Goal", 0.0, -3.4, "Farm $AURA_GOAL aura before time runs out", 0.32)
            val aura = place("Score", "Aura", 0.0, -2.5)
            set(aura, "gameplay:tag", "tag", "aura")
            set(aura, "graphics:text", "text", "Aura: 0")
            set(aura, "graphics:text", "size", 0.7)
            val toaster = box("Aura Toaster", 0.0, 0.3, 3.2, 2.4, 0xFFFF7043, tag = "toaster")
            label("Toaster label", 0.0, 0.3, "TAP ME", 0.6)
            rule(
                toaster,
                Rule(
                    Condition.Tapped,
                    actions = listOf(Action.ChangeNumber(Target.Tagged("aura"), 1), Action.ShowNumber(Target.Tagged("aura"), "Aura: ")),
                ),
            )
            val timer = place("Score", "Timer", 0.0, 2.6)
            set(timer, "gameplay:tag", "tag", "timer")
            set(timer, "gameplay:number", "number", AURA_SECONDS)
            set(timer, "graphics:text", "text", "Time: $AURA_SECONDS")
            set(timer, "graphics:text", "size", 0.6)
            rule(
                timer,
                Rule(
                    Condition.EverySeconds(1),
                    actions = listOf(Action.ChangeNumber(Target.Self, -1), Action.ShowNumber(Target.Self, "Time: ")),
                ),
            )

            val max = endScene("MAX AURA", "MAX AURA!", "Main character energy unlocked.", "Farm again", farm, 0xFFAD1457)
            val negative = endScene("Negative aura", "Negative aura...", "The toaster is disappointed.", "Try again", farm, 0xFF37474F)
            open(farm)
            rule(aura, Rule(Condition.NumberIs(Target.Self, Comparison.AtLeast, AURA_GOAL), actions = listOf(Action.GoToScene(max))))
            rule(timer, Rule(Condition.NumberIs(Target.Self, Comparison.AtMost, 0), actions = listOf(Action.GoToScene(negative))))
            titleScreen(
                0xFF4A148C,
                "Tap the toaster. Farm that aura.",
                listOf(
                    "Tapping the Aura Toaster adds",
                    "1 to Aura and shows it.",
                    "Aura at $AURA_GOAL or more goes to",
                    "scene MAX AURA.",
                    "Timer counts down each second;",
                    "at 0 it goes to Negative aura.",
                ),
                listOf("Try this: select Aura, open", "Rules and make the goal 30."),
            )
        }

    /**
     * Brain-rot style survival (C10b): the Main Character survives while NPCs bounce along lanes and columns. Original
     * characters. The spots between the lanes and away from the columns are safe, so moving players can survive.
     */
    fun npcDodge(): Project =
        Recipe("NPC Dodge").run {
            renameScene("Dodge")
            val dodge = sceneId
            box("Background", 0.0, 0.0, 8.6, 7.6, 0xFF00695C, layer = -1)
            box("Left edge", -4.45, 0.0, 0.3, 8.2, 0xFF004D40, tag = "edge-left")
            box("Right edge", 4.45, 0.0, 0.3, 8.2, 0xFF004D40, tag = "edge-right")
            box("Top edge", 0.0, -3.95, 9.2, 0.3, 0xFF004D40, tag = "edge-top")
            box("Bottom edge", 0.0, 3.95, 9.2, 0.3, 0xFF004D40, tag = "edge-bottom")
            val timer = place("Score", "Timer", 2.4, -3.4)
            set(timer, "gameplay:tag", "tag", "timer")
            set(timer, "gameplay:number", "number", SURVIVE_SECONDS)
            set(timer, "graphics:text", "text", "Survive: $SURVIVE_SECONDS")
            set(timer, "graphics:text", "size", 0.45)
            rule(
                timer,
                Rule(
                    Condition.EverySeconds(1),
                    actions = listOf(Action.ChangeNumber(Target.Self, -1), Action.ShowNumber(Target.Self, "Survive: ")),
                ),
            )

            val hero = place("Player", "Main Character", -3.0, 0.0)
            set(hero, "graphics:shape", "width", 0.7)
            set(hero, "graphics:shape", "height", 0.7)
            set(hero, "graphics:shape", "color", 0xFFFFD600)
            keyMoves.forEach { (key, direction) -> rule(hero, Rule(Condition.KeyHeld(key), actions = listOf(Action.Move(direction, 4.0)))) }
            listOf(
                "edge-left" to Direction.Right,
                "edge-right" to Direction.Left,
                "edge-top" to Direction.Down,
                "edge-bottom" to Direction.Up,
            ).forEach { (edge, back) -> rule(hero, Rule(Condition.Touching(edge), actions = listOf(Action.Move(back, 4.0)))) }

            npc("Lane NPC 1", 2.0, -2.0, 3.0, horizontal = true, direction = 1)
            npc("Lane NPC 2", 3.0, 0.0, 3.5, horizontal = true, direction = 0)
            npc("Lane NPC 3", -1.0, 2.0, 3.0, horizontal = true, direction = 0)
            npc("Column NPC 1", -2.0, -3.0, 2.5, horizontal = false, direction = 0)
            npc("Column NPC 2", 2.0, 3.0, 3.0, horizontal = false, direction = 1)

            val survived = endScene("You survived", "You survived!", "Main character energy.", "Play again", dodge, 0xFF1B5E20)
            val caught = endScene("You got NPC'd", "You got NPC'd", "An NPC bumped into you.", "Try again", dodge, 0xFFB71C1C)
            open(dodge)
            rule(hero, Rule(Condition.Touching("npc"), actions = listOf(Action.GoToScene(caught))))
            rule(timer, Rule(Condition.NumberIs(Target.Self, Comparison.AtMost, 0), actions = listOf(Action.GoToScene(survived))))
            titleScreen(
                0xFF004D40,
                "Survive $SURVIVE_SECONDS seconds. Avoid the NPCs.",
                listOf(
                    "Arrow keys move the Main",
                    "Character; edges push back.",
                    "Each NPC's number is its",
                    "direction; edges flip it.",
                    "Touching an NPC goes to",
                    "scene You got NPC'd.",
                    "Survive the Timer to win.",
                ),
                listOf("Try this: duplicate an NPC", "for even more chaos."),
            )
        }

    /** Seconds on the Tap Targets timer. */
    const val COUNTDOWN = 20L

    /** Aura needed for MAX AURA. */
    const val AURA_GOAL = 50L

    /** Seconds to farm the aura. */
    const val AURA_SECONDS = 15L

    /**
     * A complete tycoon game (C17): tap the toaster for toast, buy Toaster Bots and Golden Toasters that raise income
     * per second, unlock the Bakery at $BAKERY_PRICE toast for Mega Ovens, and reach $TOAST_GOAL toast before the shift
     * ends. Toast, income and time are kept across scenes. A full title screen (Play, Levels, Shop, How it works), a
     * shop with a test purchase, test ads, and win and lose scenes. Original characters, brain-rot style.
     */
    fun toasterTycoon(): Project =
        Recipe("Toaster Tycoon").run {
            renameScene("Kitchen")
            val kitchen = sceneId
            box("Background", 0.0, 0.0, 16.0, 9.0, 0xFF4E342E, layer = -1)
            toastHud()
            val toaster = box("Toaster", 0.0, -0.5, 3.0, 2.0, 0xFFFF7043, tag = "toaster")
            label("Toaster label", 0.0, -0.5, "TAP TO TOAST", 0.5)
            rule(toaster, Rule(Condition.Tapped, actions = listOf(Action.ChangeNumber(Target.Tagged("toast"), 1))))
            upgrade("Toaster Bot", -2.1, 1.6, "Bot +1/s: 15", 15, 1)
            upgrade("Golden Toaster", 2.1, 1.6, "Gold +5/s: 100", 100, 5)
            val bakery = addScene("Bakery")
            box("Background", 0.0, 0.0, 16.0, 9.0, 0xFF6D4C41, layer = -1)
            toastHud()
            upgrade("Mega Oven", 0.0, 0.2, "Oven +25/s: 400", 400, 25)
            val back = box("Kitchen door", 0.0, 2.9, 4.2, 0.9, 0xFF546E7A, tag = "kitchen-door")
            label("Kitchen door label", 0.0, 2.9, "Back to the Kitchen", 0.4)
            rule(back, Rule(Condition.Tapped, actions = listOf(Action.GoToScene(kitchen))))
            open(kitchen)
            val door = box("Bakery door", 0.0, 2.9, 4.2, 0.9, 0xFF546E7A, tag = "bakery-door")
            label("Bakery door label", 0.0, 2.9, "Bakery: needs $BAKERY_PRICE toast", 0.36)
            rule(
                door,
                Rule(
                    Condition.Tapped,
                    listOf(Condition.NumberIs(Target.Tagged("toast"), Comparison.AtLeast, BAKERY_PRICE)),
                    listOf(Action.GoToScene(bakery)),
                ),
            )

            completeTitle(
                0xFFBF360C,
                "Toast, upgrade, build an empire.",
                listOf(
                    "Tap the toaster: +1 Toast.",
                    "Upgrades cost toast and add",
                    "income every second.",
                    "Toast, Income and Time are",
                    "kept across scenes.",
                    "The Bakery opens at $BAKERY_PRICE.",
                    "Reach $TOAST_GOAL toast to win.",
                ),
                listOf("Try this: make the Mega Oven", "cost 300 toast."),
                listOf(bakery),
            )
            val shop =
                state.project.scenes
                    .single { it.name == "Shop" }
                    .id
            open(shop)
            toastHud()
            val crate = box("Toast crate", 0.0, 1.0, 4.4, 1.1, 0xFFFFA000, tag = "toast-crate")
            label("Toast crate label", 0.0, 1.0, "1000 toast: $0.99", 0.45)
            rule(crate, Rule(Condition.Tapped, actions = listOf(Action.TestPurchase("1000 toast", 99, Target.Tagged("toast"), 1000))))
            set(named("Shop text"), "graphics:text", "text", "Test purchases: no money is charged.")
            set(named("Shop text"), "graphics:text", "size", 0.45)
            set(named("Shop hint"), "graphics:text", "text", "Tap the crate to try one.")

            // Endings go back to the title, whose Play button starts a fresh run.
            val title =
                state.project.scenes
                    .first()
                    .id
            val win = endScene("Toast Empire", "TOAST EMPIRE!", "$TOAST_GOAL toast. Peak breakfast.", "Toast again", title, 0xFFF57F17)
            val lose = endScene("Shift over", "Shift over", "The toast went cold.", "Try again", title, 0xFF37474F)
            for (area in listOf(kitchen, bakery)) {
                open(area)
                rule(
                    named("Toast"),
                    Rule(Condition.NumberIs(Target.Self, Comparison.AtLeast, TOAST_GOAL), actions = listOf(Action.GoToScene(win))),
                )
                rule(named("Time"), Rule(Condition.NumberIs(Target.Self, Comparison.AtMost, 0), actions = listOf(Action.GoToScene(lose))))
            }
            // An ending resets toast, income and time, so the next run starts fresh while toast bought in the shop
            // before playing is kept.
            for (ending in listOf(win, lose)) {
                open(ending)
                toastHud(visible = false)
                rule(
                    named("Toast"),
                    Rule(
                        Condition.GameStarts,
                        actions =
                            listOf(
                                Action.SetNumber(Target.Self, 0),
                                Action.SetNumber(Target.Tagged("income"), 0),
                                Action.SetNumber(Target.Tagged("time"), TYCOON_SECONDS),
                            ),
                    ),
                )
            }
            open(title)
            ok(state.applyCatalog("set_ads", mapOf("banner" to true, "interstitial" to true, "every" to 3L)))
            state.editor.saveSnapshot()
        }

    /**
     * A complete shooter (C17): steer the ship with Left and Right and fire with Jump. Enemies are spawned from a
     * template at random spots, faster each wave; shooting $WAVE_KILLS clears a wave, and three waves win. Score and
     * lives are kept across waves. The shop sells extra lives for score or as a test purchase. Full title screen,
     * test ads, and win and lose scenes. Original characters.
     */
    fun starDefender(): Project =
        Recipe("Star Defender").run {
            renameScene("Wave 1")
            val waves = mutableListOf(sceneId)
            waves += addScene("Wave 2")
            waves += addScene("Wave 3")
            completeTitle(
                0xFF0D47A1,
                "Shoot the invaders. Save the stars.",
                listOf(
                    "Left and Right move the ship.",
                    "Jump fires a shot upwards.",
                    "Enemies spawn at random spots",
                    "every few moments.",
                    "A hit adds 10 score.",
                    "$WAVE_KILLS hits clear the wave.",
                    "A crash costs a life.",
                ),
                listOf("Try this: spawn enemies every", "second in Wave 1."),
            )
            val title =
                state.project.scenes
                    .first()
                    .id
            val win = endScene("Galaxy saved", "GALAXY SAVED!", "Three waves cleared.", "Fly again", title, 0xFF1A237E)
            val lose = endScene("Ship lost", "Ship lost", "The invaders got through.", "Try again", title, 0xFF4A148C)
            waves.forEachIndexed { index, wave ->
                open(wave)
                val next = waves.getOrNull(index + 1) ?: win
                box("Background", 0.0, 0.0, 16.0, 9.0, 0xFF0B1026, layer = -1)
                label("Wave label", 0.0, -3.6, "Wave ${index + 1}", 0.5)
                starHud()
                val kills = place("Score", "Hits", 3.0, -3.0)
                set(kills, "gameplay:tag", "tag", "hits")
                set(kills, "graphics:text", "text", "Hits: 0")
                set(kills, "graphics:text", "size", 0.35)
                rule(kills, Rule(Condition.Always, actions = listOf(Action.ShowNumber(Target.Self, "Hits: "))))
                rule(kills, Rule(Condition.NumberIs(Target.Self, Comparison.AtLeast, WAVE_KILLS), actions = listOf(Action.GoToScene(next))))
                rule(named("Lives"), Rule(Condition.NumberIs(Target.Self, Comparison.AtMost, 0), actions = listOf(Action.GoToScene(lose))))

                val ship = box("Ship", 0.0, 3.3, 0.9, 0.6, 0xFF4FC3F7, tag = "ship")
                rule(ship, Rule(Condition.KeyHeld(StandardActions.LEFT), actions = listOf(Action.Move(Direction.Left, 6.0))))
                rule(ship, Rule(Condition.KeyHeld(StandardActions.RIGHT), actions = listOf(Action.Move(Direction.Right, 6.0))))
                rule(
                    ship,
                    Rule(
                        Condition.KeyPressed(StandardActions.JUMP),
                        actions = listOf(Action.Spawn("shot", SpawnPlace.Self, Direction.Up, 14.0)),
                    ),
                )

                val shot = box("Shot", 0.0, 5.0, 0.18, 0.5, 0xFFFFF176, tag = "shot")
                give(shot, "gameplay:template")
                rule(shot, Rule(Condition.LeftArea(), actions = listOf(Action.RemoveSelf)))
                rule(shot, Rule(Condition.Touching("enemy"), actions = listOf(Action.RemoveSelf)))

                val enemy = box("Invader", 0.0, -6.0, 0.9, 0.7, 0xFFE53935, tag = "enemy")
                give(enemy, "gameplay:template")
                rule(
                    enemy,
                    Rule(
                        Condition.Touching("shot"),
                        actions =
                            listOf(
                                Action.ChangeNumber(Target.Tagged("score"), 10),
                                Action.ChangeNumber(Target.Tagged("hits"), 1),
                                Action.RemoveSelf,
                            ),
                    ),
                )
                rule(
                    enemy,
                    Rule(Condition.Touching("ship"), actions = listOf(Action.ChangeNumber(Target.Tagged("lives"), -1), Action.RemoveSelf)),
                )
                rule(enemy, Rule(Condition.LeftArea(), actions = listOf(Action.RemoveSelf)))

                val spawner = place("Box", "Spawner", 0.0, -5.0)
                takeAway(spawner, "graphics:shape")
                val period = (3L - index).coerceAtLeast(1L)
                rule(
                    spawner,
                    Rule(
                        Condition.EverySeconds(period),
                        actions = listOf(Action.Spawn("enemy", SpawnPlace.RandomArea(-3, 3, -5, -5), Direction.Down, 1.5 + index * 0.5)),
                    ),
                )
            }

            open(
                state.project.scenes
                    .single { it.name == "Shop" }
                    .id,
            )
            starHud()
            val lifePack = box("Life pack", 0.0, 0.6, 4.4, 1.0, 0xFFFFA000, tag = "life-pack")
            label("Life pack label", 0.0, 0.6, "3 lives: $0.99", 0.42)
            rule(lifePack, Rule(Condition.Tapped, actions = listOf(Action.TestPurchase("3 extra lives", 99, Target.Tagged("lives"), 3))))
            val trade = box("Life for score", 0.0, 2.0, 4.4, 1.0, 0xFF2E7D32, tag = "life-for-score")
            label("Life for score label", 0.0, 2.0, "1 life: 50 score", 0.42)
            rule(
                trade,
                Rule(
                    Condition.Tapped,
                    listOf(Condition.NumberIs(Target.Tagged("score"), Comparison.AtLeast, 50)),
                    listOf(Action.ChangeNumber(Target.Tagged("score"), -50), Action.ChangeNumber(Target.Tagged("lives"), 1)),
                ),
            )
            set(named("Shop text"), "graphics:text", "text", "Test purchases: no money is charged.")
            set(named("Shop text"), "graphics:text", "size", 0.45)
            set(named("Shop hint"), "graphics:text", "text", "Or trade 50 score for a life.")

            for (ending in listOf(win, lose)) {
                open(ending)
                starHud(visible = false)
                rule(
                    named("Score"),
                    Rule(
                        Condition.GameStarts,
                        actions = listOf(Action.SetNumber(Target.Self, 0), Action.SetNumber(Target.Tagged("lives"), STAR_LIVES)),
                    ),
                )
            }
            open(title)
            ok(state.applyCatalog("set_ads", mapOf("banner" to true, "interstitial" to true, "every" to 2L)))
            state.editor.saveSnapshot()
        }

    /**
     * A complete platformer (C17): three levels wider than the screen, with a camera that follows the hopper. Solid
     * ground with gaps, coins, patrolling enemies and a moving platform; touching an enemy or falling costs a life and
     * restarts the level, and the flag leads on. Coins, lives and the Super jump are kept across levels; the shop sells
     * Super jump and an extra life as test purchases. Full title screen, test ads, and win and lose scenes.
     */
    fun skyHopper(): Project =
        Recipe("Sky Hopper").run {
            val art = presetRepositoryRoot().resolve("presets/sky-hopper/cloud-forest.png").readBytes()
            val forest = checkNotNull(state.importImage("Cloud forest", art))
            renameScene("Level 1")
            val levels = mutableListOf(sceneId)
            levels += addScene("Level 2")
            levels += addScene("Level 3")
            completeTitle(
                0xFF0277BD,
                "Hop the gaps. Grab the coins.",
                listOf(
                    "Left and Right walk; Jump hops",
                    "when you stand on something.",
                    "Gaps and enemies cost a life",
                    "and restart the level.",
                    "The flag opens the next level.",
                    "The camera follows the hopper.",
                    "Super jump in the shop jumps",
                    "higher in every level.",
                ),
                listOf("Try this: make the moving", "platform faster."),
            )
            val title =
                state.project.scenes
                    .first()
                    .id
            val win = endScene("Sky champion", "SKY CHAMPION!", "Three levels hopped.", "Hop again", title, 0xFF00838F)
            val lose = endScene("Out of lives", "Out of lives", "The sky wins this time.", "Try again", title, 0xFF4E342E)
            levels.forEachIndexed { index, level ->
                open(level)
                val next = levels.getOrNull(index + 1) ?: win
                val backdrop = place("Box", "Cloud forest", 12.0, 0.0)
                takeAway(backdrop, "graphics:shape")
                give(backdrop, "graphics:sprite")
                set(backdrop, "graphics:sprite", "asset", forest)
                set(backdrop, "graphics:sprite", "width", 50.0)
                set(backdrop, "graphics:sprite", "height", 16.0)
                set(backdrop, "graphics:sprite", "layer", -1L)
                val camera = place("Camera", "Camera", 0.0, 0.0)
                give(camera, "gameplay:follow")
                set(camera, "gameplay:follow", "down", false)
                for (id in skyHud()) ok(state.moveInto(id, camera))
                label("Level label", 0.0, -3.6, "Level ${index + 1}", 0.45).also { ok(state.moveInto(it, camera)) }

                for (segment in 0 until SKY_SEGMENTS) {
                    val ground = place("Platform", "Ground ${segment + 1}", segment * SKY_STEP, SKY_GROUND)
                    set(ground, "graphics:shape", "color", 0xFFB4D978)
                    if (segment < SKY_SEGMENTS - 1) {
                        val coin = place("Coin", "Coin ${segment + 1}", segment * SKY_STEP + 1.5, SKY_GROUND - 1.5)
                        rule(
                            coin,
                            Rule(
                                Condition.Touching("player"),
                                actions = listOf(Action.ChangeNumber(Target.Tagged("coins"), 1), Action.RemoveSelf),
                            ),
                        )
                    }
                }
                val flag = box("Flag", (SKY_SEGMENTS - 1) * SKY_STEP + 2.0, SKY_GROUND - 1.3, 0.4, 2.0, 0xFFFFEB3B, tag = "flag")
                rule(flag, Rule(Condition.Touching("player"), actions = listOf(Action.GoToScene(next))))

                // Enemies patrol between two markers on the second and later ground pieces; their number is their direction.
                for (enemy in 1..index) {
                    val x = enemy * SKY_STEP
                    val walker = box("Enemy $enemy", x, SKY_GROUND - 0.7, 0.8, 0.8, 0xFF6A1B9A, tag = "enemy")
                    give(walker, "gameplay:number")
                    rule(
                        walker,
                        Rule(
                            Condition.NumberIs(Target.Self, Comparison.Equal, 0),
                            actions =
                                listOf(
                                    Action.Move(
                                        Direction.Right,
                                        1.0 + index * 0.5,
                                    ),
                                ),
                        ),
                    )
                    rule(
                        walker,
                        Rule(
                            Condition.NumberIs(Target.Self, Comparison.Equal, 1),
                            actions =
                                listOf(
                                    Action.Move(
                                        Direction.Left,
                                        1.0 + index * 0.5,
                                    ),
                                ),
                        ),
                    )
                    rule(walker, Rule(Condition.Touching("turn-left"), actions = listOf(Action.SetNumber(Target.Self, 1))))
                    rule(walker, Rule(Condition.Touching("turn-right"), actions = listOf(Action.SetNumber(Target.Self, 0))))
                    val right = box("Enemy $enemy right edge", x + 2.4, SKY_GROUND - 0.7, 0.2, 0.8, 0xFF81D4FA, tag = "turn-left")
                    set(right, "graphics:shape", "visible", false)
                    val left = box("Enemy $enemy left edge", x - 2.4, SKY_GROUND - 0.7, 0.2, 0.8, 0xFF81D4FA, tag = "turn-right")
                    set(left, "graphics:shape", "visible", false)
                }
                if (index >= 1) {
                    // A moving platform above the level, with coins to reach from it; bodies standing on it ride along.
                    // High enough that a normal jump never bumps it; a Super jump can reach it.
                    val lift = place("Platform", "Moving platform", 2.0 * SKY_STEP, SKY_GROUND - 4.5)
                    set(lift, "graphics:shape", "width", 2.4)
                    set(lift, "graphics:shape", "color", 0xFF8D6E63)
                    give(lift, "gameplay:tag")
                    set(lift, "gameplay:tag", "tag", "lift")
                    give(lift, "gameplay:number")
                    rule(
                        lift,
                        Rule(Condition.NumberIs(Target.Self, Comparison.Equal, 0), actions = listOf(Action.Move(Direction.Right, 1.5))),
                    )
                    rule(
                        lift,
                        Rule(Condition.NumberIs(Target.Self, Comparison.Equal, 1), actions = listOf(Action.Move(Direction.Left, 1.5))),
                    )
                    rule(lift, Rule(Condition.Touching("lift-turn-left"), actions = listOf(Action.SetNumber(Target.Self, 1))))
                    rule(lift, Rule(Condition.Touching("lift-turn-right"), actions = listOf(Action.SetNumber(Target.Self, 0))))
                    for ((name, tag, dx) in listOf(
                        Triple("Lift right edge", "lift-turn-left", 2.0),
                        Triple("Lift left edge", "lift-turn-right", -2.0),
                    )) {
                        val edge = box(name, 2.0 * SKY_STEP + dx, SKY_GROUND - 4.5, 0.2, 0.4, 0xFF81D4FA, tag = tag)
                        set(edge, "graphics:shape", "visible", false)
                    }
                }

                val hopper = place("Player", "Hopper", 0.0, SKY_GROUND - 1.0)
                give(hopper, "gameplay:body")
                rule(hopper, Rule(Condition.KeyHeld(StandardActions.LEFT), actions = listOf(Action.Move(Direction.Left, SKY_WALK))))
                rule(hopper, Rule(Condition.KeyHeld(StandardActions.RIGHT), actions = listOf(Action.Move(Direction.Right, SKY_WALK))))
                rule(
                    hopper,
                    Rule(
                        Condition.KeyPressed(StandardActions.JUMP),
                        listOf(Condition.NumberIs(Target.Tagged("boost"), Comparison.Equal, 0)),
                        listOf(Action.Jump(15.0)),
                    ),
                )
                rule(
                    hopper,
                    Rule(
                        Condition.KeyPressed(StandardActions.JUMP),
                        listOf(Condition.NumberIs(Target.Tagged("boost"), Comparison.AtLeast, 1)),
                        listOf(Action.Jump(19.0)),
                    ),
                )
                for (hit in listOf<Condition>(Condition.Touching("enemy"), Condition.LeftArea())) {
                    rule(hopper, Rule(hit, actions = listOf(Action.ChangeNumber(Target.Tagged("lives"), -1), Action.GoToScene(level))))
                }
                rule(named("Lives"), Rule(Condition.NumberIs(Target.Self, Comparison.AtMost, 0), actions = listOf(Action.GoToScene(lose))))
            }

            open(
                state.project.scenes
                    .single { it.name == "Shop" }
                    .id,
            )
            skyHud()
            val boost = box("Super jump", 0.0, 0.6, 4.4, 1.0, 0xFFFFA000, tag = "super-jump")
            label("Super jump label", 0.0, 0.6, "Super jump: $1.99", 0.42)
            rule(boost, Rule(Condition.Tapped, actions = listOf(Action.TestPurchase("Super jump", 199, Target.Tagged("boost"), 1))))
            val life = box("Extra life", 0.0, 2.0, 4.4, 1.0, 0xFFFFA000, tag = "extra-life")
            label("Extra life label", 0.0, 2.0, "Extra life: $0.49", 0.42)
            rule(life, Rule(Condition.Tapped, actions = listOf(Action.TestPurchase("Extra life", 49, Target.Tagged("lives"), 1))))
            set(named("Shop text"), "graphics:text", "text", "Test purchases: no money is charged.")
            set(named("Shop text"), "graphics:text", "size", 0.45)
            set(named("Shop hint"), "graphics:text", "text", "Super jump lasts every level.")

            for (ending in listOf(win, lose)) {
                open(ending)
                skyHud(visible = false)
                rule(
                    named("Coins"),
                    Rule(
                        Condition.GameStarts,
                        actions = listOf(Action.SetNumber(Target.Self, 0), Action.SetNumber(Target.Tagged("lives"), SKY_LIVES)),
                    ),
                )
            }
            open(title)
            ok(state.applyCatalog("set_ads", mapOf("banner" to true, "interstitial" to true, "every" to 3L)))
            state.editor.saveSnapshot()
        }

    /** Ground pieces in each Sky Hopper level. */
    const val SKY_SEGMENTS = 4

    /** Distance between the centres of Sky Hopper ground pieces, which are 6 units wide. */
    const val SKY_STEP = 7.5

    /** Height of Sky Hopper ground pieces. */
    const val SKY_GROUND = 3.5

    /** How fast the hopper walks. */
    const val SKY_WALK = 4.0

    /** Lives a Sky Hopper run starts with. */
    const val SKY_LIVES = 3L

    /** Hits that clear a Star Defender wave. */
    const val WAVE_KILLS = 8L

    /** Lives a Star Defender run starts with. */
    const val STAR_LIVES = 3L

    /** Toast needed to win Toaster Tycoon. */
    const val TOAST_GOAL = 5_000L

    /** Toast that opens the Bakery. */
    const val BAKERY_PRICE = 300L

    /** Length of a Toaster Tycoon shift, in seconds. */
    const val TYCOON_SECONDS = 180L

    /** Seconds to survive in NPC Dodge. */
    const val SURVIVE_SECONDS = 20L
}

/** The builder, driven through the same calls its controls make. Any rejection stops the recipe with its message. */
internal class Recipe(
    name: String,
) {
    val state = EditorState()

    init {
        ok(state.applyCatalog("rename_project", mapOf("name" to name)))
    }

    val sceneId: String get() = state.sceneId

    fun ok(result: OperationResult): OperationResult.Applied =
        result as? OperationResult.Applied ?: error((result as OperationResult.Rejected).message)

    fun renameScene(name: String) = ok(state.applyCatalog("rename_scene", mapOf("scene" to sceneId, "name" to name)))

    /** Adds a scene at the end of the scene list and opens it. */
    fun addScene(name: String): String {
        val id = ok(state.applyCatalog("add_scene", mapOf("name" to name))).createdIds.single()
        open(id)
        return id
    }

    fun open(scene: String) = state.selectScene(scene)

    fun kit(
        piece: String,
        x: Double,
        y: Double,
    ): String =
        ok(state.applyCatalog("add_kit_piece", mapOf("scene" to sceneId, "piece" to piece, "x" to x, "y" to y)))
            .createdIds
            .first { state.scene.find(it) != null }

    /** Drops palette preset [preset] at ([x], [y]) and names it [name]. */
    fun place(
        preset: String,
        name: String,
        x: Double,
        y: Double,
    ): String {
        state.add(DefaultPresets.single { it.name == preset }, x, y)
        val id = checkNotNull(state.selection) { state.message ?: "Could not add $preset" }
        if (state.scene.find(id)?.name != name) {
            ok(state.applyCatalog("rename_object", mapOf("scene" to sceneId, "object" to id, "name" to name)))
        }
        return id
    }

    fun set(
        id: String,
        component: String,
        property: String,
        value: Any,
    ) = ok(
        state.applyCatalog(
            "set_property",
            mapOf("scene" to sceneId, "object" to id, "component" to component, "property" to property, "value" to value),
        ),
    )

    fun give(
        id: String,
        component: String,
    ) = ok(state.applyCatalog("add_component", mapOf("scene" to sceneId, "object" to id, "component" to component)))

    fun takeAway(
        id: String,
        component: String,
    ) = ok(state.applyCatalog("remove_component", mapOf("scene" to sceneId, "object" to id, "component" to component)))

    fun rule(
        id: String,
        rule: Rule,
    ) = ok(state.apply(RuleOperations.addRule(state.project, sceneId, id, rule)))

    /** A rectangle from the palette's Box, sized, colored and optionally tagged. */
    fun box(
        name: String,
        x: Double,
        y: Double,
        width: Double,
        height: Double,
        color: Long,
        layer: Long = 0,
        tag: String? = null,
    ): String {
        val id = place("Box", name, x, y)
        set(id, "graphics:shape", "width", width)
        set(id, "graphics:shape", "height", height)
        set(id, "graphics:shape", "color", color)
        if (layer != 0L) set(id, "graphics:shape", "layer", layer)
        if (tag != null) {
            give(id, "gameplay:tag")
            set(id, "gameplay:tag", "tag", tag)
        }
        return id
    }

    /** A line of text: the palette's Score without its number and tag. */
    fun label(
        name: String,
        x: Double,
        y: Double,
        text: String,
        size: Double,
    ): String {
        val id = place("Score", name, x, y)
        takeAway(id, "gameplay:number")
        takeAway(id, "gameplay:tag")
        set(id, "graphics:text", "text", text)
        set(id, "graphics:text", "size", size)
        return id
    }

    /** Duplicates [id] like the inspector's Duplicate and moves the copy to ([x], [y]), optionally setting its number. */
    fun duplicateAt(
        id: String,
        x: Double,
        y: Double,
        direction: Long? = null,
    ): String {
        val copy = ok(state.applyCatalog("duplicate_object", mapOf("scene" to sceneId, "object" to id))).createdIds.first()
        set(copy, "graphics:transform", "x", x)
        set(copy, "graphics:transform", "y", y)
        if (direction != null) set(copy, "gameplay:number", "number", direction)
        return copy
    }

    /**
     * An NPC that bounces between the edges, along its row when [horizontal] or its column otherwise. Its number is its
     * direction: 0 is right or down, 1 is left or up.
     */
    fun npc(
        name: String,
        x: Double,
        y: Double,
        speed: Double,
        horizontal: Boolean,
        direction: Long,
    ): String {
        val id = box(name, x, y, 0.8, 0.8, 0xFFBDBDBD, tag = "npc")
        give(id, "gameplay:number")
        if (direction != 0L) set(id, "gameplay:number", "number", direction)
        val (forward, backward) = if (horizontal) Direction.Right to Direction.Left else Direction.Down to Direction.Up
        val (far, near) = if (horizontal) "edge-right" to "edge-left" else "edge-bottom" to "edge-top"
        rule(id, Rule(Condition.NumberIs(Target.Self, Comparison.Equal, 0), actions = listOf(Action.Move(forward, speed))))
        rule(id, Rule(Condition.NumberIs(Target.Self, Comparison.Equal, 1), actions = listOf(Action.Move(backward, speed))))
        rule(id, Rule(Condition.Touching(far), actions = listOf(Action.SetNumber(Target.Self, 1))))
        rule(id, Rule(Condition.Touching(near), actions = listOf(Action.SetNumber(Target.Self, 0))))
        return id
    }

    /** A target that bounces between the side walls; its number is its direction (0 right, 1 left). Tapping scores. */
    fun target(
        name: String,
        x: Double,
        y: Double,
        speed: Double,
        color: Long,
    ): String {
        val id = place("Circle", name, x, y)
        set(id, "graphics:shape", "width", 0.9)
        set(id, "graphics:shape", "height", 0.9)
        set(id, "graphics:shape", "color", color)
        give(id, "gameplay:tag")
        set(id, "gameplay:tag", "tag", "target")
        give(id, "gameplay:number")
        rule(id, Rule(Condition.NumberIs(Target.Self, Comparison.Equal, 0), actions = listOf(Action.Move(Direction.Right, speed))))
        rule(id, Rule(Condition.NumberIs(Target.Self, Comparison.Equal, 1), actions = listOf(Action.Move(Direction.Left, speed))))
        rule(id, Rule(Condition.Touching("wall-right"), actions = listOf(Action.SetNumber(Target.Self, 1))))
        rule(id, Rule(Condition.Touching("wall-left"), actions = listOf(Action.SetNumber(Target.Self, 0))))
        rule(
            id,
            Rule(
                Condition.Tapped,
                actions =
                    listOf(
                        Action.ChangeNumber(Target.Tagged("score"), 1),
                        Action.ShowNumber(Target.Tagged("score"), "Score: "),
                        Action.RemoveSelf,
                    ),
            ),
        )
        return id
    }

    /** Keeps the kit's Score across scenes and shows the kept value from the start (Pixel Peaks). */
    fun keepScore() {
        val score = named("Score")
        set(score, "gameplay:number", "keep", true)
        rule(score, Rule(Condition.Always, actions = listOf(Action.ShowNumber(Target.Self, "Score: "))))
    }

    /** Sends kit flag [flag] to [scene] with its power-up sound, whatever scene follows it in the list. */
    fun goal(
        flag: String,
        scene: String,
    ) {
        val reached = listOf(Action.PlaySound(SoundEffect(SoundPreset.PowerUp)), Action.GoToScene(scene))
        state.setRuleItems(flag, listOf(RuleItem.Blocks(Rule(Condition.Touching("player"), actions = reached))))
    }

    /** The object named [name] in the open scene. */
    fun named(name: String): String =
        state.scene.objects
            .single { it.name == name }
            .id

    /** Shows a kept number tagged [tag] as "[prefix]n" at ([x], [y]), starting at [start]. */
    fun kept(
        name: String,
        tag: String,
        x: Double,
        y: Double,
        prefix: String,
        start: Long,
        size: Double,
        visible: Boolean,
    ): String {
        val id = place("Score", name, x, y)
        set(id, "gameplay:tag", "tag", tag)
        set(id, "gameplay:number", "keep", true)
        if (start != 0L) set(id, "gameplay:number", "number", start)
        set(id, "graphics:text", "text", "$prefix$start")
        set(id, "graphics:text", "size", size)
        if (!visible) set(id, "graphics:text", "visible", false)
        rule(id, Rule(Condition.Always, actions = listOf(Action.ShowNumber(Target.Self, prefix))))
        return id
    }

    /**
     * Toaster Tycoon's Toast, Income and Time, kept across scenes. In play areas income is added and time counts
     * down every second; elsewhere ([visible] false) they only carry the values.
     */
    fun toastHud(visible: Boolean = true) {
        val toast = kept("Toast", "toast", 0.0, -3.6, "Toast: ", 0, 0.6, visible)
        kept("Income", "income", 0.0, -2.95, "Income per second: ", 0, 0.38, visible)
        val time = kept("Time", "time", 0.0, -2.45, "Time: ", PresetRecipes.TYCOON_SECONDS, 0.38, visible)
        if (!visible) return
        rule(toast, Rule(Condition.EverySeconds(1), actions = listOf(Action.AddNumber(Target.Self, Target.Tagged("income")))))
        rule(time, Rule(Condition.EverySeconds(1), actions = listOf(Action.ChangeNumber(Target.Self, -1))))
    }

    /** Sky Hopper's Coins, Lives and Super jump, kept across levels; returns their IDs. */
    fun skyHud(visible: Boolean = true): List<String> =
        listOf(
            kept("Coins", "coins", -2.4, -3.0, "Coins: ", 0, 0.4, visible),
            kept("Lives", "lives", 0.6, -3.0, "Lives: ", PresetRecipes.SKY_LIVES, 0.4, visible),
            kept("Boost", "boost", 2.9, -3.0, "Super jump: ", 0, 0.3, false),
        )

    /** Star Defender's Score and Lives, kept across waves; shown unless [visible] is false. */
    fun starHud(visible: Boolean = true) {
        kept("Score", "score", -2.6, -3.0, "Score: ", 0, 0.4, visible)
        kept("Lives", "lives", 0.0, -3.0, "Lives: ", PresetRecipes.STAR_LIVES, 0.4, visible)
    }

    /** A button that, when there is enough toast, spends [price] toast and adds [income] to income per second. */
    fun upgrade(
        name: String,
        x: Double,
        y: Double,
        text: String,
        price: Long,
        income: Long,
    ): String {
        val id = box(name, x, y, 3.8, 0.9, 0xFF2E7D32, tag = name.lowercase().replace(' ', '-'))
        label("$name label", x, y, text, 0.36)
        rule(
            id,
            Rule(
                Condition.Tapped,
                listOf(Condition.NumberIs(Target.Tagged("toast"), Comparison.AtLeast, price)),
                listOf(Action.ChangeNumber(Target.Tagged("toast"), -price), Action.ChangeNumber(Target.Tagged("income"), income)),
            ),
        )
        return id
    }

    /**
     * The complete "+ Title screen" layout (Play, Levels, Shop, How it works) in the game's colors, with a line on how
     * to play and the How it works scene explaining [explain] and suggesting [tryThis]. Scenes in [locked] are left
     * out of Levels, so they must be unlocked in play.
     */
    fun completeTitle(
        color: Long,
        howToPlay: String,
        explain: List<String>,
        tryThis: List<String>,
        locked: List<String> = emptyList(),
    ) {
        state.addTitleScreen(TitleLayout.Full)
        check(state.scene.name == "Title") { state.message ?: "No title screen" }
        set(named("Background"), "graphics:shape", "color", color)
        set(named("Title text"), "graphics:text", "size", 1.1)
        set(named("Title text"), "graphics:transform", "y", -2.6)
        label("How to play", 0.0, -1.5, howToPlay, 0.36)
        val howButton = named("How it works button")
        give(howButton, "gameplay:tag")
        set(howButton, "gameplay:tag", "tag", "how-button")

        val levels =
            state.project.scenes
                .single { it.name == "Levels" }
                .id
        open(levels)
        for (scene in locked) {
            val name = state.project.scene(scene)!!.name
            ok(state.applyCatalog("remove_object", mapOf("scene" to sceneId, "object" to named("$name button"))))
        }

        open(
            state.project.scenes
                .single { it.name == "How it works" }
                .id,
        )
        ok(state.applyCatalog("remove_object", mapOf("scene" to sceneId, "object" to named("How text"))))
        ok(state.applyCatalog("remove_object", mapOf("scene" to sceneId, "object" to named("How hint"))))
        (explain + tryThis).forEachIndexed { index, line ->
            require(line.length <= LINE) { "'$line' is longer than $LINE characters" }
            val trying = index >= explain.size
            val y = -2.4 + index * 0.55 + if (trying) 0.3 else 0.0
            val id = label(if (trying) "Try this ${index - explain.size + 1}" else "Rule ${index + 1}", 0.0, y, line, 0.32)
            if (trying) set(id, "graphics:text", "color", 0xFFFFEB3B)
        }
        val back = named("Back button")
        give(back, "gameplay:tag")
        set(back, "gameplay:tag", "tag", "back-button")
        open(
            state.project.scenes
                .first()
                .id,
        )
    }

    /** An ending scene with a headline and a button back to scene [back]. */
    fun endScene(
        name: String,
        headline: String,
        message: String,
        button: String,
        back: String,
        color: Long,
    ): String {
        val id = addScene(name)
        box("Background", 0.0, 0.0, 16.0, 9.0, color, layer = -1)
        // Long headlines shrink to at most 7 units across, so they fit a phone (letters average 0.4 of the size).
        label("Headline", 0.0, -1.5, headline, minOf(1.2, kotlin.math.floor(175.0 / headline.length) / 10.0))
        label("Message", 0.0, 0.0, message, 0.45)
        val again = box("$button button", 0.0, 2.0, 4.0, 1.5, 0xFF43A047, tag = "play-button")
        label("$button label", 0.0, 2.0, button, 0.6)
        rule(again, Rule(Condition.Tapped, actions = listOf(Action.GoToScene(back))))
        return id
    }

    /**
     * "Add title screen", then the game's colors, a line on how to play, and a How it works button leading to a scene
     * that explains the rules in [explain] lines (at most 32 characters each) and suggests one change in [tryThis].
     */
    fun titleScreen(
        color: Long,
        howToPlay: String,
        explain: List<String>,
        tryThis: List<String>,
    ): Project {
        state.addTitleScreen()
        check(state.scene.name == "Title") { state.message ?: "No title screen" }
        val title = sceneId
        val objects = state.scene.objects.associate { it.name to it.id }
        set(objects.getValue("Background"), "graphics:shape", "color", color)
        set(objects.getValue("Title text"), "graphics:text", "size", 1.1)
        label("How to play", 0.0, 0.0, howToPlay, 0.4)

        val how = addScene("How it works")
        box("Background", 0.0, 0.0, 16.0, 9.0, 0xFF212121, layer = -1)
        label("Heading", 0.0, -3.3, "How it works", 0.7)
        (explain + tryThis).forEachIndexed { index, line ->
            require(line.length <= LINE) { "'$line' is longer than $LINE characters" }
            val trying = index >= explain.size
            // The suggestion sits a little lower and in yellow, so it reads as an invitation rather than a rule.
            val y = -2.4 + index * 0.6 + if (trying) 0.4 else 0.0
            val id = label(if (trying) "Try this ${index - explain.size + 1}" else "Rule ${index + 1}", 0.0, y, line, 0.34)
            if (trying) set(id, "graphics:text", "color", 0xFFFFEB3B)
        }
        val back = box("Back button", 0.0, 3.3, 3.0, 0.8, 0xFF546E7A, tag = "back-button")
        label("Back label", 0.0, 3.3, "Back", 0.45)
        rule(back, Rule(Condition.Tapped, actions = listOf(Action.GoToScene(title))))

        open(title)
        val button = box("How it works button", 0.0, 3.4, 3.6, 0.8, 0xFF546E7A, tag = "how-button")
        label("How it works label", 0.0, 3.4, "How it works", 0.45)
        rule(button, Rule(Condition.Tapped, actions = listOf(Action.GoToScene(how))))
        return state.editor.saveSnapshot()
    }

    private companion object {
        /** Longest line on a How it works scene that fits a phone held upright. */
        const val LINE = 32
    }
}
