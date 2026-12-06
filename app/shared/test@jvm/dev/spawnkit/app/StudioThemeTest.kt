package dev.spawnkit.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toAwtImage
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getBoundsInRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.runDesktopComposeUiTest
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.ui.Button
import dev.spawnkit.render.Grayscale
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The builder's grayscale theme (C19): every colour role, contrast, type and the 6 dp control shape. */
@OptIn(ExperimentalTestApi::class)
class StudioThemeTest {
    private val roles: Map<String, Color> =
        ColorScheme::class.java.methods
            .filter { it.parameterCount == 0 && it.name.startsWith("get") && it.returnType == Long::class.javaPrimitiveType }
            .associate { it.name.removePrefix("get").substringBefore('-') to Color((it.invoke(SpawnKitColors) as Long).toULong()) }

    private fun luminance(color: Color): Double {
        fun channel(value: Float): Double = if (value <= 0.03928f) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
        return 0.2126 * channel(color.red) + 0.7152 * channel(color.green) + 0.0722 * channel(color.blue)
    }

    private fun contrast(
        a: Color,
        b: Color,
    ): Double {
        val (light, dark) = listOf(luminance(a), luminance(b)).sortedDescending()
        return (light + 0.05) / (dark + 0.05)
    }

    @Test
    fun everyColourRoleIsAGrayOrTheScrim() {
        assertTrue(roles.size >= 48, "expected every ColorScheme role, found ${roles.keys}")
        roles.forEach { (name, color) ->
            assertTrue(color.red == color.green && color.green == color.blue, "$name is not gray: $color")
        }
    }

    @Test
    fun rolesFollowTheDesignTokens() {
        val scheme = SpawnKitColors
        assertEquals(Grayscale.Base, scheme.background)
        assertEquals(Grayscale.Panel, scheme.surface)
        assertEquals(Grayscale.Panel, scheme.surfaceTint, "no tonal tint")
        assertEquals(Grayscale.Raised, scheme.surfaceVariant)
        assertEquals(Grayscale.Ink, scheme.onSurface)
        assertEquals(Grayscale.Muted, scheme.onSurfaceVariant)
        assertEquals(Grayscale.Outline, scheme.outline)
        assertEquals(Grayscale.Divider, scheme.outlineVariant)
        assertEquals(Grayscale.Action, scheme.primary)
        assertEquals(Grayscale.ActionInk, scheme.onPrimary)
        assertEquals(Grayscale.Action, scheme.tertiary)
        assertEquals(Color(0xFF121212), Grayscale.Base)
        assertEquals(Color(0xFFF5F5F5), Grayscale.Ink)
    }

    @Test
    fun textAndOutlinesMeetContrast() {
        val scheme = SpawnKitColors
        assertTrue(contrast(scheme.onSurface, scheme.surface) >= 7.0)
        assertTrue(contrast(scheme.onBackground, scheme.background) >= 7.0)
        assertTrue(contrast(scheme.onSurfaceVariant, scheme.surface) >= 4.5)
        assertTrue(contrast(scheme.onSurfaceVariant, scheme.surfaceVariant) >= 4.5)
        assertTrue(contrast(scheme.onPrimary, scheme.primary) >= 7.0)
        assertTrue(contrast(scheme.onError, scheme.error) >= 7.0)
        assertTrue(contrast(scheme.outline, scheme.surfaceVariant) >= 3.0)
        assertTrue(contrast(scheme.outline, scheme.background) >= 3.0)
    }

    @Test
    fun labelsAreSemiboldAndShapesAreSixDp() {
        listOf(StudioTypography.labelLarge, StudioTypography.labelMedium, StudioTypography.labelSmall, StudioTypography.titleMedium)
            .forEach { assertTrue((it.fontWeight ?: FontWeight.Normal) >= FontWeight.SemiBold, "$it") }
        val six = RoundedCornerShape(6.dp)
        listOf(StudioShapes.extraSmall, StudioShapes.small, StudioShapes.medium, StudioShapes.large, StudioShapes.extraLarge)
            .forEach { assertEquals(six, it) }
    }

    @Test
    fun studioThemeProvidesTheGrayscaleScheme() =
        runDesktopComposeUiTest(width = 200, height = 100) {
            var seen: ColorScheme? = null
            setContent { StudioTheme { seen = MaterialTheme.colorScheme } }
            waitForIdle()
            assertEquals(SpawnKitColors, seen)
        }

    @Test
    fun buttonsHaveSixDpCornersAndATouchSizedHeight() =
        runDesktopComposeUiTest(width = 300, height = 120) {
            setContent { StudioTheme { Button({}, Modifier.testTag("b")) { Text("Play") } } }
            waitForIdle()
            val bounds = onNodeWithTag("b").getBoundsInRoot()
            assertTrue(bounds.bottom - bounds.top >= 48.dp, "height ${bounds.bottom - bounds.top}")
            val image = onNodeWithTag("b").captureToImage().toAwtImage() as BufferedImage
            // A pill (radius = half the height) leaves this point empty; a 6 dp corner fills it with the primary fill,
            // which is shaded from ActionTop to ActionBottom (good_ideas #11).
            val corner = image.getRGB(4, 10)
            val (top, bottom) = Grayscale.ActionTop.toArgb() to Grayscale.ActionBottom.toArgb()
            assertTrue((corner and 255) in (bottom and 255)..(top and 255), "corner ${Integer.toHexString(corner)} is the fill")
        }
}
