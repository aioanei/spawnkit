package dev.spawnkit.app.presets

import dev.spawnkit.editing.Project
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.player.PlaySession
import dev.spawnkit.player.playSession
import dev.spawnkit.presets.GamePresets
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * The four kit games (good_ideas #3) played by scripted players through the real play session, from the title to the
 * win scene, and lost: hearts, Lives kept across levels, checkpoints, clocks, keys and doors, ladders, crates, spawned
 * slimes, dialogue and the shop all behave as in the builder's Play and the exported players.
 */
class KitGamesTest {
    private val engine = StandardEngine()

    private inner class Bot(
        val project: Project,
        start: String = project.scenes.first().id,
    ) {
        val session: PlaySession = engine.playSession(project, start)
        var ticks = 0
            private set

        val sceneName: String get() = checkNotNull(project.scene(checkNotNull(session.sceneId))).name

        fun tick() {
            ticks++
            if (session.paused) return
            session.scene.world.submitInput(session.nextInput())
            session.scene.world.step()
            session.afterTick()
        }

        fun center(name: String): Pair<Double, Double>? {
            val scene = checkNotNull(project.scene(checkNotNull(session.sceneId)))
            val id = scene.objects.firstOrNull { it.name == name }?.id ?: return null
            val entity = session.scene.entity(id) ?: return null
            val box = engine.gameplay.bounds(session.scene.world, entity) ?: return null
            return (box.left + box.right) / 2 to (box.top + box.bottom) / 2
        }

        fun tap(name: String) {
            val (x, y) = assertNotNull(center(name), "$name is on $sceneName")
            session.pointerDown(1, x, y)
            tick()
            session.pointerUp(1)
            tick()
        }

        fun tagged(tag: String): List<Pair<Double, Double>> =
            engine.gameplay.tagged(session.scene.world, tag).mapNotNull { entity ->
                engine.gameplay.bounds(session.scene.world, entity)?.let { (it.left + it.right) / 2 to (it.top + it.bottom) / 2 }
            }

        fun hold(held: Set<String>) {
            for (action in ACTIONS) if (action in held) session.press(action, "bot") else session.release(action, "bot")
            tick()
        }

        fun number(tag: String): Long {
            val world = session.scene.world
            return engine.gameplay
                .tagged(world, tag)
                .firstOrNull()
                ?.let { world.get(it, engine.gameplay.number)?.value } ?: 0
        }

        /** Closes a line of dialogue when one is showing; true when it did. */
        fun closeLine(): Boolean {
            if (session.line == null) return false
            session.nextLine()
            tick()
            return true
        }

        /**
         * Walks a top-down game through the points of [routes] for each scene, in order, until a scene in [end]. After
         * the level starts again (at its checkpoint), it carries on from the point nearest to the player.
         */
        fun walk(
            routes: Map<String, List<Pair<Double, Double>>>,
            end: Set<String>,
            limit: Int,
        ): Walked {
            val seen = mutableListOf(sceneName)
            var restarts = 0
            var lines = 0
            var index = 0
            var changes = session.sceneChanges
            var best = 0L
            while (sceneName !in end && ticks < limit) {
                best = maxOf(best, number("score"))
                if (closeLine()) {
                    lines++
                    continue
                }
                val player = tagged("player").singleOrNull()
                if (player == null) {
                    hold(emptySet())
                    continue
                }
                val route = routes[sceneName] ?: error("The bot got lost on $sceneName")
                if (session.sceneChanges != changes) {
                    changes = session.sceneChanges
                    if (sceneName == seen.last()) {
                        restarts++
                        index = route.indices.minBy { abs(route[it].first - player.first) + abs(route[it].second - player.second) }
                    } else {
                        seen += sceneName
                        index = 0
                    }
                }
                val (x, y) = route[index]
                val held = mutableSetOf<String>()
                if (x - player.first > CLOSE) held += StandardActions.RIGHT
                if (x - player.first < -CLOSE) held += StandardActions.LEFT
                if (y - player.second > CLOSE) held += StandardActions.DOWN
                if (y - player.second < -CLOSE) held += StandardActions.UP
                if (held.isEmpty() && index < route.lastIndex) index++
                hold(held)
            }
            return Walked(seen, restarts, lines, best)
        }
    }

    /** What a scripted run went through: the scenes in order, level restarts, lines of dialogue and the best score. */
    private class Walked(
        val scenes: List<String>,
        val restarts: Int,
        val lines: Int,
        val best: Long,
    )

    private fun game(id: String) =
        GamePresets.all
            .single { it.id == id }
            .also { assertTrue(it.complete, "$id is a complete game") }
            .project()

    @Test
    fun aHauntedManorGuestEscapesTheCellar() {
        val bot = Bot(game("haunted-manor"))
        bot.tap("Play button")
        assertEquals("Hall", bot.sceneName)
        val run =
            bot.walk(
                mapOf("Hall" to KitGames.HALL_ROUTE, "Library" to KitGames.LIBRARY_ROUTE, "Cellar" to KitGames.CELLAR_ROUTE),
                setOf("Escaped", "Game over"),
                30_000,
            )
        assertEquals("Escaped", bot.sceneName, "after ${bot.ticks} moments on ${run.scenes.last()}, ${run.restarts} restarts")
        assertEquals(listOf("Hall", "Library", "Cellar"), run.scenes)
        assertTrue(run.lines > 0, "Mira spoke at the start")
        assertTrue(bot.number("score") > 0, "coins and gems were kept to the end: ${bot.number("score")}")
    }

    @Test
    fun theCellarClockEndsTheRunAndTryAgainStartsFresh() {
        val project = game("haunted-manor")
        val bot = Bot(project, project.scenes.single { it.name == "Cellar" }.id)
        while (bot.sceneName != "Game over" && bot.ticks < 12_000) if (!bot.closeLine()) bot.tick()
        assertEquals("Game over", bot.sceneName, "the idle guest runs out of time")
        val clock = (KitGames.CELLAR_SECONDS * 60).toInt()
        assertTrue(bot.ticks in KitGames.LIVES * clock..KitGames.LIVES * clock + 300, "three clocks: ${bot.ticks}")
        assertEquals(KitGames.LIVES.toInt(), bot.session.sceneChanges, "two restarts, then straight to Game over")
        bot.tap("Try again button")
        assertEquals("Title", bot.sceneName)
        bot.tap("Play button")
        assertEquals("Hall", bot.sceneName)
        assertEquals(KitGames.LIVES, bot.number("lives"), "Try again starts with every life")
        assertEquals(0L, bot.number("score"))
    }

    @Test
    fun aGemMinerClimbsPushesAndFindsTheTreasure() {
        val bot = Bot(game("gem-mine"))
        bot.tap("Play button")
        assertEquals("Shaft", bot.sceneName)
        val edges = mapOf("Shaft" to KitGames.SHAFT_EDGES, "Caverns" to KitGames.CAVERN_EDGES, "Flooded mine" to KitGames.FLOODED_EDGES)
        val seen = mutableListOf(bot.sceneName)
        var changes = bot.session.sceneChanges
        var restarts = 0
        var climbed = false
        var press = false
        val recent = ArrayDeque<Double>()
        var best = 0L
        while (bot.sceneName !in setOf("Mother lode", "Game over") && bot.ticks < 30_000) {
            best = maxOf(best, bot.number("score"))
            if (bot.closeLine()) continue
            if (bot.session.sceneChanges != changes) {
                changes = bot.session.sceneChanges
                if (bot.sceneName == seen.last()) restarts++ else seen += bot.sceneName
                recent.clear()
            }
            val world = bot.session.scene.world
            val hero = engine.gameplay.tagged(world, "player").singleOrNull()
            if (hero == null) {
                bot.hold(emptySet())
                continue
            }
            val (x, y) = bot.tagged("player").single()
            val grounded = world.get(hero, engine.gameplay.body)?.onGround == true
            val held = mutableSetOf(StandardActions.RIGHT)
            val ladder = KitGames.SHAFT_LADDER
            if (bot.sceneName == "Shaft" && x in ladder - 0.9..ladder + 0.5 && y > KitGames.SHAFT_CLIFF - 0.45) {
                // Hold Up on the ladder until the hero is up the cliff.
                held += StandardActions.UP
                climbed = true
            } else {
                recent.addLast(x)
                if (recent.size > STUCK) recent.removeFirst()
                val stuck = recent.size == STUCK && abs(recent.last() - recent.first()) < 0.05
                val atEdge = edges.getValue(bot.sceneName).any { x in it - 0.9..it - 0.3 }
                press = !press
                if (grounded && press && (atEdge || stuck)) held += StandardActions.JUMP
            }
            bot.hold(held)
        }
        assertEquals("Mother lode", bot.sceneName, "after ${bot.ticks} moments on ${seen.last()}, $restarts restarts")
        assertEquals(listOf("Shaft", "Caverns", "Flooded mine"), seen)
        assertTrue(climbed, "the ladder was climbed")
        assertTrue(best >= 20, "gems and stars were kept across the mines: $best")
    }

    @Test
    fun aMinerWhoNeverJumpsDrownsEveryLife() {
        val project = game("gem-mine")
        val bot = Bot(project, project.scenes.single { it.name == "Flooded mine" }.id)
        while (bot.sceneName != "Game over" && bot.ticks < 10_000) bot.hold(setOf(StandardActions.RIGHT))
        assertEquals("Game over", bot.sceneName)
    }

    @Test
    fun anExtraLifeBoughtInTheShopCarriesIntoTheMine() {
        val bot = Bot(game("gem-mine"))
        bot.tap("Shop button")
        bot.tap("Extra life")
        assertEquals(
            "Extra life",
            bot.session
                .completePurchase(buy = true)
                ?.action
                ?.product,
        )
        bot.tick()
        bot.tap("Back button")
        bot.tap("Play button")
        assertEquals("Shaft", bot.sceneName)
        assertEquals(KitGames.LIVES + 1, bot.number("lives"))
    }

    @Test
    fun aVillageHelperReturnsEveryKeyBeforeTheFestival() {
        val bot = Bot(game("village-errands"))
        bot.tap("Play button")
        assertEquals("Farm", bot.sceneName)
        val run =
            bot.walk(
                mapOf("Farm" to KitGames.FARM_ROUTE, "Market" to KitGames.MARKET_ROUTE, "Festival square" to KitGames.FESTIVAL_ROUTE),
                setOf("Festival", "Game over"),
                40_000,
            )
        assertEquals("Festival", bot.sceneName, "after ${bot.ticks} moments on ${run.scenes.last()}, ${run.restarts} restarts")
        assertEquals(listOf("Farm", "Market", "Festival square"), run.scenes)
        // The opening line, then a thank-you for each of the nine keys; the last one shows over the Festival scene.
        assertTrue(run.lines >= 9, "villagers said thank you: ${run.lines} lines")
        assertEquals("Juggler Jo", bot.session.line?.speaker, "the last villager thanks the player at the festival")
        assertTrue(bot.number("score") >= 90, "ten score per errand, kept to the end: ${bot.number("score")}")
    }

    @Test
    fun anIdleHelperMissesTheFestival() {
        val project = game("village-errands")
        val bot = Bot(project, project.scenes.single { it.name == "Festival square" }.id)
        while (bot.sceneName != "Game over" && bot.ticks < 15_000) if (!bot.closeLine()) bot.tick()
        assertEquals("Game over", bot.sceneName)
    }

    @Test
    fun aSlimeDodgerSurvivesThreeWaves() {
        val bot = Bot(game("slime-stampede"))
        bot.tap("Play button")
        assertEquals("Wave 1", bot.sceneName)
        val seen = mutableListOf(bot.sceneName)
        var changes = bot.session.sceneChanges
        var restarts = 0
        var previous = emptyList<Pair<Double, Double>>()
        var best = 0L
        while (bot.sceneName !in setOf("Champion", "Game over") && bot.ticks < 20_000) {
            best = maxOf(best, bot.number("score"))
            if (bot.closeLine()) continue
            if (bot.session.sceneChanges != changes) {
                changes = bot.session.sceneChanges
                if (bot.sceneName == seen.last()) restarts++ else seen += bot.sceneName
                previous = emptyList()
            }
            val player = bot.tagged("player").singleOrNull()
            if (player == null) {
                bot.hold(emptySet())
                continue
            }
            val slimes = bot.tagged("enemy")
            val (wx, wy) = dodge(player, slimes, previous) ?: toward(player, bot.tagged("star"))
            previous = slimes
            val held = mutableSetOf<String>()
            if (wx > 0.05) held += StandardActions.RIGHT
            if (wx < -0.05) held += StandardActions.LEFT
            if (wy > 0.05) held += StandardActions.DOWN
            if (wy < -0.05) held += StandardActions.UP
            bot.hold(held)
        }
        assertEquals("Champion", bot.sceneName, "after ${bot.ticks} moments on ${seen.last()}, $restarts restarts")
        assertEquals(listOf("Wave 1", "Wave 2", "Wave 3"), seen)
        assertTrue(best > 0, "stars added to the kept score: $best")
    }

    @Test
    fun aSlimeDodgerWhoStandsStillIsStampeded() {
        val bot = Bot(game("slime-stampede"))
        bot.tap("Play button")
        while (bot.sceneName != "Game over" && bot.ticks < 20_000) bot.tick()
        assertEquals("Game over", bot.sceneName)
    }

    /**
     * Which way to step from [player] to get out of the way of the slimes, each moving in a straight line (seen from
     * where they were a moment ago, [previous]): across a slime's path, away from its row or column. `null` when none
     * is coming.
     */
    private fun dodge(
        player: Pair<Double, Double>,
        slimes: List<Pair<Double, Double>>,
        previous: List<Pair<Double, Double>>,
    ): Pair<Double, Double>? {
        var wx = 0.0
        var wy = 0.0
        for (slime in slimes) {
            val before = previous.minByOrNull { abs(it.first - slime.first) + abs(it.second - slime.second) } ?: continue
            val vx = slime.first - before.first
            val vy = slime.second - before.second
            val speed = abs(vx) + abs(vy)
            if (speed < 1e-6 || speed > 0.5) continue
            val across = abs(vx) > abs(vy)
            val ahead = if (across) (player.first - slime.first) * sign(vx) else (player.second - slime.second) * sign(vy)
            val gap = if (across) player.second - slime.second else player.first - slime.first
            if (ahead < -1.2 || ahead > 5.0 || abs(gap) > 1.4) continue
            val weight = 1.0 / ahead.coerceAtLeast(0.3)
            // Step away from the slime's line; at a wall, cross the line the other way instead.
            val position = if (across) player.second else player.first
            val limit = if (across) KitGames.ARENA_Y - 0.9 else KitGames.ARENA_X - 0.9
            var away = if (gap >= 0.0) 1.0 else -1.0
            if (abs(position) > limit && sign(position) == away) away = -away
            if (across) wy += away * weight else wx += away * weight
        }
        // Any slime right beside the player: step straight away from it.
        for (slime in slimes) {
            val dx = player.first - slime.first
            val dy = player.second - slime.second
            if (abs(dx) < 1.5 && abs(dy) < 1.5) {
                if (abs(dx) > abs(dy)) wx += 2.0 * sign(dx) else wy += 2.0 * sign(dy)
            }
        }
        return if (wx == 0.0 && wy == 0.0) null else wx to wy
    }

    /** Towards the nearest star, or back to the middle of the arena when there is none. */
    private fun toward(
        player: Pair<Double, Double>,
        stars: List<Pair<Double, Double>>,
    ): Pair<Double, Double> {
        val target = stars.minByOrNull { abs(it.first - player.first) + abs(it.second - player.second) } ?: (0.0 to 0.0)
        return (target.first - player.first) to (target.second - player.second)
    }

    private fun sign(value: Double) = if (value < 0.0) -1.0 else 1.0

    private companion object {
        val ACTIONS = listOf(StandardActions.LEFT, StandardActions.RIGHT, StandardActions.UP, StandardActions.DOWN, StandardActions.JUMP)
        const val CLOSE = 0.1
        const val STUCK = 10
    }
}
