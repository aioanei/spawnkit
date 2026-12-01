package dev.spawnkit.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.spawnkit.render.Grayscale

/**
 * Creator chrome follows the owner's grayscale design system (C19): a near-black workspace, panels one step above
 * it, ink text, and solid white for the primary action. Every Material role is set so nothing falls back to
 * Material's default palette, and the surface tint equals the panel so elevation never tints a surface. Errors are
 * shown in ink and always paired with a warning icon and text (`WarningText`).
 */
internal val SpawnKitColors =
    darkColorScheme(
        primary = Grayscale.Action,
        onPrimary = Grayscale.ActionInk,
        primaryContainer = Grayscale.Raised,
        onPrimaryContainer = Grayscale.Ink,
        inversePrimary = Grayscale.ActionInk,
        secondary = Grayscale.Muted,
        onSecondary = Grayscale.ActionInk,
        secondaryContainer = Grayscale.Raised,
        onSecondaryContainer = Grayscale.Ink,
        tertiary = Grayscale.Action,
        onTertiary = Grayscale.ActionInk,
        tertiaryContainer = Grayscale.Raised,
        onTertiaryContainer = Grayscale.Ink,
        background = Grayscale.Base,
        onBackground = Grayscale.Ink,
        surface = Grayscale.Panel,
        onSurface = Grayscale.Ink,
        surfaceVariant = Grayscale.Raised,
        onSurfaceVariant = Grayscale.Muted,
        surfaceTint = Grayscale.Panel,
        inverseSurface = Grayscale.Ink,
        inverseOnSurface = Grayscale.ActionInk,
        error = Grayscale.Ink,
        onError = Grayscale.ActionInk,
        errorContainer = Grayscale.Raised,
        onErrorContainer = Grayscale.Ink,
        outline = Grayscale.Outline,
        outlineVariant = Grayscale.Divider,
        scrim = Color.Black,
        surfaceBright = Grayscale.Raised,
        surfaceContainer = Grayscale.Panel,
        surfaceContainerHigh = Grayscale.Panel,
        surfaceContainerHighest = Grayscale.Raised,
        surfaceContainerLow = Grayscale.Panel,
        surfaceContainerLowest = Grayscale.Base,
        surfaceDim = Grayscale.Base,
        primaryFixed = Grayscale.Action,
        primaryFixedDim = Grayscale.Muted,
        onPrimaryFixed = Grayscale.ActionInk,
        onPrimaryFixedVariant = Grayscale.ActionInk,
        secondaryFixed = Grayscale.Raised,
        secondaryFixedDim = Grayscale.Panel,
        onSecondaryFixed = Grayscale.Ink,
        onSecondaryFixedVariant = Grayscale.Muted,
        tertiaryFixed = Grayscale.Action,
        tertiaryFixedDim = Grayscale.Muted,
        onTertiaryFixed = Grayscale.ActionInk,
        onTertiaryFixedVariant = Grayscale.ActionInk,
    )

private fun TextStyle.semibold(): TextStyle = copy(fontWeight = FontWeight.SemiBold)

/** Material sizes in sp (they follow the system text size) with semibold titles and labels, per the design system. */
internal val StudioTypography: Typography =
    Typography().run {
        copy(
            titleLarge = titleLarge.semibold(),
            titleMedium = titleMedium.semibold(),
            titleSmall = titleSmall.semibold(),
            labelLarge = labelLarge.semibold(),
            labelMedium = labelMedium.semibold(),
            labelSmall = labelSmall.semibold(),
            headlineSmall = headlineSmall.semibold(),
            headlineMedium = headlineMedium.semibold(),
        )
    }

private val Corner = RoundedCornerShape(6.dp)

/** Controls, fields, menus and dialogs use one 6 dp corner; panel divisions stay straight. */
internal val StudioShapes = Shapes(extraSmall = Corner, small = Corner, medium = Corner, large = Corner, extraLarge = Corner)

/** Sizes from the design system. */
internal object StudioDimens {
    /** Spacing step of 4 dp. */
    val Space1: Dp = 4.dp

    /** Spacing step of 8 dp. */
    val Space2: Dp = 8.dp

    /** Spacing step of 12 dp. */
    val Space3: Dp = 12.dp

    /** Spacing step of 16 dp. */
    val Space4: Dp = 16.dp

    /** Spacing step of 24 dp. */
    val Space6: Dp = 24.dp

    /** Smallest touch target for any control. */
    val Control: Dp = 48.dp

    /** Builder top bar height. */
    val TopBar: Dp = 64.dp

    /** Expanded layout: the left tools column. */
    val LeftColumn: Dp = 208.dp

    /** Expanded layout: the right panel. */
    val RightPanel: Dp = 296.dp

    /** Smallest stage padding around the game in the expanded layout. */
    val StageMin: Dp = 20.dp

    /** Largest stage padding around the game in the expanded layout. */
    val StageMax: Dp = 62.dp

    /** Stage padding on phones. */
    val StagePhone: Dp = 18.dp

    /** Corner mark arm length. */
    val MarkLength: Dp = 12.dp

    /** Corner mark thickness. */
    val MarkWidth: Dp = 2.dp

    /** Distance of the corner marks outside the frame. */
    val MarkOffset: Dp = 5.dp

    /** Hairlines: dividers, frames and outlines. */
    val Rule: Dp = 1.dp

    /** The active tab's underline and the selected row's bar. */
    val Underline: Dp = 2.dp
}

/** The builder's theme: grayscale colours, semibold labels and 6 dp shapes. */
@Composable
internal fun StudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = SpawnKitColors, typography = StudioTypography, shapes = StudioShapes, content = content)
}
