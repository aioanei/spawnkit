package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Bundle C (#136) in the engine: After N seconds, countdowns, Say and checkpoints. */
class StoryTest : PlayHarness() {
    @Test
    fun theNewBlocksRoundTripAndDescribeThemselves() {
        val rule =
            Rule(
                Condition.AfterSeconds(3),
                actions = listOf(Action.Say("Villager", "Hello!"), Action.Say("", "The door creaks."), Action.SaveCheckpoint),
            )
        assertEquals(listOf(RuleItem.Blocks(rule)), RuleBlocks.decompile(RuleBlocks.compile(listOf(rule))))
        assertEquals("After 3 seconds", RuleBlocks.describe(rule.condition))
        assertEquals(
            listOf("Villager says \"Hello!\"", "Say \"The door creaks.\"", "Save a checkpoint here"),
            rule.actions.map { RuleBlocks.describe(it) },
        )
        val starts = Rule(Condition.GameStarts, actions = listOf(Action.RemoveSelf))
        assertEquals(listOf(RuleItem.Blocks(starts)), RuleBlocks.decompile(RuleBlocks.compile(listOf(starts))), "Game starts stays itself")
    }

    @Test
    fun afterSecondsIsTrueOnceAtThatMoment() {
        add(
            "Gate",
            0.0,
            0.0,
            extra = listOf(ComponentDoc("gameplay:number")),
            rules = listOf(Rule(Condition.AfterSeconds(2), actions = listOf(Action.ChangeNumber(Target.Self, 1)))),
        )
        val played = play()
        played.tick(119)
        assertEquals(0L, played.world.get(played.the("gate"), engine.gameplay.number)!!.value)
        played.tick()
        assertEquals(1L, played.world.get(played.the("gate"), engine.gameplay.number)!!.value)
        played.tick(300)
        assertEquals(1L, played.world.get(played.the("gate"), engine.gameplay.number)!!.value)
    }

    @Test
    fun aCountdownStepsDownToZeroAndStops() {
        add(
            "Clock",
            0.0,
            0.0,
            extra =
                listOf(
                    ComponentDoc("gameplay:number", mapOf("number" to 3L)),
                    ComponentDoc("gameplay:countdown", mapOf("seconds" to 0.5)),
                ),
        )
        val played = play()

        fun value() = played.world.get(played.the("clock"), engine.gameplay.number)!!.value
        played.tick(30)
        assertEquals(2L, value())
        played.tick(60)
        assertEquals(0L, value())
        played.tick(120)
        assertEquals(0L, value(), "it stops at 0")
    }

    @Test
    fun linesAndCheckpointsReachPlayers() {
        add(
            "Sign",
            4.0,
            -1.0,
            rules =
                listOf(
                    Rule(
                        Condition.GameStarts,
                        actions = listOf(Action.Say("Sign", "Welcome"), Action.Say("Sign", "Mind the gap"), Action.SaveCheckpoint),
                    ),
                ),
        )
        val played = play()
        played.tick()
        val requests = engine.takeRequests(played.world)
        assertEquals(listOf(DialogueLine("Sign", "Welcome"), DialogueLine("Sign", "Mind the gap")), requests.lines)
        assertEquals(4.0 to -1.0, requests.checkpoint)
        assertNull(engine.takeRequests(played.world).checkpoint)
    }
}
