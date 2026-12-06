package dev.spawnkit.app.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.spawnkit.app.ui.FilterChip
import dev.spawnkit.app.ui.OutlinedButton
import dev.spawnkit.gameplay.kit.KitCategory
import dev.spawnkit.gameplay.kit.KitPiece
import dev.spawnkit.gameplay.kit.KitView
import dev.spawnkit.gameplay.kit.PixelKit
import org.jetbrains.compose.resources.decodeToImageBitmap

/** Pieces per row at default text size: three in the 208 dp desktop column, at most four on phones. */
private const val KIT_COLUMNS = 4

/** Narrowest tile that keeps a thumbnail and a two-line name readable. */
private val KitTileWidth = 60.dp

/** Which pieces the Kit shelf lists: all of them, or those that suit one way of seeing the game. */
internal enum class KitFilter(
    val label: String,
    val views: Set<KitView>?,
) {
    All("All", null),
    Side("Side", setOf(KitView.Side, KitView.Any)),
    TopDown("Top-down", setOf(KitView.TopDown, KitView.Any)),
}

/**
 * The Kit shelf of the Add panel (C20): ready-to-play pixel-art pieces, filtered by view and category. Tapping one adds
 * it, with its picture, rules and (when needed) camera and labels, as one undo step.
 */
@Composable
internal fun KitShelf(
    state: EditorState,
    enabled: Boolean,
) {
    // Decoded once per piece for as long as the shelf is on screen, whatever category or filter is showing.
    val thumbnails = remember { mutableMapOf<String, ImageBitmap?>() }
    // Kept by the editor, so the shelf stays on the creator's view and category when Play hides it.
    var filter by state::kitFilter
    var category by state::kitCategory
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Kit", style = MaterialTheme.typography.labelMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (option in KitFilter.entries) {
                FilterChip(filter == option, { filter = option }, { Text(option.label) }, Modifier.testTag("kit-view:${option.name}"))
            }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (option in KitCategory.entries) {
                FilterChip(category == option, { category = option }, { Text(option.name) }, Modifier.testTag("kit-cat:${option.name}"))
            }
        }
        val shown = PixelKit.pieces.filter { it.category == category && (filter.views?.contains(it.view) ?: true) }
        if (shown.isEmpty()) Text("Nothing here for this view.", style = MaterialTheme.typography.bodySmall)
        val brush = state.brush
        if (category == KitCategory.Tiles) BrushModes(state, shown)
        BoxWithConstraints {
            val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
            val tileWidth = KitTileWidth * fontScale
            val columns = (maxWidth / tileWidth).toInt().coerceIn(1, KIT_COLUMNS)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (row in shown.chunked(columns)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (piece in row) {
                            // In Paint mode a tile is chosen as the brush instead of being added; other pieces wait.
                            val painting = brush is Brush.Paint
                            KitTile(
                                piece,
                                thumbnails,
                                enabled && (!painting || piece.paintable),
                                Modifier.weight(1f),
                                chosen = (brush as? Brush.Paint)?.pieceId == piece.id,
                            ) { if (painting) state.brush = Brush.Paint(piece.id) else state.addKitPiece(piece.id) }
                        }
                        repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/**
 * The tile brush's modes (#135): Add places a tile as usual, Paint makes the next tile tapped the brush and dragging on
 * the scene paints it, and Erase makes dragging remove tiles.
 */
@Composable
private fun BrushModes(
    state: EditorState,
    shown: List<KitPiece>,
) {
    // Paint starts with the first tile the shelf shows, so a top-down game does not start painting side-view ground.
    val firstTile = (shown.firstOrNull { it.paintable } ?: PixelKit.pieces.first { it.paintable }).id
    val brush = state.brush
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilterChip(brush == null, { state.brush = null }, { Text("Add") }, Modifier.testTag("brush:add"))
        FilterChip(
            brush is Brush.Paint,
            { if (brush !is Brush.Paint) state.brush = Brush.Paint(firstTile) },
            { Text("Paint") },
            Modifier.testTag("brush:paint"),
        )
        FilterChip(brush == Brush.Erase, { state.brush = Brush.Erase }, { Text("Erase") }, Modifier.testTag("brush:erase"))
    }
    val hint =
        when (brush) {
            is Brush.Paint -> "Tap a tile to paint with, then drag on the scene. Each drag is one step to undo."
            Brush.Erase -> "Drag over tiles on the scene to erase them."
            null -> null
        }
    hint?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

@Composable
private fun KitTile(
    piece: KitPiece,
    thumbnails: MutableMap<String, ImageBitmap?>,
    enabled: Boolean,
    modifier: Modifier,
    chosen: Boolean = false,
    onAdd: () -> Unit,
) {
    val bitmap = thumbnails.getOrPut(piece.id) { runCatching { piece.sheet.png().decodeToImageBitmap() }.getOrNull() }
    OutlinedButton(
        onAdd,
        modifier
            .testTag("kit:${piece.id}")
            .semantics {
                contentDescription = piece.help
                selected = chosen
            }.then(if (chosen) Modifier.border(2.dp, MaterialTheme.colorScheme.onSurface, MaterialTheme.shapes.small) else Modifier)
            .heightIn(min = 48.dp),
        enabled = enabled,
        // Narrow sides leave the label room in the three-tile desktop column.
        contentPadding = PaddingValues(horizontal = 2.dp, vertical = 4.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Thumbnail(bitmap, piece)
            // Names shrink a little (down to 7 sp with wide fonts) rather than lose letters in the narrow desktop column ("Side-view h…"); a single
            // word keeps to one line, so it is never broken in the middle ("Checkpo / int").
            val style = MaterialTheme.typography.labelSmall
            BasicText(
                piece.name,
                style = style.copy(color = LocalContentColor.current, textAlign = TextAlign.Center),
                maxLines = if (' ' in piece.name) 2 else 1,
                // Auto-size shrinks only text that overflows; an ellipsis would count as fitting.
                overflow = TextOverflow.Clip,
                autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = style.fontSize, stepSize = 0.5.sp),
            )
        }
    }
}

/** Cell (0, 0) of the piece's sheet, scaled up without smoothing so the pixels stay square. */
@Composable
private fun Thumbnail(
    bitmap: ImageBitmap?,
    piece: KitPiece,
) {
    val sheet = piece.sheet
    Box(Modifier.size(40.dp).clipToBounds(), contentAlignment = Alignment.Center) {
        if (bitmap != null) {
            Canvas(Modifier.fillMaxWidth().aspectRatio(sheet.cellWidth.toFloat() / sheet.cellHeight)) {
                drawImage(
                    bitmap,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(sheet.cellWidth, sheet.cellHeight),
                    dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                    filterQuality = FilterQuality.None,
                )
            }
        }
    }
}
