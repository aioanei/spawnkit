package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

/** Copy and paste (#135): an object with what is inside it and its rules, into another scene or the same one. */
class CopyToSceneTest {
    private val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val first =
        editor.project.scenes
            .first()
            .id
    private val second = assertIs<OperationResult.Applied>(editor.apply(EditOperation.AddScene("Level 2"))).createdIds.single()

    private fun add(
        name: String,
        parent: String? = null,
    ) = assertIs<OperationResult.Applied>(
        editor.apply(
            EditOperation.AddObject(
                first,
                name,
                parent,
                listOf(ComponentDoc("graphics:transform", mapOf("x" to 2.0, "y" to 3.0)), ComponentDoc("graphics:shape")),
            ),
        ),
    ).createdIds.single()

    private fun copy(
        objectId: String,
        to: String,
    ) = editor.apply(
        engine.operations.build("copy_to_scene", mapOf("scene" to first, "object" to objectId, "to_scene" to to), editor.catalogContext()),
    )

    @Test
    fun movingToAnotherSceneTakesTheObjectAndItsChildrenAcrossInOneStep() {
        val button = add("Button")
        add("Label", parent = button)
        val rule = Rule(Condition.Tapped, actions = listOf(Action.GoToScene(second)))
        editor.apply(EditOperation.SetRules(first, button, RuleBlocks.compile(listOf(rule))))

        val moved =
            editor.apply(
                engine.operations.build(
                    "move_to_scene",
                    mapOf("scene" to first, "object" to button, "to_scene" to second),
                    editor.catalogContext(),
                ),
            )

        val created = assertIs<OperationResult.Applied>(moved).createdIds
        assertEquals(emptyList(), editor.project.scene(first)!!.objects, "gone from where it was")
        val arrived = editor.project.scene(second)!!.objects
        assertEquals(listOf("Button", "Label"), arrived.map { it.name })
        assertEquals(arrived.map { it.id }, created, "the new IDs, the object itself first")
        assertEquals(listOf(RuleItem.Blocks(rule)), RuleBlocks.decompile(arrived[0].rules))
        assertEquals(2.0, arrived[0].component("graphics:transform")!!.values["x"], "not shifted: it stays where it was on screen")
        assertEquals("Move Button to Level 2", editor.undoLabel)
        editor.undo()
        assertEquals(
            listOf("Button", "Label"),
            editor.project
                .scene(first)!!
                .objects
                .map { it.name },
        )
        assertEquals(emptyList(), editor.project.scene(second)!!.objects)
    }

    @Test
    fun movingIntoTheSameSceneIsExplained() {
        val coin = add("Coin")
        val result =
            editor.apply(
                engine.operations.build(
                    "move_to_scene",
                    mapOf("scene" to first, "object" to coin, "to_scene" to first),
                    editor.catalogContext(),
                ),
            )
        assertEquals("It is already in that scene", assertIs<OperationResult.Rejected>(result).message)
    }

    @Test
    fun anObjectInsideAGroupArrivesWhereItIsOnScreen() {
        val button = add("Button")
        val label = add("Label", parent = button)

        assertIs<OperationResult.Applied>(copy(label, second))

        val pasted =
            editor.project
                .scene(second)!!
                .objects
                .single()
        assertNull(pasted.parent)
        assertEquals(4.0, pasted.component("graphics:transform")!!.values["x"], "the Button's 2 plus the Label's 2")
        assertEquals(6.0, pasted.component("graphics:transform")!!.values["y"])
    }

    @Test
    fun anObjectArrivesInAnotherSceneWithItsChildrenAndRules() {
        val button = add("Button")
        add("Label", parent = button)
        val rule = Rule(Condition.Tapped, actions = listOf(Action.GoToScene(second)))
        editor.apply(EditOperation.SetRules(first, button, RuleBlocks.compile(listOf(rule))))

        assertIs<OperationResult.Applied>(copy(button, second))
        val pasted = editor.project.scene(second)!!.objects
        assertEquals(listOf("Button", "Label"), pasted.map { it.name })
        assertNull(pasted[0].parent)
        assertEquals(pasted[0].id, pasted[1].parent)
        assertEquals(listOf(RuleItem.Blocks(rule)), RuleBlocks.decompile(pasted[0].rules))
        assertEquals(2.0, pasted[0].component("graphics:transform")!!.values["x"], "same place in the other scene")
        editor.undo()
        assertEquals(emptyList(), editor.project.scene(second)!!.objects)
    }

    @Test
    fun pastingIntoTheSameSceneMovesTheCopyAside() {
        val coin = add("Coin")
        assertIs<OperationResult.Applied>(copy(coin, first))
        val copy =
            editor.project
                .scene(first)!!
                .objects
                .last()
        assertEquals(3.0, copy.component("graphics:transform")!!.values["x"])
        assertEquals(4.0, copy.component("graphics:transform")!!.values["y"])
    }

    @Test
    fun aRemovedObjectCannotBePasted() {
        val coin = add("Coin")
        editor.apply(EditOperation.RemoveObject(first, coin))
        assertIs<OperationResult.Rejected>(copy(coin, second))
    }
}
