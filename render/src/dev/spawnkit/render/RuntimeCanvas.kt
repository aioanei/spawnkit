package dev.spawnkit.render

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Matrix
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.sp
import dev.spawnkit.graphics.Affine2D
import dev.spawnkit.graphics.CameraView
import dev.spawnkit.graphics.DrawItem
import dev.spawnkit.graphics.RenderList
import dev.spawnkit.graphics.Shape2D
import dev.spawnkit.graphics.ViewMode
import dev.spawnkit.graphics.ViewTransform
import dev.spawnkit.runtime.EntityHandle
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Visual options for drawing a [RenderList]; editors enable the grid and selection outlines, players do not. */
data class CanvasStyle(
    /** Clear color behind the scene: the grayscale workspace base (C19), in the editor and in players alike. */
    val background: Color = Grayscale.Base,
    /** Whether to draw a one-unit grid. */
    val showGrid: Boolean = false,
    /** Grid line color. */
    val gridColor: Color = Color(0x22FFFFFF),
    /** Selection outline color; white contrasts with every swatch color. */
    val selectionColor: Color = Color.White,
    /** Selection outline width in pixels; pass a density-scaled value on high-density screens. */
    val selectionWidthPx: Float = 2f,
    /** A second, contrasting colour drawn on both sides of the outline, so it reads over light and dark art. */
    val selectionHalo: Color? = null,
    /** Width of the halo on each side of the outline, in pixels. */
    val selectionHaloPx: Float = 2f,
    /** Whether to outline every object's box, the box touching and tapping use (#135). */
    val showBoxes: Boolean = false,
    /** Box outline colour. */
    val boxColor: Color = Grayscale.Ink,
)

/**
 * Draws a general-runtime frame. The same composable renders the editor viewport and exported players, so what
 * creators see while editing is what players see. [camera] defaults to the scene's active camera.
 */
@Composable
fun RuntimeCanvas(
    frame: RenderList,
    modifier: Modifier = Modifier,
    camera: CameraView = frame.camera ?: CameraView(),
    pixelsPerUnit: Float = 48f,
    images: Map<String, ImageBitmap> = emptyMap(),
    selection: Set<EntityHandle> = emptySet(),
    style: CanvasStyle = CanvasStyle(),
    hidden: Set<EntityHandle> = emptySet(),
) {
    val textMeasurer = rememberTextMeasurer()
    Canvas(modifier) {
        drawRenderList(
            frame,
            ViewTransform(safeCamera(camera), size.width.toDouble(), size.height.toDouble(), safeScale(pixelsPerUnit)),
            images,
            selection,
            style,
            textMeasurer,
            hidden,
        )
    }
}

/**
 * Draws [frame] through [view] into this scope; usable from custom canvases and offscreen rendering. Text items are
 * drawn only when a [textMeasurer] is supplied (from `rememberTextMeasurer()`); [RuntimeCanvas] always supplies one.
 */
fun DrawScope.drawRenderList(
    frame: RenderList,
    view: ViewTransform,
    images: Map<String, ImageBitmap> = emptyMap(),
    selection: Set<EntityHandle> = emptySet(),
    style: CanvasStyle = CanvasStyle(),
    textMeasurer: TextMeasurer? = null,
    hidden: Set<EntityHandle> = emptySet(),
) {
    drawRect(style.background)
    if (style.showGrid) drawGrid(view, style.gridColor)
    val toScreen = view.worldToScreen
    for (item in frame.forCamera(view.camera).items) {
        // Blinking objects skip a frame now and then; the game itself never hides them (#134).
        if (item.entity in hidden) continue
        val screen = toScreen * item.transform
        withTransform({ transform(screen.toMatrix()) }) {
            val topLeft = Offset((-item.width / 2).toFloat(), (-item.height / 2).toFloat())
            val box = Size(item.width.toFloat(), item.height.toFloat())
            when (item) {
                is DrawItem.Shape -> {
                    val color = argb(item.color)
                    if (item.form == Shape2D.ELLIPSE) drawOval(color, topLeft, box) else drawRect(color, topLeft, box)
                }

                is DrawItem.Sprite -> {
                    drawSprite(item, images[item.asset], topLeft, box)
                }

                is DrawItem.Text -> {
                    if (textMeasurer != null) drawLabel(item, textMeasurer)
                }
            }
            if (style.showBoxes) {
                val scale = sqrt(abs(screen.a * screen.d - screen.b * screen.c)).coerceAtLeast(1e-6)
                drawRect(style.boxColor, topLeft, box, style = Stroke(width = (BOX_WIDTH_PX / scale).toFloat()))
            }
            if (item.entity in selection) {
                val pixelScale = sqrt(abs(screen.a * screen.d - screen.b * screen.c)).coerceAtLeast(1e-6)
                style.selectionHalo?.let { halo ->
                    val width = (style.selectionWidthPx + 2 * style.selectionHaloPx) / pixelScale
                    drawRect(halo, topLeft, box, style = Stroke(width = width.toFloat()))
                }
                drawRect(style.selectionColor, topLeft, box, style = Stroke(width = (style.selectionWidthPx / pixelScale).toFloat()))
            }
        }
    }
}

