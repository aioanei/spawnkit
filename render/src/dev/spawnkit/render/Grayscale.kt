package dev.spawnkit.render

import androidx.compose.ui.graphics.Color

/**
 * SpawnKit's grayscale chrome palette (C19, the owner's design system), dark variant. The builder, the player's
 * controls and messages, and the empty canvas use it; game content keeps its authored colours. The light variant
 * lives in the Arcade page's CSS.
 */
object Grayscale {
    /** Workspace and stage background. */
    val Base = Color(0xFF121212)

    /** Tool panels, one step above the workspace. */
    val Panel = Color(0xFF1C1C1C)

    /** Raised or selected rows and hover fills. */
    val Raised = Color(0xFF2A2A2A)

    /** Text, corner marks and the selected-row bar. */
    val Ink = Color(0xFFF5F5F5)

    /** Secondary text. */
    val Muted = Color(0xFFB8B8B8)

    /** Interactive outlines: control borders, the stage frame, cards. */
    val Outline = Color(0xFF757575)

    /** Straight panel divisions. */
    val Divider = Color(0xFF3D3D3D)

    /** Primary action fill (Play, Send) and focus. */
    val Action = Color(0xFFF5F5F5)

    /** Text and icons on [Action]. */
    val ActionInk = Color(0xFF171717)

    /** Top of a primary action's fill: a touch brighter than [Action], so the button reads as raised. */
    val ActionTop = Color(0xFFFFFFFF)

    /** Bottom of a primary action's fill. */
    val ActionBottom = Color(0xFFD9D9D9)

    /**
     * AI text, from left to right: silver brightening to white, so the end of a label ("…with AI") shines most. AI
     * features read apart from other text without leaving the grayscale palette.
     */
    val AiGradient = listOf(Color(0xFF9A9A9A), Color(0xFFD8D8D8), Color(0xFFFFFFFF))
}
