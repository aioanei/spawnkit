package dev.spawnkit.gameplay.kit

import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.buildSceneWorld
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.RuleBlocks
import dev.spawnkit.gameplay.RuleItem
import dev.spawnkit.gameplay.StandardEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Story kit pieces (#136): the door, the checkpoint, the timer and the talking villager. */
class KitStoryTest {
    private val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val scene =
        editor.project.scenes
            .first()
            .id

    private fun put(
        piece: String,
        x: Double = 0.0,
        y: Double = 0.0,
    ) = assertIs<OperationResult.Applied>(
        editor.apply(
            engine.operations.build(
                "add_kit_piece",
                mapOf("scene" to scene, "piece" to piece, "x" to x, "y" to y),
                editor.catalogContext(),
            ),
        ),
    )

    private fun play() = buildSceneWorld(engine.runtime, engine.playProject(editor.project), scene, engine.programs)

    @Test
    fun aKeyOpensTheDoorAndIsUsedUp() {
        put("hero-top", 0.0, 0.0)
        put("key", 1.0, 0.0)
        put("door", 3.0, 0.0)
        val play = play()
        val right = engine.actions.getValue(dev.spawnkit.gameplay.StandardActions.RIGHT)
        repeat(120) {
            play.world.submitInput(dev.spawnkit.runtime.InputFrame(down = setOf(right)))
            play.world.step()
        }
        assertTrue(engine.gameplay.tagged(play.world, "door").isEmpty(), "the door opened")
        val keys = engine.gameplay.tagged(play.world, "keys").single()
        assertEquals(0L, play.world.get(keys, engine.gameplay.number)!!.value, "the key was used")
    }

    @Test
    fun withoutAKeyTheDoorStaysShut() {
        put("hero-top", 0.0, 0.0)
        put("door", 2.0, 0.0)
        val play = play()
        val right = engine.actions.getValue(dev.spawnkit.gameplay.StandardActions.RIGHT)
        repeat(120) {
            play.world.submitInput(dev.spawnkit.runtime.InputFrame(down = setOf(right)))
            play.world.step()
        }
        assertEquals(1, engine.gameplay.tagged(play.world, "door").size)
        val hero = engine.gameplay.tagged(play.world, "player").single()
        assertTrue(play.world.get(hero, engine.graphics.transform)!!.x < 1.1, "the hero is stopped by the door")
    }

    @Test
    fun theTimerCountsDownAndStartsTheSceneOverAtZero() {
        put("timer")
        val play = play()
        var restarted: String? = null
        repeat(30 * 60 + 2) {
            play.world.step()
            restarted = restarted ?: engine.takeRequests(play.world).scene
        }
        assertEquals(scene, restarted)
        val timer = engine.gameplay.tagged(play.world, "time").single()
        assertEquals("Time: 0", play.world.get(timer, engine.graphics.text)!!.text)
    }

    @Test
    fun theVillagerTalksAndTheCheckpointSaves() {
        put("villager")
        put("checkpoint", 4.0, 0.0)
        val villager =
            editor.project
                .scene(scene)!!
                .objects
                .first { it.name == "Villager" }
        val said = RuleBlocks.decompile(villager.rules).flatMap { (it as RuleItem.Blocks).rule.actions }
        assertTrue(said.single() is Action.Say)
        val checkpoint =
            editor.project
                .scene(scene)!!
                .objects
                .first { it.name == "Checkpoint" }
        assertTrue(Action.SaveCheckpoint in RuleBlocks.decompile(checkpoint.rules).flatMap { (it as RuleItem.Blocks).rule.actions })
    }
}
