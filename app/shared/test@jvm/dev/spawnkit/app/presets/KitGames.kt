package dev.spawnkit.app.presets

import dev.spawnkit.editing.Project
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Comparison
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleBlocks
import dev.spawnkit.gameplay.RuleItem
import dev.spawnkit.gameplay.ScreenEffect
import dev.spawnkit.gameplay.SoundEffect
import dev.spawnkit.gameplay.SoundPreset
import dev.spawnkit.gameplay.Target

/**
 * Four complete games made from pixel-kit pieces (good_ideas #3): Haunted Manor, Gem Mine, Village Errands and Slime
 * Stampede. Each has the full title screen, three levels, hearts in every level, Lives and Score kept across levels, a
 * shop with test purchases, test ads, music, and a win scene and a Game over scene. Running out of hearts, falling or a
 * clock reaching 0 costs a life and starts the level again (at its checkpoint); with no lives left the game is over.
 * Layout numbers live here so the bots in `KitGamesTest` walk the same routes the levels were laid out for.
 */
internal object KitGames {
    /** Lives every run starts with. */
    const val LIVES = 3L

    /** Haunted Manor's Hall, as points a player walks through in order: start, key, before the door, the flag. */
    val HALL_ROUTE = listOf(-5.0 to 2.0, -5.0 to -2.5, 2.0 to 2.0, 6.0 to 2.0)

    /** The Library: first key, first door, the checkpoint, second key, second door, the flag. */
    val LIBRARY_ROUTE = listOf(-6.5 to 2.0, -6.5 to -3.0, -3.2 to 0.0, -1.0 to 0.0, 1.0 to 3.0, 3.2 to 0.0, 7.0 to 0.0)

    /** The Cellar: round the pillars to the checkpoint and the key, then through the door to the chest. */
    val CELLAR_ROUTE =
        listOf(-6.0 to -2.5, -6.0 to 2.5, -2.0 to 2.5, 0.0 to 2.5, 0.0 to -2.5, 3.5 to -2.5, 3.5 to 0.0, 7.0 to 0.0)

    /** Seconds on the Cellar's clock. */
    const val CELLAR_SECONDS = 45L

    /** Gem Mine: where the ground ends or a hazard starts in each level, so a player jumps just before it. */
    val SHAFT_EDGES = listOf(13.0)

    /** The Caverns' spikes start here. */
    val CAVERN_EDGES = listOf(14.5)

    /** The Flooded mine: water, the plank's near side, the plank's far end. */
    val FLOODED_EDGES = listOf(5.0, 13.0, 16.0)

    /** Centre of the Shaft's ladder, which climbs from the floor (top at 1) to the cliff (top at -2). */
    const val SHAFT_LADDER = 6.5

    /** Top of the Shaft's cliff. */
    const val SHAFT_CLIFF = -2.0

    /** Village Errands' Farm: along the street, past each lost key and the villager it belongs to. */
    val FARM_ROUTE = listOf(-7.0 to 0.0, 4.5 to 0.0)

    /** The Market: three keys on the street, each just before the villager it goes back to. */
    val MARKET_ROUTE = listOf(-7.0 to 0.0, 6.0 to 0.0)

    /** The Festival square: four keys and four villagers along the street. */
    val FESTIVAL_ROUTE = listOf(-7.0 to 0.0, 5.5 to 0.0)

    /** Seconds before the festival starts. */
    const val FESTIVAL_SECONDS = 70L

    /** Where Slime Stampede's stars lie, across the ranch from the start: the first [STARS_FIRST] in wave 1, one more each wave. */
    val STARS = listOf(5.5 to -2.5, 5.5 to 2.5, 2.5 to -2.5, 2.5 to 2.5, 0.0 to 2.5, 0.0 to -2.5)

    /** Stars in wave 1. */
    const val STARS_FIRST = 4

    /** Where each Slime Stampede slime starts its lane, and whether it runs `across` or `updown`; one more each wave. */
    val LANES =
        listOf(
            Triple(-6.5, 0.0, "across"),
            Triple(-3.5, -3.5, "updown"),
            Triple(3.5, -3.5, "updown"),
            Triple(-6.5, -2.0, "across"),
            Triple(-6.5, 2.0, "across"),
        )

    /** Slimes in wave 1. */
    const val LANES_FIRST = 3

