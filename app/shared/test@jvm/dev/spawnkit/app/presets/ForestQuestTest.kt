package dev.spawnkit.app.presets

import dev.spawnkit.editing.SceneWorld
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.player.PlaySession
import dev.spawnkit.player.playSession
import dev.spawnkit.presets.GamePresets
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ForestQuestTest {
    private val engine = StandardEngine()
    private val project = GamePresets.all.single { it.id == "forest-quest" }.project()
    private val forest = project.scenes.single { it.name == "Forest" }

    @Test
    fun aScriptedWalkCollectsTheCoinsPushesTheCrateAndWins() {
        val session = engine.playSession(project, forest.id)
        val play = session.scene
        val crate = checkNotNull(play.entity(forest.objects.single { it.name == "Crate" }.id))
        val initialX = checkNotNull(play.world.get(crate, engine.graphics.transform)).x
        session.press(StandardActions.RIGHT, "script")
        repeat(150) { session.tick() }

        assertEquals("Win", project.scene(checkNotNull(session.sceneId))?.name)
        assertEquals(3L, score(play))
        assertTrue(checkNotNull(play.world.get(crate, engine.graphics.transform)).x > initialX + 1.0)
    }

    @Test
    fun anIdlePlayerNeverWins() {
        val session = engine.playSession(project, forest.id)
        repeat(30 * 60) { session.tick() }

        assertEquals(forest.id, session.sceneId)
        assertEquals(0L, score(session.scene))
    }

    private fun score(play: SceneWorld): Long {
        val label = engine.gameplay.tagged(play.world, "score").single()
        return checkNotNull(play.world.get(label, engine.gameplay.number)).value
    }

    private fun PlaySession.tick() {
        scene.world.submitInput(nextInput())
        scene.world.step()
        afterTick()
    }
}
