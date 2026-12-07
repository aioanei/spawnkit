package dev.spawnkit.gameplay

import dev.spawnkit.editing.Project
import dev.spawnkit.editing.SceneDoc
import dev.spawnkit.editing.buildSceneWorld
import dev.spawnkit.runtime.EntityHandle
import dev.spawnkit.runtime.InputFrame
import dev.spawnkit.runtime.World
import dev.spawnkit.runtime.WorldSnapshot
import kotlin.math.floor

/**
 * Whether a scene can be finished (#9): a headless search, in the real engine, for inputs that make a rule take the
 * player to another scene, such as touching a flag or an open door. The player is the object tagged `player`.
 *
 * The search plays short moves from the start (walk, jump while walking, jump in place, climb, wait), saving the world
 * after each one, and tries every move again from the most promising new place first: the one farthest to the right,
 * where goals usually are. Only the keys the scene reads are tried ([InputUse]). Places are told apart by the player's
 * position on a half-unit grid, whether it stands on something, how many objects remain (collecting a coin opens the
 * same ground up again) and where solids are, so a moving platform or a pushed crate makes a new place (waiting for a
 * lift is progress). A move
 * that starts the scene over (a fall, a hazard, no hearts left) ends that branch.
 *
 * Moves have fixed lengths, so a path that needs finer steering, such as a narrow maze whose walls restart the scene,
 * can be missed: [Report.Stuck] means no way was found, not that none exists.
 */
public object Reachability {
    /** What the search found for one scene. */
    public sealed interface Report {
        /** A rule takes the player to scene [sceneId] after [moves], by name ("Right", "Jump right"...). */
        public data class Finishable(
            /** The scene the player reaches. */
            public val sceneId: String,
            /** The moves that get there, in order. */
            public val moves: List<String>,
        ) : Report

        /** No move sequence within the search's limits took the player to another scene. */
        public data class Stuck(
            /** The farthest point to the right where the player stood, as world x and y. */
            public val farthest: Pair<Double, Double>,
            /** How many distinct places the search tried. */
            public val explored: Int,
        ) : Report

        /** The scene has no player to steer, such as a title screen played by tapping. */
        public data object NoPlayer : Report

        /** No rule of the scene goes to another scene, so there is nothing to finish, as in a one-scene sandbox. */
        public data object NoExit : Report
    }

    /** One move the search tries: actions held for some moments, the first of which releases everything. */
    private class Move(
        val name: String,
        val held: Set<String>,
        val ticks: Int,
    )

    private val allMoves =
        listOf(
            Move("Right", setOf(StandardActions.RIGHT), WALK),
            Move("Jump right", setOf(StandardActions.JUMP, StandardActions.RIGHT), JUMP),
            Move("Up", setOf(StandardActions.UP), WALK),
            Move("Left", setOf(StandardActions.LEFT), WALK),
            Move("Jump left", setOf(StandardActions.JUMP, StandardActions.LEFT), JUMP),
            Move("Down", setOf(StandardActions.DOWN), WALK),
            Move("Jump", setOf(StandardActions.JUMP), JUMP),
            Move("Wait", emptySet(), WALK),
        )

    private class Place(
        val snapshot: WorldSnapshot,
        val path: List<String>,
        val x: Double,
    )

    /**
     * Searches scene [sceneId] of [project] with [engine], trying at most [maxPlaces] distinct places. Larger limits
     * explore further at the cost of time.
     */
    public fun check(
        engine: StandardEngine,
        project: Project,
        sceneId: String,
        maxPlaces: Int = DEFAULT_PLACES,
    ): Report {
        val played = engine.playProject(project)
        val scene = requireNotNull(played.scene(sceneId)) { "Unknown scene '$sceneId'" }
        val start = buildSceneWorld(engine.runtime, played, sceneId, engine.programs).world
        if (player(engine, start) == null) return Report.NoPlayer
        if (!hasExit(scene)) return Report.NoExit
        val keys = InputUse.actions(scene)
        val moves = allMoves.filter { move -> keys == null || move.held.all { it in keys } }
        val seen = mutableSetOf(key(engine, start))
        val open = mutableListOf(Place(start.snapshot(), emptyList(), position(engine, start).first))
        var farthest = position(engine, start)
        while (open.isNotEmpty() && seen.size <= maxPlaces) {
            // Most promising first: farthest right, then fewest moves.
            val best = open.indices.maxWith(compareBy<Int> { open[it].x }.thenByDescending { open[it].path.size })
            val place = open.removeAt(best)
            for (move in moves) {
                val world = engine.runtime.restore(place.snapshot)
                val next = play(engine, project, sceneId, world, move)
                when {
                    next == null -> {
                        val at = position(engine, world)
                        // Only where the player stands counts as progress: a fall into a pit is not.
                        if (grounded(engine, world) && at.first > farthest.first) farthest = at
                        if (seen.add(key(engine, world))) open += Place(world.snapshot(), place.path + move.name, at.first)
                    }

                    next != sceneId -> {
                        return Report.Finishable(next, place.path + move.name)
                    }
                }
            }
        }
        return Report.Stuck(farthest, seen.size)
    }