    /** Half the width of the Slime Stampede ranch's floor. */
    const val ARENA_X = 7.0

    /** Half the height of the ranch's floor. */
    const val ARENA_Y = 4.0

    /**
     * Haunted Manor: a top-down escape. The Hall has one ghost, a key and a locked door; the Library two ghosts, two
     * doors and a checkpoint; the Cellar three ghosts and a clock, with the chest that wins the game behind its door.
     */
    fun hauntedManor(): Project =
        Recipe("Haunted Manor").run {
            renameScene("Hall")
            val hall = sceneId
            val library = addScene("Library")
            val cellar = addScene("Cellar")
            completeTitle(
                0xFF311B92,
                "Find the keys. Dodge the ghosts. Escape!",
                listOf(
                    "Arrows move Mira in 8 ways.",
                    "Ghosts chase you when close.",
                    "A ghost takes one heart.",
                    "A key opens one locked door.",
                    "No hearts left costs a life;",
                    "the room starts again.",
                    "The cellar clock costs a life.",
                ),
                listOf("Try this: make the ghosts", "faster in their Mover."),
            )
            val title = firstScene()
            val win = ending("Escaped", "You escaped!", "The manor is behind you.", "Play again", title, 0xFF4527A0)
            val lose = ending("Game over", "Game over", "The ghosts keep the manor.", "Try again", title, 0xFF212121)

            open(hall)
            room("stone-floor", "brick", -7.0, -4.0, 7.0, 4.0)
            tile("brick", 2.5, -4.0, 3.5, 1.2)
            tile("brick", 2.5, 2.8, 3.5, 4.0)
            val mira = hero("hero-top", -5.0, 2.0, lose)
            rule(mira, Rule(Condition.GameStarts, actions = listOf(Action.Say("Mira", "Locked in! There must be a key somewhere."))))
            listOf(-5.0 to 0.0, -1.5 to 0.0, 0.5 to 1.2, 4.5 to 2.0).forEach { (x, y) -> kit("coin", x, y) }
            keepScore()
            kit("key", -5.0, -2.5)
            door(3.0, 2.0, 1.0, 1.6)
            ghost(-1.0, -2.0, 1.4)
            kit("gem", 5.5, -2.5)
            goal(kit("flag", 6.0, 2.0), library)

            open(library)
            room("stone-floor", "brick", -8.0, -4.0, 8.0, 4.0)
            for (x in listOf(-2.0, 4.0)) {
                tile("brick", x - 0.5, -4.0, x + 0.5, -0.8)
                tile("brick", x - 0.5, 0.8, x + 0.5, 4.0)
            }
            // Bookshelves, clear of the way through.
            tile("brick", -5.0, 1.0, -3.0, 2.0)
            tile("brick", 0.0, -1.5, 2.0, -0.5)
            hero("hero-top", -6.5, 2.0, lose)
            listOf(-6.5 to 0.0, -4.8 to -1.4, 0.0 to 1.5, 2.1 to 1.6, 5.5 to 0.0, 6.3 to 0.0).forEach { (x, y) -> kit("coin", x, y) }
            keepScore()
            kit("key", -6.5, -3.0)
            kit("key", 1.0, 3.0)
            door(-2.0, 0.0, 1.0, 1.6)
            door(4.0, 0.0, 1.0, 1.6)
            kit("checkpoint", -1.0, 0.0)
            ghost(-4.0, -2.5, 1.5)
            ghost(1.0, -2.8, 1.5)
            kit("heart", -1.0, 3.0)
            kit("gem", 7.0, -3.0)
            goal(kit("flag", 7.0, 0.0), cellar)

            open(cellar)
            room("stone-floor", "brick", -8.0, -4.0, 8.0, 4.0)
            tile("brick", -3.5, -4.0, -2.5, 1.0)
            tile("brick", 1.5, -1.0, 2.5, 4.0)
            tile("brick", 4.5, -4.0, 5.5, -0.8)
            tile("brick", 4.5, 0.8, 5.5, 4.0)
            hero("hero-top", -6.0, -2.5, lose)
            clock(CELLAR_SECONDS, "Time: ", listOf(Action.GoToScene(cellar)), lifeCost = true)
            listOf(-6.0 to 0.0, -4.5 to 2.5, 0.0 to 0.0, 3.5 to -1.2).forEach { (x, y) -> kit("coin", x, y) }
            keepScore()
            kit("checkpoint", -2.0, 2.5)
            kit("key", 0.0, 2.5)
            door(5.0, 0.0, 1.0, 1.6)
            ghost(-1.0, -2.5, 1.6)
            ghost(3.5, 3.0, 1.6)
            ghost(6.8, -3.0, 1.6)
            kit("heart", -6.0, 2.5)
            kit("gem", 7.0, 2.5)
            val chest = kit("chest", 7.0, 0.0)
            rule(
                chest,
                Rule(
                    Condition.Touching("player"),
                    actions = listOf(Action.PlaySound(SoundEffect(SoundPreset.PowerUp)), Action.GoToScene(win)),
                ),
            )

            finish(title, 3L)
        }

