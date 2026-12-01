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
        val crate = checkNotNull(play.entity(forest.objects.single { it.name == "Top-down crate" }.id))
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

    @Test
    fun theCrateBlocksThePathUntilItIsPushed() {
        val fences = forest.objects.filter { it.name.startsWith("Fence") }.map { it.component("graphics:transform")!!.values }
        assertTrue(mapOf("x" to 2.5, "y" to 1.0) in fences && mapOf("x" to 2.5, "y" to 3.0) in fences, "fences line the path")
        val session = engine.playSession(project, forest.id)
        val world = session.scene.world
        val hero = checkNotNull(session.scene.entity(forest.objects.single { it.name == "Top-down hero" }.id))
        // Round the crate, above the path beside the flag: walking down, the fence stops the hero.
        world.set(hero, engine.graphics.transform, checkNotNull(world.get(hero, engine.graphics.transform)).copy(x = 2.0, y = -0.5))
        session.press(StandardActions.DOWN, "script")
        repeat(30) { session.tick() }

        assertEquals(forest.id, session.sceneId, "the flag cannot be reached round the crate")
        assertEquals(0.0, checkNotNull(world.get(hero, engine.graphics.transform)).y, 1e-9, "the fence stops the hero")
    }

    @Test
    fun theWanderingVillagerNeverShovesTheHero() {
        val heroId = forest.objects.single { it.name == "Top-down hero" }.id
        val villager = forest.objects.single { it.name == "Villager" }.id
        for ((x, y) in listOf(-3.5 to 2.0, -3.5 to 0.5)) {
            val session = engine.playSession(project, forest.id)
            val world = session.scene.world
            val hero = checkNotNull(session.scene.entity(heroId))
            world.set(hero, engine.graphics.transform, checkNotNull(world.get(hero, engine.graphics.transform)).copy(x = x, y = y))
            repeat(60 * 60) { tick ->
                session.tick()
                val at = checkNotNull(world.get(hero, engine.graphics.transform))
                assertEquals(x to y, at.x to at.y, "the idle hero at ($x, $y) was moved on tick $tick")
            }
            assertTrue(world.isAlive(checkNotNull(session.scene.entity(villager))))
        }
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
