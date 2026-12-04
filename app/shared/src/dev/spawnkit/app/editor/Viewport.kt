package dev.spawnkit.app.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.ui.TextButton
import dev.spawnkit.gameplay.kit.PixelKit
import dev.spawnkit.graphics.ViewTransform
import dev.spawnkit.player.AdLayer
import dev.spawnkit.player.DialogueLayer
import dev.spawnkit.player.PlaySurface
import dev.spawnkit.player.PurchaseLayer
import dev.spawnkit.player.handlePlayKey
import dev.spawnkit.player.rememberProjectImages
import dev.spawnkit.render.CanvasStyle
import dev.spawnkit.render.RuntimeCanvas

/** Density-independent size of one world unit at zoom 1, so scenes look the same size on phones and desktops. */
const val UNIT_DP = 48f

/**
 * The scene viewport. Gestures work with touch and with mouse/trackpad:
 * - tap/click selects the object under the pointer (empty space clears the selection);
 * - dragging a selected object moves it (one undo step when released);
 * - dragging empty space pans; two fingers pan and pinch-zoom; the mouse wheel zooms.
 *
 * Touching the viewport focuses it, which commits any half-typed inspector value and enables [shortcut] keys. Keys are
 * handled only while the viewport has focus, so typing in a text field never deletes or moves objects.
 */