    /**
     * Gem Mine: a side-view dig. The Shaft has a ladder up a cliff; the Caverns a crate to push against a wall too high
     * to jump, spikes, a slime and a key for the tall door; the Flooded mine water, a plank, bats and the treasure chest.
     */
    fun gemMine(): Project =
        Recipe("Gem Mine").run {
            renameScene("Shaft")
            val shaft = sceneId
            val caverns = addScene("Caverns")
            val flooded = addScene("Flooded mine")
            completeTitle(
                0xFF4E342E,
                "Climb, push, jump. Find the treasure.",
                listOf(
                    "Left and Right walk; Jump jumps.",
                    "Hold Up on a ladder to climb.",
                    "Walk into a crate to push it,",
                    "then jump on it to climb.",
                    "Slimes, bats, spikes and water",
                    "each take a heart.",
                    "Falling costs a life.",
                    "The key opens the tall door.",
                ),
                listOf("Try this: paint a second", "ladder with the Kit."),
            )
            val title = firstScene()
            val win = ending("Mother lode", "Mother lode!", "The treasure is yours.", "Dig again", title, 0xFFF57F17)
            val lose = ending("Game over", "Game over", "The mine keeps its gems.", "Try again", title, 0xFF212121)

            open(shaft)
            box("Cave", 12.0, 0.0, 70.0, 30.0, 0xFF24180F, layer = -60)
            tile("dirt", -6.0, -8.0, 24.0, -6.0)
            tile("dirt", -6.0, 1.0, 7.0, 5.0)
            tile("dirt", 7.0, SHAFT_CLIFF, 13.0, 5.0)
            tile("dirt", 15.0, SHAFT_CLIFF, 24.0, 5.0)
            kit("ladder", SHAFT_LADDER, (SHAFT_CLIFF + 1.0) / 2)
            hero("hero-side", -3.0, 0.5, lose)
            listOf(-1.0, 1.0, 3.0).forEach { kit("coin", it, 0.4) }
            keepScore()
            kit("checkpoint", 8.5, SHAFT_CLIFF - 0.5)
            kit("gem", 10.5, SHAFT_CLIFF - 0.6)
            kit("gem", 14.0, SHAFT_CLIFF - 2.0)
            set(kit("slime", 17.0, SHAFT_CLIFF - 0.5), "gameplay:mover", "distance", 3.0)
            kit("gem", 19.5, SHAFT_CLIFF - 0.6)
            goal(kit("flag", 22.5, SHAFT_CLIFF - 0.5), caverns)

            open(caverns)
            box("Cave", 12.0, 0.0, 70.0, 30.0, 0xFF1F1A24, layer = -60)
            tile("dirt", -6.0, -7.0, 30.0, -5.0)
            tile("dirt", -6.0, 1.0, 30.0, 5.0)
            tile("brick", 10.0, -1.5, 11.5, 1.0)
            hero("hero-side", -3.0, 0.5, lose)
            listOf(0.0, 2.0, 6.0, 8.0).forEach { kit("coin", it, 0.4) }
            keepScore()
            kit("crate", 4.0, 0.5)
            kit("gem", 10.75, -2.1)
            kit("checkpoint", 13.0, 0.5)
            kit("spikes", CAVERN_EDGES.single() + 0.5, 0.5)
            set(kit("slime", 18.0, 0.5), "gameplay:mover", "distance", 3.0)
            kit("key", 21.5, 0.4)
            door(24.0, -0.5, 1.0, 3.0)
            kit("star", 26.0, 0.4)
            goal(kit("flag", 28.0, 0.5), flooded)

            open(flooded)
            box("Cave", 12.0, 0.0, 70.0, 30.0, 0xFF0D1B2A, layer = -60)
            tile("brick", -6.0, -7.0, 30.0, -5.0)
            for ((left, right) in listOf(-6.0 to 5.0, 7.0 to 13.0, 17.0 to 30.0)) tile("brick", left, 1.0, right, 5.0)
            for ((left, right) in listOf(5.0 to 7.0, 13.0 to 17.0)) tile("water", left, 1.0, right, 2.0)
            val plank = kit("plank", 15.0, 0.25)
            set(plank, "graphics:sprite", "width", 2.0)
            hero("hero-side", -3.0, 0.5, lose)
            listOf(0.0, 2.0, 9.0).forEach { kit("coin", it, 0.4) }
            keepScore()
            kit("checkpoint", 8.0, 0.5)
            kit("star", 15.0, -1.2)
            set(kit("bat", 10.0, -2.5), "gameplay:mover", "range", 3.0)
            set(kit("bat", 21.0, -2.5), "gameplay:mover", "range", 3.0)
            kit("key", 20.0, 0.4)
            door(23.0, -0.5, 1.0, 3.0)
            kit("gem", 25.0, 0.4)
            val chest = kit("chest", 27.0, 0.5)
            rule(
                chest,
                Rule(
                    Condition.Touching("player"),
                    actions = listOf(Action.PlaySound(SoundEffect(SoundPreset.PowerUp)), Action.GoToScene(win)),
                ),
            )

            finish(title, 3L)
        }

