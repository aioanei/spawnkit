package dev.spawnkit.app.presets

import dev.spawnkit.gameplay.Reachability
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.presets.GamePresets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

/**
 * The reachability check (#9) plays every level of the preset games played with keys to its end, in the real engine,
 * and finds the scene each one leads to. Title screens and other tapped scenes have no player and are skipped.
 */
class PresetReachabilityTest {
    private val engine = StandardEngine()

    private val expected =
        mapOf(
            "coin-dash" to mapOf("Level" to "You win"),
            "maze-run" to mapOf("Maze" to "You escaped"),
            "pixel-peaks" to mapOf("Meadow" to "Night", "Night" to "Summit"),
            "haunted-manor" to mapOf("Hall" to "Library", "Library" to "Cellar", "Cellar" to "Escaped"),
            "gem-mine" to mapOf("Shaft" to "Caverns", "Caverns" to "Flooded mine", "Flooded mine" to "Mother lode"),
            "village-errands" to mapOf("Farm" to "Market", "Market" to "Festival square", "Festival square" to "Festival"),
            "slime-stampede" to mapOf("Wave 1" to "Wave 2", "Wave 2" to "Wave 3", "Wave 3" to "Champion"),
            "sky-hopper" to mapOf("Level 1" to "Level 2", "Level 2" to "Level 3", "Level 3" to "Sky champion"),
            "forest-quest" to mapOf("Forest" to "Win"),
        )

    @Test
    fun everyKeyboardLevelLeadsToTheNextScene() {
        for ((id, levels) in expected) {
            val project = GamePresets.all.single { it.id == id }.project()
            for ((level, next) in levels) {
                val scene = project.scenes.single { it.name == level }
                val report = assertIs<Reachability.Report.Finishable>(Reachability.check(engine, project, scene.id), "$id / $level")
                assertEquals(next, project.scene(report.sceneId)?.name, "$id / $level leads to $next")
            }
        }
    }

    @Test
    fun aDodgeGameShowsWhereTheWayOutLeads() {
        val project = GamePresets.all.single { it.id == "npc-dodge" }.project()
        val dodge = project.scenes.single { it.name == "Dodge" }
        val report = assertIs<Reachability.Report.Finishable>(Reachability.check(engine, project, dodge.id))
        // Surviving takes the whole countdown; the quickest way out the search finds is being caught, and it says so.
        val words = Reachability.describe(report) { project.scene(it)?.name ?: it }
        assertEquals("Can be finished: the player reaches You got NPC'd in ${report.moves.size} moves.", words)
    }
}