/** Font size text is laid out at before scaling into world units; large enough for crisp glyph outlines. */
private val TEXT_REFERENCE_SIZE = 64.sp

/** Draws [item] centred on the origin, scaled so one line is exactly the item's height in world units. */
private fun DrawScope.drawLabel(
    item: DrawItem.Text,
    measurer: TextMeasurer,
) {
    val layout =
        measurer.measure(
            item.text,
            TextStyle(color = argb(item.color), fontSize = TEXT_REFERENCE_SIZE),
            maxLines = 1,
            softWrap = false,
        )
    val lineHeight = layout.size.height.toFloat()
    if (lineHeight <= 0f) return
    val scale = (item.height / lineHeight).toFloat()
    val toText = Affine2D(scale.toDouble(), 0.0, 0.0, scale.toDouble(), -layout.size.width * scale / 2.0, -item.height / 2.0)
    withTransform({ transform(toText.toMatrix()) }) { drawText(layout) }
}

private fun DrawScope.drawSprite(
    item: DrawItem.Sprite,
    image: ImageBitmap?,
    topLeft: Offset,
    box: Size,
) {
    if (image == null || image.width == 0 || image.height == 0) {
        // Missing or not-yet-chosen image: a visible placeholder rather than nothing.
        drawRect(argb(item.tint).copy(alpha = 0.35f), topLeft, box)
        drawLine(Color.White.copy(alpha = 0.6f), topLeft, topLeft + Offset(box.width, box.height), strokeWidth = box.minDimension / 20)
        return
    }
    val cellWidth = (image.width / item.columns.coerceAtMost(image.width.toLong()).toInt()).coerceAtLeast(1)
    val cellHeight = (image.height / item.rows.coerceAtMost(image.height.toLong()).toInt()).coerceAtLeast(1)
    val cellX = (item.frame.toInt() * cellWidth).coerceAtMost(image.width - cellWidth)
    val cellY = (item.row.toInt() * cellHeight).coerceAtMost(image.height - cellHeight)
    val filter = if (item.tint == 0xFFFFFFFFL) null else ColorFilter.tint(argb(item.tint), BlendMode.Modulate)
    val quality = if (item.pixelated) FilterQuality.None else FilterQuality.Low
    // Box space is world units from the top-left corner; mirroring flips the whole box about its centre.
    val toBox =
        Affine2D(1.0, 0.0, 0.0, 1.0, topLeft.x.toDouble(), topLeft.y.toDouble()) *
            if (item.flipX) Affine2D(-1.0, 0.0, 0.0, 1.0, item.width, 0.0) else Affine2D.IDENTITY
    // A repeating sprite tiles its cell at the cell's own size, 16 pixels to a world unit, so pixel art is never stretched.
    val unitWidth = if (item.repeat) cellWidth / PIXELS_PER_UNIT else item.width
    val unitHeight = if (item.repeat) cellHeight / PIXELS_PER_UNIT else item.height
    val tilesAcross = if (item.repeat) tileCount(item.width, unitWidth) else 1
    val tilesDown = if (item.repeat) tileCount(item.height, unitHeight) else 1
    for (down in 0 until tilesDown) {
        for (across in 0 until tilesAcross) {
            // The last tile in a row or column is cut short and shows only part of the cell.
            val tileWidth = min(unitWidth, item.width - across * unitWidth)
            val tileHeight = min(unitHeight, item.height - down * unitHeight)
            val sourceWidth = if (item.repeat) (cellWidth * tileWidth / unitWidth).roundToInt().coerceIn(1, cellWidth) else cellWidth
            val sourceHeight = if (item.repeat) (cellHeight * tileHeight / unitHeight).roundToInt().coerceIn(1, cellHeight) else cellHeight
            val tile =
                toBox *
                    Affine2D(1.0, 0.0, 0.0, 1.0, across * unitWidth, down * unitHeight) *
                    Affine2D(tileWidth / sourceWidth, 0.0, 0.0, tileHeight / sourceHeight)
            withTransform({ transform(tile.toMatrix()) }) {
                drawImage(
                    image,
                    IntOffset(cellX, cellY),
                    IntSize(sourceWidth, sourceHeight),
                    IntOffset.Zero,
                    IntSize(sourceWidth, sourceHeight),
                    colorFilter = filter,
                    filterQuality = quality,
                )
            }
        }
    }
}

