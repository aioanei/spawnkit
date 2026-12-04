package dev.spawnkit.player

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Comparison
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.DialogueLine
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleBlocks
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.gameplay.Target
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bundle C (#136) in players: lines wait for the player, and a checkpoint is where a restarted scene starts. */
class StoryPlayerTest {
    private val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val scene =
        editor.project.scenes
            .first()
            .id

    private fun add(
        name: String,
        x: Double,
        rules: List<Rule> = emptyList(),
        extra: List<ComponentDoc> = emptyList(),
    ) {
        val id =
            (
                editor.apply(
                    EditOperation.AddObject(
                        scene,
                        name,
                        components =
                            listOf(
                                ComponentDoc("graphics:transform", mapOf("x" to x, "y" to 0.0)),
                                ComponentDoc("graphics:shape"),
                                ComponentDoc("gameplay:tag", mapOf("tag" to name.lowercase())),
                            ) + extra,
                    ),
                ) as OperationResult.Applied
            ).createdIds.single()
        if (rules.isNotEmpty()) editor.apply(EditOperation.SetRules(scene, id, RuleBlocks.compile(rules)))
    }

    private fun PlaySession.tick(times: Int = 1) =
        repeat(times) {
            if (!paused) {
                scene.world.submitInput(nextInput())
                scene.world.step()
                afterTick()
            }
        }

    @Test
    fun linesShowOneAfterAnotherAndPlayWaits() {
        add("Sign", 0.0, listOf(Rule(Condition.GameStarts, actions = listOf(Action.Say("Sign", "Hello"), Action.Say("", "Bye")))))
        val session = engine.playSession(editor.project, scene)
        session.tick()
        assertEquals(DialogueLine("Sign", "Hello"), session.line)
        assertTrue(session.paused)
        val tick = session.scene.world.tick
        session.tick(10)
        assertEquals(tick, session.scene.world.tick, "the game waits while a line shows")
        session.press(StandardActions.JUMP, "keyboard")
        assertEquals(DialogueLine("", "Bye"), session.line, "Jump shows the next line")
        session.nextLine()
        assertNull(session.line)
        assertFalse(session.paused)
    }

    @Test
    fun aRestartedSceneStartsTheplayerAtTheCheckpoint() {
        add("Player", 0.0)
        add("Checkpoint", 5.0, listOf(Rule(Condition.GameStarts, actions = listOf(Action.SaveCheckpoint))))
        add("Lava", 9.0, listOf(Rule(Condition.AfterSeconds(1), actions = listOf(Action.GoToScene(scene)))))
        val session = engine.playSession(editor.project, scene)
        session.tick(61)
        assertEquals(1, session.sceneChanges, "the scene started again")
        val player = engine.gameplay.tagged(session.scene.world, "player").single()
        assertEquals(
            5.0,
            session.scene.world
                .get(player, engine.graphics.transform)!!
                .x,
        )
    }

    @Test
    fun aHeldJumpKeyClosesOneLineNotAll() {
        add("Sign", 0.0, listOf(Rule(Condition.GameStarts, actions = listOf(Action.Say("", "One"), Action.Say("", "Two")))))
        val session = engine.playSession(editor.project, scene)
        session.tick()
        session.press(StandardActions.JUMP, "keyboard")
        session.press(StandardActions.JUMP, "keyboard")
        session.press(StandardActions.JUMP, "keyboard")
        assertEquals(DialogueLine("", "Two"), session.line, "key repeats of a held Jump do not skip lines")
        session.release(StandardActions.JUMP, "keyboard")
        session.press(StandardActions.JUMP, "keyboard")
        assertNull(session.line, "a new press closes the next line")
        assertTrue(engine.actions.getValue(StandardActions.JUMP) !in session.nextInput().down, "the press that closed it is not a jump")
    }

    @Test
    fun aLineSaidAsTheSceneChangesIsShownInTheNextScene() {
        add("Flag", 0.0, listOf(Rule(Condition.GameStarts, actions = listOf(Action.Say("", "You win!"), Action.GoToScene(scene)))))
        val session = engine.playSession(editor.project, scene)
        session.tick()
        assertEquals(1, session.sceneChanges)
        assertEquals(DialogueLine("", "You win!"), session.line)
    }

    @Test
    fun aCheckpointRemembersItWasReachedWhenTheSceneStartsThere() {
        add("Player", 0.0)
        add(
            "Checkpoint",
            0.0,
            listOf(
                Rule(
                    Condition.Touching("player"),
                    listOf(Condition.NumberIs(Target.Self, Comparison.Equal, 0)),
                    listOf(Action.SetNumber(Target.Self, 1), Action.SaveCheckpoint),
                ),
            ),
            extra = listOf(ComponentDoc("gameplay:number")),
        )
        add("Lava", 9.0, listOf(Rule(Condition.AfterSeconds(1), actions = listOf(Action.GoToScene(scene)))))
        val session = engine.playSession(editor.project, scene)
        session.tick(61)
        assertEquals(1, session.sceneChanges, "the scene started again")
        val checkpoint = engine.gameplay.tagged(session.scene.world, "checkpoint").single()
        assertEquals(
            1L,
            session.scene.world
                .get(checkpoint, engine.gameplay.number)!!
                .value,
            "it does not celebrate again",
        )
    }
}
