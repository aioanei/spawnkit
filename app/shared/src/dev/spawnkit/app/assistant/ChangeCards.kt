package dev.spawnkit.app.assistant

import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.SceneDoc
import dev.spawnkit.editing.StagedChanges
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleBlocks
import dev.spawnkit.gameplay.RuleItem
import dev.spawnkit.runtime.ComponentDescriptor
import dev.spawnkit.runtime.PropertyDescriptor
import dev.spawnkit.runtime.ValueKind
import kotlin.math.abs
import kotlin.math.floor

/** One line of a rule on a change card: its part ("When", "And if", "Do") and the block in plain words. */
data class RuleLine(
    val part: String,
    val text: String,
)

/**
 * One change the assistant made, shown as a card (C19): [title] names the object and its scene, [property] what
 * changed, and [before] and [after] the values in plain words. [rule] lists the blocks of an added or changed rule.
 */
data class ChangeCard(
    val title: String,
    val property: String?,
    val before: String?,
    val after: String?,
    val rule: List<RuleLine> = emptyList(),
)

/**
 * Cards for [changes]: one per property whose value differs between the project before and after (in the order first
 * changed, with its final value), and one per changed object's rules. Objects that the same changes created get no
 * card; their steps still list them.
 */
fun changeCards(
    changes: StagedChanges,
    catalog: List<ComponentDescriptor<*>>,
): List<ChangeCard> {
    val before = changes.base
    val after = changes.project
    val cards = mutableListOf<ChangeCard>()
    val seen = mutableSetOf<List<String>>()
    for (operation in flatten(changes.operations)) {
        when (operation) {
            is EditOperation.SetProperty -> {
                val key = listOf(operation.sceneId, operation.objectId, operation.componentId, operation.propertyId)
                if (!seen.add(key)) continue
                propertyCard(operation, before, after, catalog)?.let(cards::add)
            }

            is EditOperation.SetRules -> {
                if (!seen.add(listOf(operation.sceneId, operation.objectId, "rules"))) continue
                cards += ruleCards(operation.sceneId, operation.objectId, before, after)
            }

            else -> {}
        }
    }
    return cards
}

private fun flatten(operations: List<EditOperation>): List<EditOperation> =
    operations.flatMap { if (it is EditOperation.Batch) flatten(it.operations) else listOf(it) }

private fun Project.find(
    sceneId: String,
    objectId: String,
): Pair<SceneDoc, ObjectDoc>? {
    val scene = scenes.firstOrNull { it.id == sceneId } ?: return null
    return scene.objects.firstOrNull { it.id == objectId }?.let { scene to it }
}

private fun propertyCard(
    operation: EditOperation.SetProperty,
    before: Project,
    after: Project,
    catalog: List<ComponentDescriptor<*>>,
): ChangeCard? {
    val (_, old) = before.find(operation.sceneId, operation.objectId) ?: return null
    val (scene, new) = after.find(operation.sceneId, operation.objectId) ?: return null
    val property = catalog.firstOrNull { it.component.id == operation.componentId }?.property(operation.propertyId)

    fun valueOf(obj: ObjectDoc): Any? {
        val component = obj.component(operation.componentId) ?: return null
        return component.values[operation.propertyId] ?: property?.default
    }
    val was = valueOf(old)
    val now = valueOf(new)
    if (was == now) return null
    return ChangeCard(
        title = "${new.name} · ${scene.name}",
        property = property?.authoring?.name ?: operation.propertyId,
        before = was?.let { format(it, property, before) } ?: "None",
        after = now?.let { format(it, property, after) } ?: "None",
    )
}

