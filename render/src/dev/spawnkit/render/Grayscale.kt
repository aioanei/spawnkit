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
}
