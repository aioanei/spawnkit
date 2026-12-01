package dev.spawnkit.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp

private val RowShape = RoundedCornerShape(3.dp)

/**
 * A list row in the builder's grayscale style (C19): a [selected] row sits on the raised fill with a 2 dp ink bar on
 * its left edge and is announced as selected; a [dropTarget] gets an ink outline and a row being [dragging] the raised
 * fill alone. Place it before the row's click handling and padding.
 */
@Composable
internal fun Modifier.listRow(
    selected: Boolean,
    dropTarget: Boolean = false,
    dragging: Boolean = false,
): Modifier {
    val raised = MaterialTheme.colorScheme.surfaceVariant
    val ink = MaterialTheme.colorScheme.onSurface
    return this
        .semantics { this.selected = selected }
        .background(if (selected || dragging) raised else Color.Transparent, RowShape)
        .then(if (dropTarget) Modifier.border(1.dp, ink, RowShape) else Modifier)
        .then(
            if (selected) {
                Modifier.drawBehind { drawRect(ink, Offset.Zero, Size(2.dp.toPx(), size.height)) }
            } else {
                Modifier
            },
        )
}