/** [value] in the words the inspector uses for [property]'s kind. */
private fun format(
    value: Any,
    property: PropertyDescriptor<*, *>?,
    project: Project,
): String =
    when (val kind = property?.kind) {
        ValueKind.YesNo -> {
            if (value == true) "Yes" else "No"
        }

        ValueKind.Color -> {
            "#" +
                ((value as? Number)?.toLong() ?: 0L)
                    .and(0xFFFFFF)
                    .toString(16)
                    .padStart(6, '0')
                    .uppercase()
        }

        is ValueKind.Choice -> {
            kind.options.firstOrNull { it.id == value }?.label ?: value.toString()
        }

        is ValueKind.Decimal -> {
            (value as? Number)?.toDouble()?.let(::decimal) ?: value.toString()
        }

        is ValueKind.ObjectReference -> {
            project.scenes
                .flatMap { it.objects }
                .firstOrNull { it.id == value }
                ?.name ?: value.toString()
        }

        else -> {
            value.toString()
        }
    }

private fun decimal(value: Double): String = if (value == floor(value) && abs(value) < 1e9) value.toLong().toString() else value.toString()

private fun ruleCards(
    sceneId: String,
    objectId: String,
    before: Project,
    after: Project,
): List<ChangeCard> {
    val (_, old) = before.find(sceneId, objectId) ?: return emptyList()
    val (scene, new) = after.find(sceneId, objectId) ?: return emptyList()
    val title = "${new.name} · ${scene.name}"
    val was = RuleBlocks.decompile(old.rules)
    val now = RuleBlocks.decompile(new.rules)
    // Counted, not as sets: a second copy of a rule is an added rule.
    val removed = was.minusEach(now)
    val added = now.minusEach(was)
    if (removed.isEmpty() && added.isEmpty()) {
        return if (was == now) emptyList() else listOf(ChangeCard(title, "Rules reordered", null, null, emptyList()))
    }
    if (removed.size == 1 && added.size == 1) {
        val oldRule = (removed.single() as? RuleItem.Blocks)?.rule
        val newRule = (added.single() as? RuleItem.Blocks)?.rule
        if (oldRule != null && newRule != null) {
            val change = singleBlockChange(oldRule, newRule, before.scenes, after.scenes)
            return listOf(ChangeCard(title, "Rule changed", change?.first, change?.second, lines(newRule, after.scenes)))
        }
    }
    return added.map { ChangeCard(title, "Rule added", null, null, lines(it, after.scenes)) } +
        removed.map { ChangeCard(title, "Rule removed", null, null, lines(it, before.scenes)) }
}

/** Each item of this list that [other] does not match one for one. */
private fun <T> List<T>.minusEach(other: List<T>): List<T> {
    val left = other.toMutableList()
    return filter { !left.remove(it) }
}

/**
 * The one block that differs between two rules of the same shape, described before (with the scenes [was]) and after
 * (with [now]); otherwise `null`.
 */
private fun singleBlockChange(
    old: Rule,
    new: Rule,
    was: List<SceneDoc>,
    now: List<SceneDoc>,
): Pair<String, String>? {
    if (old.alsoIf.size != new.alsoIf.size || old.actions.size != new.actions.size) return null
    val differences =
        buildList {
            if (old.condition != new.condition) add(RuleBlocks.describe(old.condition) to RuleBlocks.describe(new.condition))
            old.alsoIf.zip(new.alsoIf).forEach { (a, b) -> if (a != b) add(RuleBlocks.describe(a) to RuleBlocks.describe(b)) }
            old.actions.zip(new.actions).forEach { (a, b) ->
                if (a != b) add(RuleBlocks.describe(a, was) to RuleBlocks.describe(b, now))
            }
        }
    return differences.singleOrNull()
}

private fun lines(
    item: RuleItem,
    scenes: List<SceneDoc>,
): List<RuleLine> =
    when (item) {
        is RuleItem.Blocks -> lines(item.rule, scenes)
        is RuleItem.Advanced -> listOf(RuleLine("Rule", "An advanced rule"))
    }

private fun lines(
    rule: Rule,
    scenes: List<SceneDoc>,
): List<RuleLine> =
    listOf(RuleLine("When", RuleBlocks.describe(rule.condition))) +
        rule.alsoIf.map { RuleLine("And if", RuleBlocks.describe(it)) } +
        rule.actions.map { RuleLine("Do", RuleBlocks.describe(it, scenes)) }
