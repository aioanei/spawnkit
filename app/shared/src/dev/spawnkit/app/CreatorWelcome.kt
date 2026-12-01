package dev.spawnkit.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import dev.spawnkit.app.ui.Button
import dev.spawnkit.app.ui.OutlinedButton
import dev.spawnkit.app.ui.TextButton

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
                    "Start a game",
                    Modifier.semantics { heading() }.testTag("creator-welcome"),
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "Start with an empty scene, change a ready-to-play game, or describe what you want to make.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button({ onChoose("") }, Modifier.heightIn(min = 48.dp).testTag("welcome-blank")) { Text("Blank game") }
                    OutlinedButton({ onChoose("templates") }, Modifier.heightIn(min = 48.dp).testTag("welcome-templates")) {
                        Text("Choose a template")
                    }
                    OutlinedButton({ onChoose("ai") }, Modifier.heightIn(min = 48.dp).testTag("welcome-ai")) { Text("Create with AI") }
                }
                if (openFile) {
                    TextButton({ onChoose("open") }, Modifier.heightIn(min = 48.dp)) { Text("Open a project file") }
                }
            }
        }
    }
}
