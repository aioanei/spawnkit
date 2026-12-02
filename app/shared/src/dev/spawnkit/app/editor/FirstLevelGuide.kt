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

/** One step of the first level (#139): what to do, and how the builder tells it is done. */
internal class GuideStep(
    val text: String,
    val done: (EditorState) -> Boolean,
)

/** The guided first level of Build it myself: place ground, place the hero, add a coin, press Play. */
internal val FirstLevelSteps =
    listOf(
        GuideStep("Add ground: Kit, Tiles, Grass ground, or Paint a row of bricks") { state ->
            state.scene.objects.any { it.component("gameplay:solid") != null }
        },
        GuideStep("Add the hero: Kit, Characters, Side-view hero") { state ->
            state.scene.objects.any { it.component("gameplay:tag")?.values?.get("tag") == "player" }
        },
        GuideStep("Add a coin to collect: Kit, Items, Coin") { state ->
            state.scene.objects.any { it.component("gameplay:tag")?.values?.get("tag") == "coin" }
        },
        GuideStep("Press Play, walk with the arrows and jump with Space or the jump button") { it.played },
    )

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
