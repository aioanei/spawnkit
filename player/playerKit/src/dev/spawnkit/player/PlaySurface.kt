package dev.spawnkit.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.spawnkit.gameplay.StandardActions
import dev.spawnkit.graphics.CameraView
import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.graphics.ViewTransform
import dev.spawnkit.graphics.renderList
import dev.spawnkit.render.CanvasStyle
import dev.spawnkit.render.Grayscale
import dev.spawnkit.render.RuntimeCanvas
import dev.spawnkit.render.argb

/** Where play sounds go. Hosts and tests can provide [SilentSound] or their own output. */
val LocalSoundOutput = staticCompositionLocalOf<SoundOutput> { platformSoundOutput() }

/**
 * The running game; with [showBoxes], every object's touching box is outlined (#135). Pointers are converted to world units through the camera the player sees and delivered to the
 * play world, so rules can use `tapped()`; on-screen controls hold the standard actions on touch screens. The scene's
 * own camera wins; [fallbackCamera] is used when the scene has none.
 */
@Composable
fun PlaySurface(
    session: PlaySession,
    graphics: Graphics2D,
    fallbackCamera: CameraView,
    pixelsPerUnit: Double,
    touchControls: Boolean,
    focus: FocusRequester? = null,
    images: Map<String, ImageBitmap> = emptyMap(),
    showBoxes: Boolean = false,
) {
    PlayLoop(session, LocalSoundOutput.current)
    // Reading frame subscribes to every presented frame.
    session.frame
    val frame = graphics.renderList(session.scene.world)
    val camera = frame.camera ?: fallbackCamera
    val (shakeX, shakeY) = session.effects.cameraOffset()
    val shaken = camera.copy(centerX = camera.centerX + shakeX, centerY = camera.centerY + shakeY)
    val view by rememberUpdatedState(camera)
    val shown by rememberUpdatedState(frame)
    var size by remember { mutableStateOf(IntSize.Zero) }
    val ids = remember(session) { mutableMapOf<Long, Int>() }
    Box(Modifier.fillMaxSize()) {
        RuntimeCanvas(
            frame,
            Modifier
                .fillMaxSize()
                .onSizeChanged { size = it }
                .pointerInput(session) {
                    awaitPointerEventScope {
                        var next = 1
                        while (true) {
                            val event = awaitPointerEvent()
                            val transform = ViewTransform(view, size.width.toDouble(), size.height.toDouble(), pixelsPerUnit)
                            for (change in event.changes) {
                                val id = ids.getOrPut(change.id.value) { next++ }
                                // Taps on the camera's labels and buttons land on them in every view (RenderList.toWorld).
                                val (x, y) = shown.toWorld(transform, change.position.x.toDouble(), change.position.y.toDouble())
                                when {
                                    change.pressed && !change.previousPressed -> {
                                        focus?.requestFocus()
                                        session.pointerDown(id, x, y)
                                    }

                                    change.pressed -> {
                                        session.pointerMoved(id, x, y)
                                    }

                                    change.previousPressed -> {
                                        session.pointerUp(id)
                                        ids -= change.id.value
                                    }
                                }
                                change.consume()
                            }
                        }
                    }
                },
            camera = shaken,
            pixelsPerUnit = pixelsPerUnit.toFloat(),
            images = images,
            hidden = session.effects.hidden(session.scene.world),
            style = CanvasStyle(showBoxes = showBoxes),
        )
        EffectsLayer(session.effects, shaken, pixelsPerUnit)
        if (touchControls) {
            TouchControls(session, Modifier.align(Alignment.BottomCenter))
        }
    }
}

/**
 * Applies a play key to [this] session: arrows/WASD hold the movement actions and Space holds jump. Returns `false`
 * for keys that are not play keys, so hosts can handle them (the builder stops play on Escape).
 */
fun PlaySession.handlePlayKey(event: KeyEvent): Boolean {
    val action = PlayKeys[event.key] ?: return false
    when (event.type) {
        KeyEventType.KeyDown -> press(action, "keyboard:${event.key}")
        KeyEventType.KeyUp -> release(action, "keyboard:${event.key}")
        else -> return false
    }
    return true
}

/** Keys that hold the standard actions while playing. */
private val PlayKeys: Map<Key, String> =
    mapOf(
        Key.DirectionLeft to StandardActions.LEFT,
        Key.A to StandardActions.LEFT,
        Key.DirectionRight to StandardActions.RIGHT,
        Key.D to StandardActions.RIGHT,
        Key.DirectionUp to StandardActions.UP,
        Key.W to StandardActions.UP,
        Key.DirectionDown to StandardActions.DOWN,
        Key.S to StandardActions.DOWN,
        Key.Spacebar to StandardActions.JUMP,
    )

/**
 * Large hold-to-press buttons for the standard actions, for phones and tablets without a keyboard. Drawn over the game
 * in the grayscale style (C19): 64 dp squares with 6 dp corners on a translucent panel with an outline, and Jump as the
 * white primary action. Icons are drawn: arrow and chevron characters have colour emoji forms in some browsers. Only the
 * buttons the scene plays with show ([PlaySession.controls]), so a title screen or a tapping game keeps its whole screen.
 */
@Composable
private fun TouchControls(
    session: PlaySession,
    modifier: Modifier = Modifier,
) {
    val used = session.controls

    fun shows(action: String) = used == null || action in used
    if (StandardActions.ALL.none { (id, _) -> shows(id) }) return
    Row(
        modifier.fillMaxWidth().padding(12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (shows(StandardActions.LEFT)) ControlButton(session, StandardActions.LEFT, "Left") { ControlIcon(ControlGlyph.Left, it) }
            if (shows(StandardActions.RIGHT)) ControlButton(session, StandardActions.RIGHT, "Right") { ControlIcon(ControlGlyph.Right, it) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shows(StandardActions.UP)) ControlButton(session, StandardActions.UP, "Up") { ControlIcon(ControlGlyph.Up, it) }
                if (shows(StandardActions.DOWN)) ControlButton(session, StandardActions.DOWN, "Down") { ControlIcon(ControlGlyph.Down, it) }
            }
            if (shows(StandardActions.JUMP)) {
                ControlButton(session, StandardActions.JUMP, "Jump", primary = true) { ControlIcon(ControlGlyph.Jump, it) }
            }
        }
    }
}