    /**
     * Village Errands: a top-down helping game. Villagers have lost their keys; the player picks each one up and walks it
     * back to a villager, who says thank you the first time. Two errands on the Farm, three at the Market and four in the
     * Festival square before its clock runs out; each level is a walk from left to right. Slimes and a crow take hearts.
     */
    fun villageErrands(): Project =
        Recipe("Village Errands").run {
            renameScene("Farm")
            val farm = sceneId
            val market = addScene("Market")
            val festival = addScene("Festival square")
            completeTitle(
                0xFF2E7D32,
                "Find the lost keys. Give them back.",
                listOf(
                    "Arrows walk around the village.",
                    "Pick up a lost key, then walk",
                    "to a villager to give it back.",
                    "Each errand adds 10 score.",
                    "Villagers say what they lost.",
                    "Slimes and crows take hearts.",
                    "The festival has a clock.",
                ),
                listOf("Try this: give a villager", "new words in their Say block."),
            )
            val title = firstScene()
            val win = ending("Festival", "Festival time!", "The whole village celebrates.", "Play again", title, 0xFFAD1457)
            val lose = ending("Game over", "Game over", "The festival is called off.", "Try again", title, 0xFF212121)

            open(farm)
            room("grass-floor", "fence", -8.0, -4.0, 8.0, 4.0)
            street(16.0)
            kit("house", -3.0, -2.5)
            kit("house", 4.5, -2.5)
            kit("pond", 1.0, 2.5)
            kit("tree", -7.2, -3.0)
            kit("tree", 7.0, 2.8)
            listOf(-5.5 to -2.0, 2.5 to -2.0, -6.0 to 2.5, 6.0 to 1.5).forEach { (x, y) -> kit("flowers", x, y) }
            val you = hero("hero-top", -7.0, 0.0, lose)
            rule(you, Rule(Condition.GameStarts, actions = listOf(Action.Say("You", "Keys are lying all over the street! Let's help."))))
            score()
            errand("Farmer Fern", -5.0, -3.0, "Is that my key on the path?", "My key! Now I can feed the hens.")
            errand("Miller Mo", 1.5, 4.5, "I dropped my key on the way home.", "Thank you! The mill can turn again.")
            slime(-1.0, -2.5, "updown", 5.0)
            errands(2, market)

            open(market)
            room("grass-floor", "fence", -8.0, -4.0, 8.0, 4.0)
            street(16.0)
            kit("house", -3.0, -2.5)
            kit("house", 1.5, 2.5)
            kit("house", 6.0, -2.5)
            kit("tree", 7.2, 3.0)
            listOf(-7.3 to 3.3, -5.5 to 2.5, 3.5 to -3.0).forEach { (x, y) -> kit("bush", x, y) }
            hero("hero-top", -7.0, 0.0, lose)
            score()
            errand("Baker Bo", -5.0, -3.0, "My shop key! Have you seen it?", "Fresh bread for everyone!")
            errand("Smith Sal", -0.5, 1.5, "I left my key on the street.", "Back to the forge. Thanks!")
            errand("Tailor Tam", 4.0, 6.0, "My key? Somewhere along here.", "Wonderful! The costumes are saved.")
            slime(-2.0, -2.5, "updown", 5.0)
            slime(2.75, -2.5, "updown", 5.0)
            set(kit("bat", 0.5, -3.0), "gameplay:mover", "range", 2.5)
            errands(3, festival)

            open(festival)
            room("grass-floor", "fence", -8.0, -4.0, 8.0, 4.0)
            street(16.0)
            kit("house", 0.5, -2.5)
            kit("tree", -7.3, -3.0)
            listOf(-5.0 to 2.8, -2.5 to -2.0, 5.0 to 2.0, 5.5 to -2.0, 0.0 to 2.8, -6.0 to -1.8, 3.0 to 2.8).forEach { (x, y) ->
                kit("flowers", x, y)
            }
            hero("hero-top", -7.0, 0.0, lose)
            clock(FESTIVAL_SECONDS, "Time: ", listOf(Action.GoToScene(festival)), lifeCost = true)
            score()
            errand("Mayor May", -5.5, -4.0, "The town hall key is lost!", "The festival can begin!")
            errand("Drummer Dee", -2.5, -1.0, "My drum box is locked tight.", "Boom, boom! Thank you!")
            errand("Cook Kit", 0.5, 2.0, "No key, no cake.", "Cake for the whole square!")
            errand("Juggler Jo", 3.5, 5.5, "My juggling balls are locked away.", "Watch this! Three at once!")
            slime(-3.25, -2.5, "updown", 5.0)
            slime(2.0, -2.5, "updown", 5.0)
            set(kit("bat", 1.75, -3.0), "gameplay:mover", "range", 2.5)
            errands(4, win)

            finish(title, 3L)
        }

