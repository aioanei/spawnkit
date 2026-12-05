package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.editing.SceneDoc
import dev.spawnkit.program.Expr
import dev.spawnkit.program.Handler
import dev.spawnkit.program.SourceRef
import dev.spawnkit.program.Stmt
import dev.spawnkit.program.TextValue
import dev.spawnkit.program.Trigger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class InputUseTest {
    private val left = StandardActions.LEFT
    private val right = StandardActions.RIGHT
    private val up = StandardActions.UP
    private val down = StandardActions.DOWN
    private val jump = StandardActions.JUMP

    private fun scene(vararg objects: ObjectDoc) = SceneDoc("scene", "Scene", objects.toList())

    private fun controlled(style: String?) =
        ObjectDoc(
            "hero",
            "Hero",
            components = listOf(ComponentDoc("gameplay:controls", if (style == null) emptyMap() else mapOf("style" to style))),
        )

    private fun ruled(vararg rules: Rule) = ObjectDoc("ruled", "Ruled", rules = RuleBlocks.compile(rules.toList()))

    @Test
    fun aSceneWithoutInputNeedsNoControls() {
        assertEquals(emptySet(), InputUse.actions(scene()))
        assertEquals(emptySet(), InputUse.actions(scene(ruled(Rule(Condition.Tapped, actions = listOf(Action.RemoveSelf))))))
    }

    @Test
    fun sideControlsWalkAndJump() {
        assertEquals(setOf(left, right, jump), InputUse.actions(scene(controlled("side"))))
        assertEquals(setOf(left, right, jump), InputUse.actions(scene(controlled(null))), "side is the default style")
    }

    @Test
    fun aLadderAddsUpAndDownToSideControls() {
        val ladder = ObjectDoc("ladder", "Ladder", components = listOf(ComponentDoc("gameplay:climbable")))
        assertEquals(setOf(left, right, up, down, jump), InputUse.actions(scene(controlled("side"), ladder)))
    }

    @Test
    fun topDownControlsUseTheFourArrows() {
        for (style in listOf("four", "eight", "isometric")) {
            assertEquals(setOf(left, right, up, down), InputUse.actions(scene(controlled(style))), style)
        }
    }

    @Test
    fun rulesAddTheKeysTheyRead() {
        val rules =
            ruled(
                Rule(Condition.KeyHeld(up), actions = listOf(Action.RemoveSelf)),
                Rule(Condition.Tapped, listOf(Condition.KeyPressed(jump)), listOf(Action.RemoveSelf)),
            )
        assertEquals(setOf(up, jump), InputUse.actions(scene(rules)))
    }

    @Test
    fun aRuleNamingItsKeyAtPlayTimeShowsEveryControl() {
        val source = SourceRef("rule", "A rule reading a key named by a variable")
        val read = Expr.CallHost("isDown", listOf(Expr.Variable("key", source)), source)
        val handler =
            Handler(
                Trigger.EveryTick,
                listOf(
                    Stmt.Declare("key", Expr.Literal(TextValue(left), source), source),
                    Stmt.If(read, listOf(Stmt.Destroy(Expr.Self(source), source)), source = source),
                ),
                source,
            )
        assertNull(InputUse.actions(scene(ObjectDoc("code", "Code", rules = listOf(handler)))))
    }
}
