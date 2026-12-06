package dev.spawnkit.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.ui.AiText
import dev.spawnkit.app.ui.OutlinedButton
import dev.spawnkit.app.ui.TextButton

/**
 * The first-run choice (#139): "Make a game with AI" or "Build it myself", with neither preselected. The choice is
 * remembered and can be changed in the Project menu. A blank game, a template or a file can still be opened directly;
 * those leave the choice for next time. [onChoose] receives `mode:ai`, `mode:plain`, `""` (blank), `templates` or
 * `open`.
 */
@Composable
internal fun CreatorWelcome(
    onChoose: (String) -> Unit,
    openFile: Boolean,
    showBrand: Boolean,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(Modifier.safeDrawingPadding(), contentAlignment = Alignment.Center) {
            Column(
                Modifier
                    .widthIn(max = 580.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(24.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (showBrand) {
                    Text(
                        "noslopify Studio",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
                Text(
                    "How do you want to make games?",
                    Modifier.semantics { heading() }.testTag("creator-welcome"),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "You can change this later in the Project menu.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Choice(
                    "Make a game with AI",
                    "Pick a kind of game, a look and a few options; the AI builds it and you keep changing it with it.",
                    "welcome-mode:ai",
                    ai = true,
                ) { onChoose("mode:ai") }
                Choice(
                    "Build it myself",
                    "Place pieces, paint levels and make rules by hand, with a short guide for the first level. AI stays " +
                        "out of the way behind a small Ask AI button.",
                    "welcome-mode:plain",
                ) { onChoose("mode:plain") }
                Text("Or open", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton({ onChoose("") }, Modifier.heightIn(min = 48.dp).testTag("welcome-blank")) { Text("A blank game") }
                    TextButton({ onChoose("templates") }, Modifier.heightIn(min = 48.dp).testTag("welcome-templates")) {
                        Text("A template")
                    }
                    if (openFile) {
                        TextButton({ onChoose("open") }, Modifier.heightIn(min = 48.dp).testTag("welcome-open")) { Text("A project file") }
                    }
                }
            }
        }
    }
}

/** One of the two ways to create: a large outlined card with a title and what it means. */
@Composable
private fun Choice(
    title: String,
    description: String,
    tag: String,
    ai: Boolean = false,
    onClick: () -> Unit,
) {
    OutlinedButton(onClick, Modifier.fillMaxWidth().testTag(tag), contentPadding = PaddingValues(20.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (ai) {
                AiText(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            } else {
                Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
            }
            Text(description, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