    /**
     * Slime Stampede: grab every star on a fenced ranch while a herd of slimes stampedes back and forth along lanes, more
     * of them and faster each wave; a heart heals in waves 2 and 3. The last star of a wave moves on, and of the third wins.
     */
    fun slimeStampede(): Project =
        Recipe("Slime Stampede").run {
            renameScene("Wave 1")
            val waves = mutableListOf(sceneId)
            waves += addScene("Wave 2")
            waves += addScene("Wave 3")
            completeTitle(
                0xFF00695C,
                "Grab every star. Dodge the slimes.",
                listOf(
                    "Arrows move you around.",
                    "Slimes stampede up, down and",
                    "across the ranch. Each wave",
                    "has more of them, faster.",
                    "A slime takes a heart.",
                    "Each star adds 10 score.",
                    "No star left ends the wave.",
                    "A heart in waves 2 and 3 heals.",
                ),
                listOf("Try this: give a slime in", "Wave 1 a faster Mover."),
            )
            val title = firstScene()
            val win = ending("Champion", "Slime champion!", "Every star grabbed.", "Play again", title, 0xFF2E7D32)
            val lose = ending("Game over", "Game over", "The slimes won this time.", "Try again", title, 0xFF212121)
            waves.forEachIndexed { index, wave ->
                open(wave)
                val next = waves.getOrNull(index + 1) ?: win
                room("grass-floor", "fence", -ARENA_X, -ARENA_Y, ARENA_X, ARENA_Y)
                hero("hero-top", 0.0, 0.0, lose)
                // The whole ranch stays in view: the camera stays put instead of following.
                set(camera(), "gameplay:follow", "across", false)
                set(camera(), "gameplay:follow", "down", false)
                val waveLabel = label("Wave label", 0.0, 0.0, "Wave ${index + 1} of 3", 0.45)
                hud(waveLabel, 0.6, -3.3)
                // Grabbing the last star ends the wave.
                rule(
                    waveLabel,
                    Rule(
                        Condition.CountIs("star", Comparison.Equal, 0),
                        actions = listOf(Action.PlaySound(SoundEffect(SoundPreset.PowerUp)), Action.GoToScene(next)),
                    ),
                )
                STARS.take(STARS_FIRST + index).forEach { (x, y) -> kit("star", x, y) }
                keepScore()
                // The herd: slimes stampeding back and forth along lanes, more of them and faster each wave.
                for ((x, y, axis) in LANES.take(LANES_FIRST + index)) {
                    val slime = kit("slime-top", x, y)
                    set(slime, "gameplay:mover", "axis", axis)
                    set(slime, "gameplay:mover", "distance", if (axis == "across") 2 * ARENA_X - 1.0 else 2 * ARENA_Y - 1.0)
                    set(slime, "gameplay:mover", "speed", 1.8 + index * 0.4)
                }
                if (index > 0) kit("heart", -5.5, -3.0)
            }
            finish(title, 2L)
        }

