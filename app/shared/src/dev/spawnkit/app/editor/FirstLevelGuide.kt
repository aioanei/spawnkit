package dev.spawnkit.app.editor

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.ui.TextButton
import dev.spawnkit.editing.ProjectImages
import dev.spawnkit.gameplay.kit.KitCategory
import dev.spawnkit.gameplay.kit.PixelKit

/** One step of the first level (#139): what to do, and how the builder tells it is done. */
internal class GuideStep(
    val text: String,
    val done: (EditorState) -> Boolean,
)

private val firstLevelPieces =
    listOf(
        GuideStep("Add ground: Kit, Tiles, Grass ground, or Paint a row of bricks") { it.hasGround() },
        GuideStep("Add the hero: Kit, Characters, Side-view hero") { it.hasTag("player") },
        GuideStep("Add a coin to collect: Kit, Items, Coin") { it.hasTag("coin") },
    )

/** The guided first level of Build it myself: place ground, place the hero, add a coin, press Play. */
internal val FirstLevelSteps =
    firstLevelPieces + GuideStep("Press Play, walk with the arrows and jump with Space or the jump button") { it.played }

/** Whether the current scene has the ground, hero and coin the guide asks for. */
internal fun EditorState.hasFirstLevelPieces(): Boolean = firstLevelPieces.all { it.done(this) }

/** The kit's tile pictures, so a door or a pushable box, solid as they are, does not count as ground. */
private val tileHashes: Set<String> by lazy {
    PixelKit.pieces.filter { it.category == KitCategory.Tiles }.mapTo(mutableSetOf()) { ProjectImages.check(it.sheet.png()).hash }
}

/** Solid ground: a solid object drawn with a kit tile, or a plain solid shape made by hand. */
private fun EditorState.hasGround(): Boolean {
    val tiles = project.images.filter { it.hash in tileHashes }.mapTo(mutableSetOf()) { it.id }
    return scene.objects.any {
        val sprite = it.component("graphics:sprite")
        it.component("gameplay:solid") != null && (sprite == null || sprite.values["asset"] in tiles)
    }
}

/** Whether an object of the scene has [tag], compared the way rules compare tags. */
private fun EditorState.hasTag(tag: String): Boolean =
    scene.objects.any { (it.component("gameplay:tag")?.values?.get("tag") as? String)?.trim()?.lowercase() == tag }

/**
 * The short, skippable guide shown at the top of the Add panel in Build it myself (#139). It shows the next step and how
 * far along the creator is; each step ticks itself off when the scene has what it asks for. Skip (Done at the end)
 * hides it.
 */
@Composable
internal fun FirstLevelGuide(state: EditorState) {
    if (state.guideDismissed) return
    val done = FirstLevelSteps.count { it.done(state) }
    val next = FirstLevelSteps.indexOfFirst { !it.done(state) }
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.small)
            .padding(start = 12.dp, bottom = 10.dp)
            .testTag("first-level-guide"),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Your first level · $done of ${FirstLevelSteps.size}",
                Modifier.weight(1f).testTag("guide-progress"),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            TextButton({ state.guideDismissed = true }, Modifier.testTag("guide-skip")) { Text(if (next < 0) "Done" else "Skip") }
        }
        Text(
            if (next < 0) "Your level is ready. Change anything, then press Play again." else "${next + 1}. ${FirstLevelSteps[next].text}",
            Modifier
                .padding(end = 12.dp)
                .semantics { contentDescription = "Next step: ${if (next < 0) "none" else FirstLevelSteps[next].text}" }
                .testTag("guide-step"),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}