@Composable
fun Viewport(
    state: EditorState,
    modifier: Modifier = Modifier,
    touchControls: Boolean = false,
) {
    val focus = remember { FocusRequester() }
    val current by rememberUpdatedState(state)
    // One focusable node for editing and play, so shortcuts such as Escape keep working when Play starts.
    Box(
        modifier
            .fillMaxSize()
            // Objects beyond the scene's edges are drawn only inside the canvas, never over the toolbar or panels (C13c).
            .clipToBounds()
            .testTag("viewport")
            .semantics { contentDescription = "Scene" }
            .focusRequester(focus)
            .onKeyEvent { current.shortcut(it) }
            .focusable(),
    ) {
        // Focus the scene when the builder opens and when play starts or stops, so keyboard users never lose it.
        LaunchedEffect(focus, state.play) { focus.requestFocus() }
        ViewportContent(state, focus, touchControls)
        // Outside the scene's gesture area, so tapping Done never starts a brush stroke.
        if (state.play == null) ModeBanner(state, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun ViewportContent(
    state: EditorState,
    focus: FocusRequester,
    touchControls: Boolean,
) {
    var size by remember { mutableStateOf(IntSize.Zero) }
    val pixelsPerUnit = with(LocalDensity.current) { UNIT_DP.dp.toPx().toDouble() }
    val ppu by rememberUpdatedState(pixelsPerUnit)
    val selectionPx = with(LocalDensity.current) { 2.5.dp.toPx() }
    val session = state.play
    val preview = state.assistantPreview
    val images = rememberProjectImages((preview ?: state.project).images)
    if (session != null) {
        PlaySurface(session, state.engine.graphics, state.camera, pixelsPerUnit, touchControls, focus, images, state.showBoxes)
        // Previews show the game's test ads but never report them, so the creator's own plays are not counted.
        AdLayer(
            session,
            state.project.ads,
            state.project.scenes
                .firstOrNull()
                ?.id,
            reporter = null,
        )
        PurchaseLayer(session, reporter = null)
        DialogueLayer(session)
        return
    }
    // Rebuilt for every project revision, scene change and drag step: preview worlds are cheap and never shared.
    val world = remember(state.revision, state.sceneId, state.dragging, preview) { state.previewWorld() }
    val frame = remember(world) { state.frame(world) }
    val selected = state.selection?.let(world::entity)
    val current by rememberUpdatedState(state)
    Box(
        Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .pointerInput(Unit) {
                awaitEachGesture {
                    val s = current
                    val view = ViewTransform(s.camera, size.width.toDouble(), size.height.toDouble(), ppu)
                    val down = awaitFirstDown(requireUnconsumed = false)
                    focus.requestFocus()
                    val (wx, wy) = view.toWorld(down.position.x.toDouble(), down.position.y.toDouble())
                    if (s.playFromHere && s.assistantPreview == null) {
                        // Play from here (#135): a tap chooses where the player starts; a drag or pinch moves the view.
                        var travelled = Offset.Zero
                        while (true) {
                            val event = awaitPointerEvent()
                            val pressed = event.changes.filter { it.pressed }
                            if (pressed.isEmpty()) break
                            travelled += pressed.first().positionChange()
                            if (pressed.size >= 2 || travelled.getDistance() > viewConfiguration.touchSlop) {
                                panAndZoom(s, size, ppu, event)
                                return@awaitEachGesture
                            }
                        }
                        s.startPlay(wx to wy)
                        return@awaitEachGesture
                    }
                    if (s.brush != null && s.assistantPreview == null) {
                        // A second finger hands the gesture to pan and zoom, as without the brush.
                        brushStroke(s, view, wx to wy)?.let { panAndZoom(s, size, ppu, it) }
                        return@awaitEachGesture
                    }
                    val built = s.previewWorld()
                    // The assistant's preview is not in the game yet: it can be panned and zoomed, not edited.
                    val hit =
                        if (s.assistantPreview !=
                            null
                        ) {
                            null
                        } else {
                            s
                                .frame(built)
                                .forCamera(s.camera)
                                .hitTest(wx, wy)
                                ?.let(built::objectId)
                        }
                    var moved = false
                    var dragId: String? = if (hit != null && s.canMove(hit)) hit else null
                    var dragX = 0.0
                    var dragY = 0.0
                    val previousSelection = s.selection
                    if (hit != null) s.selection = hit
                    while (true) {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.isEmpty()) break
                        if (pressed.size >= 2) {
                            // Two fingers: pinch-zoom around the centroid and pan; never moves or selects objects.
                            if (dragId != null || s.selection != previousSelection) s.selection = previousSelection
                            dragId = null
                            s.dragging = null
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            val centroid = event.calculateCentroid()
                            s.camera = zoomAround(s, size, ppu, centroid, zoom, pan)
                            moved = true
                        } else {
                            val delta = pressed.first().positionChange()
                            if (delta != Offset.Zero) {
                                moved = true
                                val scale = ppu * s.camera.zoom
                                val id = dragId
                                if (id != null) {
                                    val (lx, ly) = s.localDelta(built, id, delta.x / scale, delta.y / scale)
                                    dragX += lx
                                    dragY += ly
                                    s.dragging = id to (dragX to dragY)
                                } else {
                                    s.camera =
                                        s.camera.copy(
                                            centerX = s.camera.centerX - delta.x / scale,
                                            centerY =
                                                s.camera.centerY - delta.y / scale,
                                        )
                                }
                            }
                        }
                        event.changes.forEach { it.consume() }
                    }
                    val id = dragId
                    if (id != null && (dragX != 0.0 || dragY != 0.0)) {
                        s.commitMove(id, dragX, dragY)
                    } else {
                        s.dragging = null
                        if (!moved && hit == null) s.selection = null
                    }
                }
            }.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.first()
                        // Horizontal-only trackpad scrolls carry no zoom intent.
                        if (event.type == PointerEventType.Scroll && change.scrollDelta.y != 0f) {
                            val factor = if (change.scrollDelta.y > 0) 1 / 1.15f else 1.15f
                            current.camera = zoomAround(current, size, ppu, change.position, factor, Offset.Zero)
                            change.consume()
                        }
                    }
                }
            },
    ) {
        RuntimeCanvas(
            frame,
            Modifier.fillMaxSize(),
            camera = state.camera,
            pixelsPerUnit = pixelsPerUnit.toFloat(),
            images = images,
            selection = setOfNotNull(selected),
            // A two-tone ring: ink on a base-coloured halo reads over light and dark art alike (C19).
            style =
                CanvasStyle(
                    showGrid = true,
                    selectionColor = MaterialTheme.colorScheme.onBackground,
                    selectionWidthPx = selectionPx,
                    selectionHalo = MaterialTheme.colorScheme.background,
                    selectionHaloPx = selectionPx * 0.8f,
                ),
        )
        StrokePreview(state, size, ppu)
        if (preview != null) {
            Surface(
                Modifier.align(Alignment.TopCenter).padding(8.dp).testTag("assistant-preview"),
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Text(
                    "Preview of the assistant's changes · applied when it finishes",
                    Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * Pans with one finger and pinch-zooms with two, from [first] until every finger lifts; for gestures that start as a
 * brush stroke or a Play from here tap and turn out to move the view (#135).
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.panAndZoom(
    state: EditorState,
    size: IntSize,
    pixelsPerUnit: Double,
    first: androidx.compose.ui.input.pointer.PointerEvent,
) {
    var event = first
    while (true) {
        val pressed = event.changes.filter { it.pressed }
        if (pressed.isEmpty()) return
        if (pressed.size >= 2) {
            state.camera = zoomAround(state, size, pixelsPerUnit, event.calculateCentroid(), event.calculateZoom(), event.calculatePan())
        } else {
            val delta = pressed.first().positionChange()
            val scale = pixelsPerUnit * state.camera.zoom
            state.camera =
                state.camera.copy(centerX = state.camera.centerX - delta.x / scale, centerY = state.camera.centerY - delta.y / scale)
        }
        event.changes.forEach { it.consume() }
        event = awaitPointerEvent()
    }
}

/**
 * One brush stroke (#135): every grid cell the finger or mouse passes over joins the stroke, sampled finely enough that
 * a quick drag leaves no gaps. Lifting paints or erases them as one undo step. A second finger cancels the stroke and
 * returns its event, so the caller can pan and zoom instead; otherwise returns `null`.
 */
private suspend fun androidx.compose.ui.input.pointer.AwaitPointerEventScope.brushStroke(
    state: EditorState,
    view: ViewTransform,
    start: Pair<Double, Double>,
): androidx.compose.ui.input.pointer.PointerEvent? {
    state.brushOver(listOf(start))
    var last = start
    while (true) {
        val event = awaitPointerEvent()
        val pressed = event.changes.filter { it.pressed }
        if (pressed.isEmpty()) break
        if (pressed.size >= 2) {
            state.cancelStroke()
            return event
        }
        event.changes.forEach { it.consume() }
        val position = pressed.first().position
        val now = view.toWorld(position.x.toDouble(), position.y.toDouble())
        val steps = (kotlin.math.hypot(now.first - last.first, now.second - last.second) / STROKE_STEP).toInt().coerceIn(1, MAX_STEPS)
        state.brushOver(
            (1..steps).map { i ->
                last.first + (now.first - last.first) * i / steps to
                    last.second + (now.second - last.second) * i / steps
            },
        )
        last = now
    }
    state.finishStroke()
    return null
}

/** The stroke's cells, drawn over the scene until the stroke ends. */
@Composable
private fun StrokePreview(
    state: EditorState,
    size: IntSize,
    pixelsPerUnit: Double,
) {
    val cells = state.stroke
    if (cells.isEmpty()) return
    val color = MaterialTheme.colorScheme.onBackground
    val erasing = state.brush == Brush.Erase
    Canvas(Modifier.fillMaxSize().testTag("brush-stroke")) {
        val view = ViewTransform(state.camera, size.width.toDouble(), size.height.toDouble(), pixelsPerUnit)
        for ((column, row) in cells) {
            val (left, top) = view.worldToScreen.apply(column.toDouble(), row.toDouble())
            val (right, bottom) = view.worldToScreen.apply(column + 1.0, row + 1.0)
            val topLeft = Offset(left.toFloat(), top.toFloat())
            val box =
                androidx.compose.ui.geometry
                    .Size((right - left).toFloat(), (bottom - top).toFloat())
            if (erasing) {
                drawRect(color, topLeft, box, style = Stroke(2.dp.toPx()))
            } else {
                drawRect(color.copy(alpha = 0.35f), topLeft, box)
            }
        }
    }
}

/** What the next drag or tap on the scene does, when it is not the usual select and move, with a way out. */
@Composable
private fun ModeBanner(
    state: EditorState,
    modifier: Modifier,
) {
    val brush = state.brush
    val (text, done) =
        when {
            state.playFromHere -> "Tap where the player starts" to "Cancel"
            brush is Brush.Paint -> "Painting ${PixelKit.piece(brush.pieceId)?.name ?: "tiles"}: drag on the scene" to "Done"
            brush == Brush.Erase -> "Erasing: drag over tiles" to "Done"
            else -> return
        }
    Surface(
        modifier.padding(8.dp).testTag("mode-banner"),
        color = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.small,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            TextButton(
                {
                    state.brush = null
                    state.playFromHere = false
                },
                Modifier.testTag("mode-done"),
            ) { Text(done) }
        }
    }
}

/** Largest gap between stroke samples, in world units, so no cell is skipped. */
private const val STROKE_STEP = 0.25
private const val MAX_STEPS = 400

/** Distance moved by an arrow key, and by Shift+arrow, in world units. */
private const val NUDGE = 0.1
private const val NUDGE_LARGE = 1.0

/**
 * Builder keyboard shortcuts. Ctrl and Cmd are interchangeable: undo (Z), redo (Shift+Z or Y), duplicate (D), copy (C)
 * and paste (V); Delete or
 * Backspace removes the selection; arrows nudge it (Shift for whole units); Escape clears the selection or stops play.
 */
internal fun EditorState.shortcut(event: KeyEvent): Boolean {
    play?.let { session ->
        // While playing, keys hold the standard actions (arrows/WASD move, Space jumps); Escape stops.
        if (session.handlePlayKey(event)) return true
        if (event.key == Key.Escape && event.type == KeyEventType.KeyDown) {
            stopPlay()
            return true
        }
        return false
    }
    if (event.type != KeyEventType.KeyDown) return false
    val command = event.isCtrlPressed || event.isMetaPressed
    val step = if (event.isShiftPressed) NUDGE_LARGE else NUDGE
    when {
        command && event.key == Key.Z && event.isShiftPressed -> redo()
        command && event.key == Key.Z -> undo()
        command && event.key == Key.Y -> redo()
        command && event.key == Key.D -> duplicateSelection()
        command && event.key == Key.C -> copySelection()
        command && event.key == Key.V -> paste()
        command -> return false
        event.key == Key.Delete || event.key == Key.Backspace -> deleteSelection()
        event.key == Key.Escape -> selection = null
        event.key == Key.DirectionLeft -> nudgeSelection(-step, 0.0)
        event.key == Key.DirectionRight -> nudgeSelection(step, 0.0)
        event.key == Key.DirectionUp -> nudgeSelection(0.0, -step)
        event.key == Key.DirectionDown -> nudgeSelection(0.0, step)
        else -> return false
    }
    return true
}

/** Zooms by [factor] keeping the world point under [focus] fixed, then pans by [pan] pixels. */
private fun zoomAround(
    state: EditorState,
    size: IntSize,
    pixelsPerUnit: Double,
    focus: Offset,
    factor: Float,
    pan: Offset,
): dev.spawnkit.graphics.CameraView {
    val before = ViewTransform(state.camera, size.width.toDouble(), size.height.toDouble(), pixelsPerUnit)
    val (fx, fy) = before.toWorld(focus.x.toDouble(), focus.y.toDouble())
    val zoom = (state.camera.zoom * factor).coerceIn(0.1, 10.0)
    val scale = pixelsPerUnit * zoom
    // Keep (fx, fy) under the focus point after zooming, then apply the pan.
    val centerX = fx - (focus.x - size.width / 2.0) / scale - pan.x / scale
    val centerY = fy - (focus.y - size.height / 2.0) / scale - pan.y / scale
    return state.camera.copy(centerX = centerX, centerY = centerY, zoom = zoom)
}