    /** The scene first in the list: the title screen once it is added. */
    private fun Recipe.firstScene(): String =
        state.project.scenes
            .first()
            .id

    /** The open scene's camera. */
    private fun Recipe.camera(): String =
        state.scene.objects
            .first { it.component("graphics:camera") != null }
            .id

    /** Score kept across levels, in the camera where the kit puts it, for a level whose score comes from errands. */
    private fun Recipe.score() = hud(kept("Score", "score", 0.0, 0.0, "Score: ", 0, 0.6, true), -2.5, -4.0)

    /** A dirt path [width] units long across the middle of the scene: Village Errands' street. */
    private fun Recipe.street(width: Double) {
        val id = kit("path", 0.0, 0.0)
        set(id, "graphics:sprite", "width", width)
        set(id, "graphics:sprite", "height", 1.0)
    }

    /** A lost key on the street at x [key], then villager [name] at x [at], who asks for it and thanks the player. */
    private fun Recipe.errand(
        name: String,
        key: Double,
        at: Double,
        ask: String,
        thanks: String,
    ) {
        kit("key", key, 0.0)
        villager(name, at, 0.0, ask, thanks)
    }

    /** Puts text object [id] in the camera at ([x], [y]) in front of the level, so it stays on screen. */
    private fun Recipe.hud(
        id: String,
        x: Double,
        y: Double,
    ) {
        set(id, "graphics:text", "layer", 100L)
        ok(state.moveInto(id, camera()))
        set(id, "graphics:transform", "x", x)
        set(id, "graphics:transform", "y", y)
    }

    /** Kit tile [piece] stretched over the rectangle from ([left], [top]) to ([right], [bottom]). */
    private fun Recipe.tile(
        piece: String,
        left: Double,
        top: Double,
        right: Double,
        bottom: Double,
    ): String {
        val id = kit(piece, (left + right) / 2, (top + bottom) / 2)
        set(id, "graphics:sprite", "width", right - left)
        set(id, "graphics:sprite", "height", bottom - top)
        return id
    }

    /** A [floor] from ([left], [top]) to ([right], [bottom]) with a one-unit border of [wall] all round. */
    private fun Recipe.room(
        floor: String,
        wall: String,
        left: Double,
        top: Double,
        right: Double,
        bottom: Double,
    ) {
        tile(floor, left, top, right, bottom)
        tile(wall, left - 1, top - 1, right + 1, top)
        tile(wall, left - 1, bottom, right + 1, bottom + 1)
        tile(wall, left - 1, top, left, bottom)
        tile(wall, right, top, right + 1, bottom)
    }

    /** A kit door [width] × [height] centred at ([x], [y]): a wider doorway, or a door too tall to jump. */
    private fun Recipe.door(
        x: Double,
        y: Double,
        width: Double,
        height: Double,
    ): String {
        val id = kit("door", x, y)
        set(id, "graphics:sprite", "width", width)
        set(id, "graphics:sprite", "height", height)
        return id
    }

    /** A kit ghost at ([x], [y]) that chases at [speed] a player who comes within 3.5 units. */
    private fun Recipe.ghost(
        x: Double,
        y: Double,
        speed: Double,
    ) {
        val id = kit("ghost", x, y)
        set(id, "gameplay:mover", "speed", speed)
        set(id, "gameplay:mover", "range", 3.5)
    }

    /** A top-down slime patrolling [distance] units [axis] (`across` or `updown`) from ([x], [y]). */
    private fun Recipe.slime(
        x: Double,
        y: Double,
        axis: String,
        distance: Double,
    ) {
        val id = kit("slime-top", x, y)
        set(id, "gameplay:mover", "axis", axis)
        set(id, "gameplay:mover", "distance", distance)
        set(id, "gameplay:mover", "speed", 1.5)
    }