private val ControlShape = RoundedCornerShape(6.dp)

@Composable
private fun ControlButton(
    session: PlaySession,
    actionId: String,
    description: String,
    primary: Boolean = false,
    symbol: @Composable (Color) -> Unit,
) {
    var pressed by remember { mutableStateOf(false) }
    val fill =
        when {
            primary && pressed -> Grayscale.Muted
            primary -> Grayscale.Action
            pressed -> Grayscale.Raised
            else -> Grayscale.Panel.copy(alpha = 0.8f)
        }
    Box(
        Modifier
            .size(64.dp)
            .background(fill, ControlShape)
            .border(1.dp, if (primary) Grayscale.Action else Grayscale.Outline, ControlShape)
            .semantics { contentDescription = description }
            .testTag("control:$actionId")
            .pointerInput(session) {
                detectTapGestures(onPress = {
                    pressed = true
                    session.press(actionId, "touch")
                    try {
                        tryAwaitRelease()
                    } finally {
                        pressed = false
                        session.release(actionId, "touch")
                    }
                })
            },
        contentAlignment = Alignment.Center,
        content = { symbol(if (primary) Grayscale.ActionInk else Grayscale.Ink) },
    )
}

private enum class ControlGlyph { Left, Right, Up, Down, Jump }

/** Line icons on a 24-unit grid: arrows for moving sideways, chevrons for up and down, and an arrow to a line for Jump. */
@Composable
private fun ControlIcon(
    glyph: ControlGlyph,
    color: Color,
) {
    Canvas(Modifier.size(26.dp)) {
        val unit = size.width / 24f
        val stroke = Stroke(2.2f * unit, cap = StrokeCap.Round, join = StrokeJoin.Round)

        fun line(vararg points: Pair<Float, Float>) =
            drawPath(
                Path().apply {
                    points.forEachIndexed { i, (x, y) -> if (i == 0) moveTo(x * unit, y * unit) else lineTo(x * unit, y * unit) }
                },
                color,
                style = stroke,
            )
        when (glyph) {
            ControlGlyph.Left -> {
                line(19f to 12f, 5f to 12f)
                line(11f to 6f, 5f to 12f, 11f to 18f)
            }

            ControlGlyph.Right -> {
                line(5f to 12f, 19f to 12f)
                line(13f to 6f, 19f to 12f, 13f to 18f)
            }

            ControlGlyph.Up -> {
                line(6f to 15f, 12f to 9f, 18f to 15f)
            }

            ControlGlyph.Down -> {
                line(6f to 9f, 12f to 15f, 18f to 9f)
            }

            ControlGlyph.Jump -> {
                line(5f to 4f, 19f to 4f)
                line(12f to 20f, 12f to 8f)
                line(7f to 13f, 12f to 8f, 17f to 13f)
            }
        }
    }
}

/** Burst pieces and the screen flash, drawn over the game through the same camera (#134). */
@Composable
private fun EffectsLayer(
    effects: PlayEffects,
    camera: CameraView,
    pixelsPerUnit: Double,
) {
    val particles = effects.particles
    val flash = effects.flash()
    if (particles.isEmpty() && flash == null) return
    Canvas(Modifier.fillMaxSize().testTag("play-effects")) {
        val view = ViewTransform(camera, size.width.toDouble(), size.height.toDouble(), pixelsPerUnit)
        val piece = (PIECE_SIZE * pixelsPerUnit).toFloat()
        for (particle in particles) {
            val (x, y) = view.worldToScreen.apply(particle.x, particle.y)
            drawRect(argb(particle.color), Offset(x.toFloat() - piece / 2, y.toFloat() - piece / 2), Size(piece, piece))
        }
        flash?.let { (color, alpha) -> drawRect(argb(color).copy(alpha = alpha)) }
    }
}

private const val PIECE_SIZE = 0.15

/** Steps the play world at a fixed 60 Hz, independent of the display refresh rate, and plays the sounds rules ask for. */
@Composable
private fun PlayLoop(
    session: PlaySession,
    sound: SoundOutput,
) {
    // Music stops while the app or the browser tab is put away, and starts again when it comes back (#147).
    var away by remember { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle, sound) {
        val observer =
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_STOP -> {
                        away = true
                        sound.music(null)
                    }

                    Lifecycle.Event.ON_START -> {
                        away = false
                    }

                    else -> {}
                }
            }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    LaunchedEffect(session) {
        val stepNanos = 1_000_000_000L / 60
        var last = withFrameNanos { it }
        var accumulator = 0L
        while (true) {
            withFrameNanos { now ->
                accumulator += (now - last).coerceAtMost(250_000_000L)
                last = now
                while (accumulator >= stepNanos) {
                    if (!session.scene.world.isFaulted && !session.paused) {
                        session.scene.world.submitInput(session.nextInput())
                        session.scene.world.step()
                        session.afterTick()
                    }
                    accumulator -= stepNanos
                }
                session.effects.takeSounds().forEach(sound::play)
                // The scene's song loops; the same song again keeps playing, another scene's song replaces it (#147).
                sound.music(if (away) null else session.music)
                session.frame++
            }
        }
    }
    DisposableEffect(session, sound) { onDispose { sound.music(null) } }
}
