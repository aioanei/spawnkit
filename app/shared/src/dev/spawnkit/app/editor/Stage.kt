package dev.spawnkit.app.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.StudioDimens

/**
 * The stage around the game (C19, the owner's design system): the workspace colour as padding, a 1 dp frame, and
 * four corner marks 5 dp outside the game that identify the editable stage. [marks] is off while playing.
 * Phones use [StudioDimens.StagePhone]; wider stages use 4% of their width within the design system's bounds.
 */
@Composable
internal fun Stage(
    compact: Boolean,
    marks: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val base = MaterialTheme.colorScheme.background
    val outline = MaterialTheme.colorScheme.outline
    val ink = MaterialTheme.colorScheme.onBackground
    BoxWithConstraints(modifier.background(base).testTag("stage")) {
        val padding: Dp =
            if (compact) StudioDimens.StagePhone else (maxWidth * 0.04f).coerceIn(StudioDimens.StageMin, StudioDimens.StageMax)
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .drawWithContent {
                    drawContent()
                    if (!marks) return@drawWithContent
                    // The frame box is the game plus its 1 dp border, so the marks start 4 dp outside it.
                    val out = (StudioDimens.MarkOffset - StudioDimens.Rule).toPx()
                    val arm = StudioDimens.MarkLength.toPx()
                    val thick = StudioDimens.MarkWidth.toPx()
                    val left = -out
                    val top = -out
                    val right = size.width + out
                    val bottom = size.height + out
                    // Top-left, top-right, bottom-left, bottom-right: one horizontal and one vertical arm each.
                    drawRect(ink, Offset(left, top), Size(arm, thick))
                    drawRect(ink, Offset(left, top), Size(thick, arm))
                    drawRect(ink, Offset(right - arm, top), Size(arm, thick))
                    drawRect(ink, Offset(right - thick, top), Size(thick, arm))
                    drawRect(ink, Offset(left, bottom - thick), Size(arm, thick))
                    drawRect(ink, Offset(left, bottom - arm), Size(thick, arm))
                    drawRect(ink, Offset(right - arm, bottom - thick), Size(arm, thick))
                    drawRect(ink, Offset(right - thick, bottom - arm), Size(thick, arm))
                }.border(StudioDimens.Rule, outline)
                .padding(StudioDimens.Rule),
        ) {
            content()
        }
    }
}