    /**
     * Two rules for when [condition] (and [alsoIf]) costs a life: the first takes one with [actions] except their "Go to
     * scene", the second then starts the level again with that "Go to scene", but only while a life is left. On the last
     * life the level does not restart for a moment first; the Lives label goes to Game over instead.
     */
    private fun costsALife(
        condition: Condition,
        alsoIf: List<Condition>,
        actions: List<Action>,
    ): List<Rule> {
        val left = Condition.NumberIs(Target.Tagged("lives"), Comparison.AtLeast, 1)
        val (restart, rest) = actions.partition { it is Action.GoToScene }
        return listOf(
            Rule(condition, alsoIf + left, listOf(Action.ChangeNumber(Target.Tagged("lives"), -1)) + rest),
            Rule(condition, alsoIf + left, restart),
        )
    }

    /**
     * Kit hero [piece] at ([x], [y]) with the kit's hearts, then Lives: running out of hearts or falling off the level
     * also takes a life, and the kept Lives label (in the camera) goes to scene [lose] at 0. Returns the hero.
     */
    private fun Recipe.hero(
        piece: String,
        x: Double,
        y: Double,
        lose: String,
    ): String {
        val hero = kit(piece, x, y)
        kit("hearts", 0.0, 0.0)
        val items =
            RuleBlocks.decompile(checkNotNull(state.scene.find(hero)).rules).flatMap { item ->
                val rule = (item as? RuleItem.Blocks)?.rule ?: return@flatMap listOf(item)
                if (rule.condition is Condition.HealthIs || rule.condition is Condition.LeftArea) {
                    costsALife(rule.condition, rule.alsoIf, rule.actions).map { RuleItem.Blocks(it) }
                } else {
                    listOf(item)
                }
            }
        state.setRuleItems(hero, items)
        val lives = kept("Lives", "lives", 0.0, 0.0, "Lives: ", LIVES, 0.6, true)
        hud(lives, -2.5, -3.3)
        rule(lives, Rule(Condition.NumberIs(Target.Self, Comparison.AtMost, 0), actions = listOf(Action.GoToScene(lose))))
        return hero
    }

    /**
     * The kit timer set to [seconds], shown after [prefix], doing [atZero] when it reaches 0; at the cost of a life when
     * [lifeCost].
     */
    private fun Recipe.clock(
        seconds: Long,
        prefix: String,
        atZero: List<Action>,
        lifeCost: Boolean = false,
    ) {
        val timer = kit("timer", 0.0, 0.0)
        set(timer, "gameplay:number", "number", seconds)
        set(timer, "graphics:text", "text", "$prefix$seconds")
        // A little right of the middle, so its hourglass clears a growing Score.
        set(timer, "graphics:transform", "x", 0.6)
        val zero = Condition.NumberIs(Target.Self, Comparison.Equal, 0)
        val ends = if (lifeCost) costsALife(zero, emptyList(), atZero) else listOf(Rule(zero, actions = atZero))
        val show = Rule(Condition.Always, actions = listOf(Action.ShowNumber(Target.Self, prefix)))
        state.setRuleItems(timer, (listOf(show) + ends).map { RuleItem.Blocks(it) })
    }

    /**
     * A kit villager called [name] who stands still, says [ask] the first time the player walks up without a key, and
     * takes a key back: Keys goes down, Score up by 10, an errand is done, and they say [thanks] and go.
     */
    private fun Recipe.villager(
        name: String,
        x: Double,
        y: Double,
        ask: String,
        thanks: String,
    ) {
        val id = kit("villager", x, y)
        ok(state.applyCatalog("rename_object", mapOf("scene" to sceneId, "object" to id, "name" to name)))
        takeAway(id, "gameplay:mover")
        give(id, "gameplay:number")
        val keys = Target.Tagged("keys")
        // The villager's number: 0 not met, 1 asked, 2 key given back.
        val talk =
            Rule(
                Condition.Touching("player"),
                listOf(Condition.NumberIs(keys, Comparison.Equal, 0), Condition.NumberIs(Target.Self, Comparison.Equal, 0)),
                listOf(Action.SetNumber(Target.Self, 1), Action.Say(name, ask)),
            )
        val thanked =
            Rule(
                Condition.Touching("player"),
                listOf(Condition.NumberIs(keys, Comparison.AtLeast, 1), Condition.NumberIs(Target.Self, Comparison.AtMost, 1)),
                listOf(
                    Action.ChangeNumber(keys, -1),
                    Action.ShowNumber(keys, "Keys: "),
                    Action.SetNumber(Target.Self, 2),
                    Action.ChangeNumber(Target.Tagged("score"), 10),
                    Action.ChangeNumber(Target.Tagged("errands"), -1),
                    Action.PlaySound(SoundEffect(SoundPreset.PowerUp)),
                    Action.Say(name, thanks),
                    // Off to get ready for the festival.
                    Action.ShowEffect(ScreenEffect.Burst(0xFFFFD54F, 12L)),
                    Action.RemoveSelf,
                ),
            )
        state.setRuleItems(id, listOf(RuleItem.Blocks(talk), RuleItem.Blocks(thanked)))
    }

