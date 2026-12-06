package dev.spawnkit.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableChipColors
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.editor.StudioIcon
import dev.spawnkit.app.editor.ToolIcon
import dev.spawnkit.render.Grayscale
import androidx.compose.material3.Button as MaterialButton
import androidx.compose.material3.FilterChip as MaterialFilterChip
import androidx.compose.material3.OutlinedButton as MaterialOutlinedButton
import androidx.compose.material3.TextButton as MaterialTextButton

/*
 * The builder's controls (C19). Material 3 buttons draw pills whatever the theme's shapes say, so these keep
 * Material's behaviour and parameters but use the theme's 6 dp corner, a 48 dp minimum height and a 2 dp focus ring
 * drawn 3 dp outside the control. Builder code imports these instead of the Material controls (ThemeGuardTest).
 */

/** A 2 dp ring in [color], 3 dp outside the bounds, while [interactionSource] is focused. */
@Composable
internal fun Modifier.focusRing(
    interactionSource: MutableInteractionSource,
    color: Color = MaterialTheme.colorScheme.onBackground,
): Modifier {
    val focused by interactionSource.collectIsFocusedAsState()
    if (!focused) return this
    return drawWithContent {
        drawContent()
        val gap = 3.dp.toPx()
        drawRoundRect(
            color,
            topLeft = Offset(-gap, -gap),
            size = Size(size.width + 2 * gap, size.height + 2 * gap),
            cornerRadius = CornerRadius(6.dp.toPx() + gap),
            style = Stroke(2.dp.toPx()),
        )
    }
}

/**
 * Text for AI features, drawn with [Grayscale.AiGradient] (silver brightening to white) instead of one flat colour, so
 * AI stands apart from other text without leaving the grayscale palette (good_ideas #11).
 */
@Composable
internal fun AiText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    fontWeight: FontWeight? = null,
) {
    Text(text, modifier, style = style.copy(brush = Brush.linearGradient(Grayscale.AiGradient)), fontWeight = fontWeight)
}

/** A filled primary button: white on the dark workspace. */
@Composable
internal fun Button(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.buttonColors(),
    border: BorderStroke? = null,
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    // An enabled primary button is shaded from top to bottom, so it reads as raised (good_ideas #11). Buttons given
    // their own colours keep them.
    val shaded = enabled && colors == ButtonDefaults.buttonColors()
    val shape = MaterialTheme.shapes.small
    MaterialButton(
        onClick,
        modifier
            .heightIn(min = 48.dp)
            .focusRing(interaction)
            .then(
                if (shaded) {
                    Modifier.background(
                        Brush.verticalGradient(listOf(Grayscale.ActionTop, Grayscale.ActionBottom)),
                        shape,
                    )
                } else {
                    Modifier
                },
            ),
        enabled = enabled,
        shape = shape,
        colors = if (shaded) colors.copy(containerColor = Color.Transparent) else colors,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interaction,
        content = content,
    )
}

/** An outlined button: a 1 dp outline around ink text. */
@Composable
internal fun OutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.outlinedButtonColors(),
    border: BorderStroke? = ButtonDefaults.outlinedButtonBorder(enabled),
    contentPadding: PaddingValues = ButtonDefaults.ContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    MaterialOutlinedButton(
        onClick,
        modifier.heightIn(min = 48.dp).focusRing(interaction),
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        colors = colors,
        border = border,
        contentPadding = contentPadding,
        interactionSource = interaction,
        content = content,
    )
}

/** A plain button: ink text with no outline. */
@Composable
internal fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors = ButtonDefaults.textButtonColors(),
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    MaterialTextButton(
        onClick,
        modifier.heightIn(min = 48.dp).focusRing(interaction),
        enabled = enabled,
        shape = MaterialTheme.shapes.small,
        colors = colors,
        contentPadding = contentPadding,
        interactionSource = interaction,
        content = content,
    )
}

/** A filter chip with the 6 dp corner; selected chips sit on the raised fill. */
@Composable
internal fun FilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
    trailingIcon: @Composable (() -> Unit)? = null,
    colors: SelectableChipColors = FilterChipDefaults.filterChipColors(),
) {
    val interaction = remember { MutableInteractionSource() }
    MaterialFilterChip(
        selected,
        onClick,
        label,
        modifier.focusRing(interaction),
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        shape = MaterialTheme.shapes.small,
        colors = colors,
        interactionSource = interaction,
    )
}

/** The drawn warning shape, announced as "Warning". Warnings pair it with text instead of using a colour. */
@Composable
internal fun WarningIcon(modifier: Modifier = Modifier) {
    StudioIcon(ToolIcon.Warning, modifier.semantics { contentDescription = "Warning" })
}

/** A warning: the drawn warning shape followed by [message]. [textModifier] goes on the text (for its test tag). */
@Composable
internal fun WarningText(
    message: String,
    modifier: Modifier = Modifier,
    textModifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.bodySmall,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        WarningIcon()
        Text(message, textModifier, style = style, color = MaterialTheme.colorScheme.onSurface)
    }
}

/**
 * A colour swatch for game colours (C19). The chosen one has a two-tone ring, a 2 dp ink ring then a 2 dp gap of the
 * workspace colour, so it reads on white and black swatches alike; the others have a 1 dp outline.
 */
@Composable
internal fun SwatchDot(
    color: Color,
    chosen: Boolean,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    androidx.compose.foundation.layout.Box(
        modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(if (chosen) scheme.onBackground else scheme.outline)
            .padding(if (chosen) 2.dp else 1.dp)
            .background(scheme.background, CircleShape)
            .padding(if (chosen) 2.dp else 0.dp)
            .background(color, CircleShape),
    )
}