    /** Plays [move]; returns the scene a rule asked for ([sceneId] when the scene starts over), or `null`. */
    private fun play(
        engine: StandardEngine,
        project: Project,
        sceneId: String,
        world: World,
        move: Move,
    ): String? {
        val held = move.held.mapNotNull(engine.actions::get).toSet()
        repeat(move.ticks) { tick ->
            // Release for one moment first, so a jump at the start of the move is a fresh press.
            world.submitInput(InputFrame(down = if (tick == 0) emptySet() else held))
            world.step()
            engine.handleRequests(world, project, sceneId)?.let { return it }
            if (player(engine, world) == null) return sceneId
        }
        return null
    }

    private fun player(
        engine: StandardEngine,
        world: World,
    ): EntityHandle? = engine.gameplay.tagged(world, PLAYER).firstOrNull()

    private fun position(
        engine: StandardEngine,
        world: World,
    ): Pair<Double, Double> = player(engine, world)?.let { engine.position(world, it) } ?: (0.0 to 0.0)

    /** Whether the player stands on something; a player without a body, as in top-down games, always does. */
    private fun grounded(
        engine: StandardEngine,
        world: World,
    ): Boolean = player(engine, world)?.let { world.get(it, engine.gameplay.body)?.onGround ?: true } == true

    private fun key(
        engine: StandardEngine,
        world: World,
    ): List<Long> {
        val (x, y) = position(engine, world)
        val key = mutableListOf(cell(x), cell(y), if (grounded(engine, world)) 1L else 0L, world.entityCount.toLong())
        // Moving platforms and pushable crates change what the player can reach, so solids' places count too. A platform
        // may move by its rules, so every solid counts; those that never move add the same values to every place.
        for (entity in world.entities(engine.gameplay.solid)) {
            val (sx, sy) = engine.position(world, entity)
            key += cell(sx)
            key += cell(sy)
        }
        return key
    }

    /**
     * [report] in the creator's words, as the builder and `check_game` show it, naming scenes with [sceneName]; `null`
     * for a scene without a player.
     */
    public fun describe(
        report: Report,
        sceneName: (String) -> String,
    ): String? =
        when (report) {
            is Report.Finishable -> {
                val count = report.moves.size
                "Can be finished: the player reaches ${sceneName(report.sceneId)} in $count ${if (count == 1) "move" else "moves"}."
            }

            is Report.Stuck -> {
                "No way to finish was found: the player got as far as x = ${round1(report.farthest.first)} after trying " +
                    "${report.explored} places. Look at the gaps, ledges and doors past there."
            }

            Report.NoPlayer, Report.NoExit -> {
                null
            }
        }

    /**
     * Whether a rule of [scene] may go to another scene: a "Go to scene" block naming a different scene (one naming
     * this scene starts it over), or an advanced rule, which might.
     */
    private fun hasExit(scene: SceneDoc): Boolean =
        scene.objects.any { obj ->
            RuleBlocks.decompile(obj.rules).any { item ->
                item !is RuleItem.Blocks || item.rule.actions.any { it is Action.GoToScene && it.sceneId != scene.id }
            }
        }

    private fun round1(value: Double): String {
        val tenths = floor(value * 10 + 0.5).toLong()
        val text = (tenths / 10.0).toString()
        return if (text.endsWith(".0")) text.dropLast(2) else text
    }

    private fun cell(value: Double): Long = floor(value * 2).toLong()

    private const val PLAYER = "player"

    /** Moments in a walking or waiting move: a quarter of a second. */
    private const val WALK = 15

    /** Moments in a jumping move: long enough to land again. */
    private const val JUMP = 30

    /** Places tried by default: enough for the preset games' levels. */
    public const val DEFAULT_PLACES: Int = 3000
}