    /** "Errands left", counting down from [count] in the camera; at 0 the game goes on to scene [next]. */
    private fun Recipe.errands(
        count: Long,
        next: String,
    ) {
        val id = place("Score", "Errands", 0.0, 0.0)
        set(id, "gameplay:tag", "tag", "errands")
        set(id, "gameplay:number", "number", count)
        set(id, "graphics:text", "text", "Errands left: $count")
        set(id, "graphics:text", "size", 0.45)
        hud(id, 0.6, -3.3)
        rule(id, Rule(Condition.Always, actions = listOf(Action.ShowNumber(Target.Self, "Errands left: "))))
        rule(
            id,
            Rule(
                Condition.NumberIs(Target.Self, Comparison.AtMost, 0),
                actions = listOf(Action.PlaySound(SoundEffect(SoundPreset.PowerUp)), Action.GoToScene(next)),
            ),
        )
    }

    /** An ending that shows the kept score; its button starts the next run with no score and [LIVES] lives. */
    private fun Recipe.ending(
        name: String,
        headline: String,
        message: String,
        button: String,
        back: String,
        color: Long,
    ): String {
        val id = endScene(name, headline, message, button, back, color)
        kept("Score", "score", 0.0, 0.8, "Score: ", 0, 0.5, true)
        kept("Lives", "lives", 0.0, 3.6, "Lives: ", LIVES, 0.4, false)
        rule(
            named("$button button"),
            Rule(
                Condition.Tapped,
                actions = listOf(Action.SetNumber(Target.Tagged("score"), 0), Action.SetNumber(Target.Tagged("lives"), LIVES)),
            ),
        )
        return id
    }

    /** The shop (an extra life as a test purchase, or one for 30 score), test ads every [adsEvery] scenes, back to [title]. */
    private fun Recipe.finish(
        title: String,
        adsEvery: Long,
    ): Project {
        open(
            state.project.scenes
                .single { it.name == "Shop" }
                .id,
        )
        kept("Score", "score", -1.6, -1.6, "Score: ", 0, 0.45, true)
        kept("Lives", "lives", 1.6, -1.6, "Lives: ", LIVES, 0.45, true)
        val life = box("Extra life", 0.0, 0.6, 4.4, 1.0, 0xFF5E35B1, tag = "extra-life")
        label("Extra life label", 0.0, 0.6, "Extra life: $0.49", 0.42)
        rule(life, Rule(Condition.Tapped, actions = listOf(Action.TestPurchase("Extra life", 49, Target.Tagged("lives"), 1))))
        val trade = box("Life for score", 0.0, 2.0, 4.4, 1.0, 0xFF2E7D32, tag = "life-for-score")
        label("Life for score label", 0.0, 2.0, "1 life: 30 score", 0.42)
        rule(
            trade,
            Rule(
                Condition.Tapped,
                listOf(Condition.NumberIs(Target.Tagged("score"), Comparison.AtLeast, 30)),
                listOf(Action.ChangeNumber(Target.Tagged("score"), -30), Action.ChangeNumber(Target.Tagged("lives"), 1)),
            ),
        )
        set(named("Shop text"), "graphics:text", "text", "Test purchases: no money is charged.")
        set(named("Shop text"), "graphics:text", "size", 0.45)
        set(named("Shop hint"), "graphics:text", "text", "Lives last the whole run.")
        open(title)
        ok(state.applyCatalog("set_ads", mapOf("banner" to true, "interstitial" to true, "every" to adsEvery)))
        return state.editor.saveSnapshot()
    }
}