private fun DrawScope.drawGrid(
    view: ViewTransform,
    color: Color,
) {
    // Power-of-ten spacing keeps lines at least MIN_GRID_PX apart at any zoom; integer indices and a cap bound the work.
    var step = 1.0
    while (step * view.scale < MIN_GRID_PX) step *= 10.0
    while (step / 10.0 * view.scale >= MIN_GRID_PX && step > 1e-6) step /= 10.0
    if (view.camera.mode == ViewMode.Isometric) {
        drawIsometricGrid(view, color, step)
        return
    }
    val (left, top) = view.toWorld(0.0, 0.0)
    val (right, bottom) = view.toWorld(view.widthPx, view.heightPx)
    val firstX = floor(left / step).toLong()
    val firstY = floor(top / step).toLong()
    val countX = ((right - left) / step).toLong().coerceIn(0, MAX_GRID_LINES) + 2
    val countY = ((bottom - top) / step).toLong().coerceIn(0, MAX_GRID_LINES) + 2
    for (i in 0 until countX) {
        val sx =
            view.worldToScreen
                .apply((firstX + i) * step, 0.0)
                .first
                .toFloat()
        drawLine(color, Offset(sx, 0f), Offset(sx, view.heightPx.toFloat()))
    }
    for (i in 0 until countY) {
        val sy =
            view.worldToScreen
                .apply(0.0, (firstY + i) * step)
                .second
                .toFloat()
        drawLine(color, Offset(0f, sy), Offset(view.widthPx.toFloat(), sy))
    }
}

private fun DrawScope.drawIsometricGrid(
    view: ViewTransform,
    color: Color,
    step: Double,
) {
    val corners =
        listOf(
            view.toWorld(0.0, 0.0),
            view.toWorld(view.widthPx, 0.0),
            view.toWorld(0.0, view.heightPx),
            view.toWorld(view.widthPx, view.heightPx),
        )
    val left = corners.minOf { it.first }
    val right = corners.maxOf { it.first }
    val top = corners.minOf { it.second }
    val bottom = corners.maxOf { it.second }
    val projection = view.worldToScreen

    fun point(
        x: Double,
        y: Double,
    ): Offset {
        val (px, py) = projection.apply(x, y)
        return Offset(px.toFloat(), py.toFloat())
    }
    val firstX = floor(left / step).toLong()
    val firstY = floor(top / step).toLong()
    val countX = ((right - left) / step).toLong().coerceIn(0, MAX_GRID_LINES) + 2
    val countY = ((bottom - top) / step).toLong().coerceIn(0, MAX_GRID_LINES) + 2
    for (i in 0 until countX) {
        val x = (firstX + i) * step
        drawLine(color, point(x, top), point(x, bottom))
    }
    for (i in 0 until countY) {
        val y = (firstY + i) * step
        drawLine(color, point(left, y), point(right, y))
    }
}

private const val MIN_GRID_PX = 32.0
private const val MAX_GRID_LINES = 1_000L

/** Bounds the tiles drawn per axis, so a huge repeating sprite cannot stall a frame. */
private const val MAX_TILES_PER_AXIS = 256

/** Pixel art scale: 16 image pixels make one world unit. */
private const val PIXELS_PER_UNIT = 16.0

/** Tiles of [unit] world units needed to cover [size], at least one and at most [MAX_TILES_PER_AXIS]. */
private fun tileCount(
    size: Double,
    unit: Double,
): Int = ceil(size / unit - TILE_EPSILON).toInt().coerceIn(1, MAX_TILES_PER_AXIS)

/** Ignores a sliver of a tile left over by rounding. */
private const val TILE_EPSILON = 1e-9

/** A camera safe to render: an invalid zoom (non-finite or not positive) falls back to 1. */
private fun safeCamera(camera: CameraView): CameraView =
    if (camera.zoom.isFinite() &&
        camera.zoom > 0.0
    ) {
        camera
    } else {
        camera.copy(zoom = 1.0)
    }

private fun safeScale(pixelsPerUnit: Float): Double = if (pixelsPerUnit.isFinite() && pixelsPerUnit > 0f) pixelsPerUnit.toDouble() else 48.0

/** Converts an ARGB long (`0xAARRGGBB`) to a Compose color. */
fun argb(value: Long): Color = Color(value.toInt())

/** Compose's 4×4 column-major matrix for this 2D affine transform. */
fun Affine2D.toMatrix(): Matrix =
    Matrix().apply {
        values[Matrix.ScaleX] = a.toFloat()
        values[Matrix.SkewY] = b.toFloat()
        values[Matrix.SkewX] = c.toFloat()
        values[Matrix.ScaleY] = d.toFloat()
        values[Matrix.TranslateX] = tx.toFloat()
        values[Matrix.TranslateY] = ty.toFloat()
    }

/** Width of a box outline, in pixels. */
private const val BOX_WIDTH_PX = 1.5
