package dev.spawnkit.app.ui

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.spawnkit.render.Grayscale

/**
 * The builder's tabs (C19): equal widths, at least 48 dp tall, a muted semibold label, and for the open tab an ink
 * bold label over a 2 dp ink underline. A 1 dp divider runs under the row. Each tab is selectable with the Tab role,
 * so screen readers announce which one is open, and Enter or Space opens a focused tab.
 */
@Composable
internal fun StudioTabs(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    tags: List<String>,
    modifier: Modifier = Modifier,
) {
    val divider = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    Row(
        modifier
            .selectableGroup()
            .drawBehind {
                val line = 1.dp.toPx()
                drawRect(divider, Offset(0f, size.height - line), Size(size.width, line))
            }.padding(horizontal = 8.dp),
    ) {
        labels.forEachIndexed { index, label ->
            val active = index == selected
            val interaction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag(tags[index])
                    .selectable(active, interaction, ripple(), role = Role.Tab) { onSelect(index) }
                    .focusRing(interaction)
                    .drawBehind {
                        if (active) {
                            val underline = 2.dp.toPx()
                            drawRect(ink, Offset(0f, size.height - underline), Size(size.width, underline))
                        }
                    }.padding(horizontal = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                val style = MaterialTheme.typography.labelLarge
                Text(
                    label,
                    // The AI tab carries the AI gradient (good_ideas #11); the others are ink or secondary text.
                    style = if (label == AI_TAB) style.copy(brush = Brush.linearGradient(Grayscale.AiGradient)) else style,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    color =
                        if (label == AI_TAB) {
                            Color.Unspecified
                        } else if (active) {
                            ink
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** The label of the assistant's tab, in the phone tabs and the desktop side panel. */
private const val AI_TAB = "AI"
