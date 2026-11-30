package dev.spawnkit.app

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/** Creator chrome uses a dark cutting-mat palette and a yellow action accent. */
internal val SpawnKitColors =
    darkColorScheme(
        primary = Color(0xFFF6C343),
        onPrimary = Color(0xFF2A2206),
        secondary = Color(0xFFADD2C1),
        tertiary = Color(0xFFF6C343),
        onTertiary = Color(0xFF2A2206),
        background = Color(0xFF111C18),
        surface = Color(0xFF182520),
        surfaceVariant = Color(0xFF263630),
        onBackground = Color(0xFFE6ECE9),
        onSurface = Color(0xFFE6ECE9),
        onSurfaceVariant = Color(0xFFB4C4BD),
        outline = Color(0xFF7D948A),
        error = Color(0xFFFFB4A7),
        onError = Color(0xFF410001),
    )
