package dev.spawnkit.app.assistant

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.spawnkit.app.editor.StudioIcon
import dev.spawnkit.app.editor.ToolIcon

/** Indent of the AI thread: the prompt and the change sit to the right of the connector rule (C19). */
internal val ThreadIndent = 19.dp

/** The creator's prompt as a quote block, indented to meet the thread's connector rule. */
@Composable
internal fun PromptQuote(
    text: String,
    modifier: Modifier = Modifier,
) {
    Box(Modifier.fillMaxWidth().padding(start = ThreadIndent)) {
        Text(
            text,
            modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(5.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/**
 * What came of a prompt, joined to it by a 1 dp rule that ends in a hollow square marker beside [content], so the
 * prompt reads as connected to the scene and object it changed.
 */
@Composable
internal fun ThreadResult(content: @Composable () -> Unit) {
    val rule = MaterialTheme.colorScheme.outline
    val ink = MaterialTheme.colorScheme.onSurface
    val panel = MaterialTheme.colorScheme.surface
    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
        Box(
            Modifier.width(ThreadIndent).fillMaxHeight().drawBehind {
                val x = 5.dp.toPx()
                // From the prompt above, past the list gap, down into the marker.
                drawLine(rule, Offset(x, -24.dp.toPx()), Offset(x, 23.dp.toPx()), 1.dp.toPx())
                val side = 10.dp.toPx()
                val top = 18.dp.toPx()
                drawRoundRect(panel, Offset(0f, top), Size(side, side), CornerRadius(2.dp.toPx()))
                val stroke = 2.dp.toPx()
                drawRoundRect(
                    ink,
                    Offset(stroke / 2, top + stroke / 2),
                    Size(side - stroke, side - stroke),
                    CornerRadius(2.dp.toPx()),
                    style = Stroke(stroke),
                )
            },
        )
        Box(Modifier.weight(1f)) { content() }
    }
}

/**
 * One change: "object · scene", what changed, the value before and after side by side, and the rule behind a "See the
 * rule" disclosure. [tag] marks the card, [ruleTag] the disclosure.
 */
@Composable
internal fun ChangeCardView(
    card: ChangeCard,
    tag: String,
    ruleTag: String,
) {
    var open by remember(card) { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Column(Modifier.fillMaxWidth().testTag(tag).semantics(mergeDescendants = true) {}) {
        Text(
            card.title,
            Modifier.padding(start = 11.dp, end = 11.dp, top = 10.dp),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
        )
        card.property?.let {
            Text(it, Modifier.padding(horizontal = 11.dp), style = MaterialTheme.typography.bodySmall, color = muted)
        }
        if (card.before != null || card.after != null) {
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = 11.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ValueBox("Before", card.before ?: "None", MaterialTheme.colorScheme.surface, Modifier.weight(1f))
                CompositionLocalProvider(LocalContentColor provides muted) { StudioIcon(ToolIcon.ArrowRight) }
                ValueBox("After", card.after ?: "None", MaterialTheme.colorScheme.surfaceVariant, Modifier.weight(1f))
            }
        } else {
            Box(Modifier.height(8.dp))
        }
        if (card.rule.isNotEmpty()) RuleDisclosure(card, open, { open = !open }, ruleTag)
    }
}

@Composable
private fun ValueBox(
    label: String,
    value: String,
    background: Color,
    modifier: Modifier,
) {
    Column(modifier.fillMaxHeight().background(background, RoundedCornerShape(4.dp)).padding(horizontal = 6.dp, vertical = 4.dp)) {
        Text(label, fontSize = 11.7.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, fontSize = 13.8.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun RuleDisclosure(
    card: ChangeCard,
    open: Boolean,
    toggle: () -> Unit,
    tag: String,
) {
    val dashes = MaterialTheme.colorScheme.outline
    Column(
        Modifier.fillMaxWidth().drawBehind {
            val line = 1.dp.toPx()
            drawLine(
                dashes,
                Offset(0f, line / 2),
                Offset(size.width, line / 2),
                line,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())),
            )
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clickable(role = Role.Button, onClick = toggle)
                .semantics { stateDescription = if (open) "Shown" else "Hidden" }
                .testTag(tag)
                .padding(horizontal = 11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (open) "Hide the rule" else "See the rule",
                Modifier.weight(1f),
                style = MaterialTheme.typography.labelLarge,
            )
            StudioIcon(if (open) ToolIcon.Up else ToolIcon.Down)
        }
        if (open) {
            Column(Modifier.padding(start = 11.dp, end = 11.dp, bottom = 11.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                card.rule.forEach { line ->
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            line.part,
                            Modifier.width(48.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(line.text, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

/** The signed-out example from the design: a prompt and the change it would make, marked as an example. */
internal val ExampleCard =
    ChangeCard(
        title = "Coin 1 · Level 1",
        property = null,
        before = "+1 coin",
        after = "+5 coins",
        rule = listOf(RuleLine("When", "Touching Player"), RuleLine("Do", "Add 5 to Coins"), RuleLine("Then", "Remove this coin")),
    )

/** The frame around a change: a 1 dp outline with 6 dp corners on the workspace colour. */
@Composable
internal fun ChangeFrame(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val shape = MaterialTheme.shapes.small
    Box(
        modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outline, shape)
            .background(MaterialTheme.colorScheme.background, shape),
    ) { content() }
}
