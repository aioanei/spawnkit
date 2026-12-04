package dev.spawnkit.player

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.spawnkit.editing.GamePackage
import dev.spawnkit.editing.capabilityProblems
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.graphics.CameraView
import dev.spawnkit.render.Grayscale

/** World units are drawn this many density-independent pixels wide, the same scale the builder uses. */
const val PLAYER_UNIT_DP: Float = 48f

/**
 * Plays [pkg] as a standalone game with the same engine, rules and input path as the builder's Play mode. A game
 * that needs capabilities this player does not install is explained instead of being run with parts missing.
 */
@Composable
fun GamePlayer(
    pkg: GamePackage,
    touchControls: Boolean,
    modifier: Modifier = Modifier,
    adReporter: AdReporter? = null,
    purchaseReporter: PurchaseReporter? = null,
) {
    val engine = remember { StandardEngine() }
    val problems = remember(pkg) { pkg.project.capabilityProblems(engine.runtime) }
    if (problems.isNotEmpty()) {
        PlayerMessage("${pkg.title} can't run in this player", problems, modifier)
        return
    }
    val session =
        remember(pkg) { engine.playSession(pkg.project, pkg.startScene) }
    val focus = remember { FocusRequester() }
    val images = rememberProjectImages(pkg.project.images)
    val pixelsPerUnit = with(LocalDensity.current) { PLAYER_UNIT_DP.dp.toPx().toDouble() }
    Box(
        modifier
            .fillMaxSize()
            .background(PlayerBackground)
            .testTag("game-player")
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { session.handlePlayKey(it) },
    ) {
        PlaySurface(session, engine.graphics, CameraView(zoom = 1.0), pixelsPerUnit, touchControls, focus, images)
        AdLayer(session, pkg.project.ads, pkg.startScene, adReporter)
        PurchaseLayer(session, purchaseReporter)
        DialogueLayer(session)
        RuleProblemBanner(session, engine, pkg, Modifier.align(Alignment.TopCenter))
    }
    LaunchedEffect(session) { focus.requestFocus() }
}

/** Explains rules that stopped or could not run, so a released game never looks frozen without a reason. */
@Composable
private fun RuleProblemBanner(
    session: PlaySession,
    engine: StandardEngine,
    pkg: GamePackage,
    modifier: Modifier,
) {
    // Re-checked after every presented frame: faults happen while playing.
    session.frame
    val problem = ruleProblem(session, engine, pkg) ?: return
    // A warning shape and text on a panel, as in the builder: no red needed to tell it is a problem (C19).
    val shape = RoundedCornerShape(6.dp)
    Row(
        modifier
            .padding(12.dp)
            .background(Grayscale.Panel, shape)
            .border(1.dp, Grayscale.Outline, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        WarningShape()
        Text(problem, color = Grayscale.Ink, fontSize = 15.sp, modifier = Modifier.testTag("player-problem"))
    }
}

/** The drawn warning triangle, announced as "Warning". */
@Composable
private fun WarningShape() {
    Canvas(Modifier.size(18.dp).semantics { contentDescription = "Warning" }) {
        val w = size.width
        val stroke = Stroke(1.6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val triangle =
            Path().apply {
                moveTo(w * 0.5f, w * 0.12f)
                lineTo(w * 0.92f, w * 0.86f)
                lineTo(w * 0.08f, w * 0.86f)
                close()
            }
        drawPath(triangle, Grayscale.Ink, style = stroke)
        drawLine(Grayscale.Ink, Offset(w * 0.5f, w * 0.4f), Offset(w * 0.5f, w * 0.6f), stroke.width, StrokeCap.Round)
        drawCircle(Grayscale.Ink, stroke.width * 0.7f, Offset(w * 0.5f, w * 0.73f))
    }
}

/** The builder's play-status wording without technical details: runtime faults first, then rules that could not run. */
internal fun ruleProblem(
    session: PlaySession,
    engine: StandardEngine,
    pkg: GamePackage,
): String? {
    session.message?.let { return it }
    val world = session.scene.world
    val objects =
        pkg.project
            .scene(session.sceneId ?: pkg.startScene)
            ?.objects
            .orEmpty()
            .associateBy { it.id }
    for (entity in world.entities(engine.programs.behavior)) {
        world.get(entity, engine.programs.behavior)?.fault ?: continue
        val name = session.scene.objectId(entity)?.let { objects[it]?.name } ?: "An object"
        return "$name's rules stopped working, so it no longer reacts"
    }
    val broken =
        session.scene.diagnostics.keys
            .mapNotNull { objects[it]?.name }
    if (broken.isEmpty()) return null
    return "${broken.joinToString()} ${if (broken.size == 1) "has rules that can't run" else "have rules that can't run"}, so " +
        "${if (broken.size == 1) "it plays" else "they play"} without them"
}

/** A full-screen explanation shown instead of a game, for example when the game file is missing or unsupported. */
@Composable
fun PlayerMessage(
    title: String,
    details: List<String> = emptyList(),
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxSize()
            .background(PlayerBackground)
            .testTag("player-message-screen")
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(title, color = Grayscale.Ink, fontSize = 22.sp, modifier = Modifier.testTag("player-message"))
            details.forEach { Text(it, color = Grayscale.Muted, fontSize = 16.sp) }
        }
    }
}

/** The player's chrome background: the grayscale workspace base, the same as the empty canvas (C19). */
private val PlayerBackground = Grayscale.Base
