package dev.spawnkit.app.assistant

import dev.spawnkit.app.editor.DefaultPresets
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.StagedChanges
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleBlocks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The assistant's changes as cards: what changed and where, with the value before and after (C19). */
class ChangeCardsTest {
    private val editor = EditorState()

    init {
        listOf("Coin" to 3.0, "Score" to -4.0).forEach { (name, x) -> editor.add(DefaultPresets.first { it.name == name }, x, 0.0) }
    }

    private val scene get() = editor.scene
    private val coin get() = scene.objects.first { it.name == "Coin" }
    private val score get() = scene.objects.first { it.name == "Score" }

    private fun staged(vararg operations: EditOperation): StagedChanges =
        StagedChanges(editor.editor).apply { operations.forEach { apply(it) } }

    private fun cards(changes: StagedChanges) = changeCards(changes, editor.engine.runtime.catalog)

    @Test
    fun aNumberShowsItsValueBeforeAndAfter() {
        val cards = cards(staged(EditOperation.SetProperty(scene.id, score.id, "gameplay:number", "number", 5L)))
        assertEquals(1, cards.size)
        val card = cards.single()
        assertEquals("Score · ${scene.name}", card.title)
        assertEquals("Value", card.property)
        assertEquals("0", card.before)
        assertEquals("5", card.after)
        assertTrue(card.rule.isEmpty())
    }

    @Test
    fun coloursAndYesNoReadAsWords() {
        val cards =
            cards(
                staged(
                    EditOperation.SetProperty(scene.id, coin.id, "graphics:shape", "color", 0xFFF44336),
                    EditOperation.SetProperty(scene.id, coin.id, "graphics:shape", "visible", false),
                ),
            )
        assertEquals(listOf("Color", "Visible"), cards.map { it.property })
        assertEquals("#FFC107" to "#F44336", cards[0].before to cards[0].after)
        assertEquals("Yes" to "No", cards[1].before to cards[1].after)
    }

    @Test
    fun aBatchShowsEachPropertyOnceWithItsFinalValue() {
        val batch =
            EditOperation.Batch(
                listOf(
                    EditOperation.SetProperty(scene.id, score.id, "gameplay:number", "number", 2L),
                    EditOperation.SetProperty(scene.id, score.id, "gameplay:number", "number", 7L),
                ),
                "Set the score",
            )
        val card = cards(staged(batch)).single()
        assertEquals("0" to "7", card.before to card.after)
    }

    @Test
    fun valuesThatEndUnchangedAndNewObjectsGetNoCard() {
        val add = EditOperation.AddObject(scene.id, "Gem", components = listOf(ComponentDoc("gameplay:number")))
        val changes = staged(add)
        val gem =
            changes.project.scenes
                .first { it.id == scene.id }
                .objects
                .first { it.name == "Gem" }
        changes.apply(EditOperation.SetProperty(scene.id, gem.id, "gameplay:number", "number", 3L))
        changes.apply(EditOperation.SetProperty(scene.id, score.id, "gameplay:number", "number", 4L))
        changes.apply(EditOperation.SetProperty(scene.id, score.id, "gameplay:number", "number", 0L))
        assertEquals(emptyList(), cards(changes))
    }

    @Test
    fun anAddedRuleListsItsBlocks() {
        val rule = Rule(Condition.Touching("player"), actions = listOf(Action.RemoveSelf))
        val card = cards(staged(EditOperation.SetRules(scene.id, coin.id, RuleBlocks.compile(listOf(rule))))).single()
        assertEquals("Coin · ${scene.name}", card.title)
        assertEquals("Rule added", card.property)
        assertEquals(
            listOf("When" to "Touching player", "Do" to RuleBlocks.describe(Action.RemoveSelf)),
            card.rule.map { it.part to it.text },
        )
    }

    @Test
    fun aChangedBlockShowsTheBlockBeforeAndAfter() {
        val old = Rule(Condition.Touching("player"), actions = listOf(Action.RemoveSelf))
        editor.apply(EditOperation.SetRules(scene.id, coin.id, RuleBlocks.compile(listOf(old))))
        val new = old.copy(condition = Condition.Touching("enemy"))
        val card = cards(staged(EditOperation.SetRules(scene.id, coin.id, RuleBlocks.compile(listOf(new))))).single()
        assertEquals("Rule changed", card.property)
        assertEquals("Touching player" to "Touching enemy", card.before to card.after)
        assertEquals("When" to "Touching enemy", card.rule.first().let { it.part to it.text })
    }

    @Test
    fun aDuplicatedRuleAndAReorderStillGetACard() {
        val first = Rule(Condition.Touching("player"), actions = listOf(Action.RemoveSelf))
        val second = Rule(Condition.Touching("enemy"), actions = listOf(Action.RemoveSelf))
        editor.apply(EditOperation.SetRules(scene.id, coin.id, RuleBlocks.compile(listOf(first, second))))

        val doubled = cards(staged(EditOperation.SetRules(scene.id, coin.id, RuleBlocks.compile(listOf(first, second, first))))).single()
        assertEquals("Rule added", doubled.property)

        val reordered = cards(staged(EditOperation.SetRules(scene.id, coin.id, RuleBlocks.compile(listOf(second, first))))).single()
        assertEquals("Rules reordered", reordered.property)
    }
}
