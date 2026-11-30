package dev.spawnkit.app

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.app.editor.Viewport
import dev.spawnkit.presets.GamePresets

/** Plays a fresh copy of a built-in template without opening or changing the browser's saved draft. */
@Composable
fun BrowserExample(
    templateId: String,
    touch: Boolean,
) {
    val preset = GamePresets.all.firstOrNull { it.id == templateId }
    val state =
        remember(preset) {
            preset?.let {
                runCatching {
                    val project = it.project()
                    EditorState(project = project).apply {
                        project.scenes.getOrNull(1)?.let { scene -> selectScene(scene.id) }
                        startPlay()
                    }
                }.getOrNull()
            }
        }
    MaterialTheme(colorScheme = SpawnKitColors) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            if (preset == null || state == null) {
                Text("This example couldn't be opened. Return to Templates to choose another game.", Modifier.padding(24.dp))
            } else {
                Column(Modifier.fillMaxSize()) {
                    FlowRow(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Column(Modifier.padding(vertical = 8.dp)) {
                            Text(preset.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                            Text(preset.pitch, style = MaterialTheme.typography.bodyMedium)
                            if (!touch && templateId == "sky-hopper") {
                                Text(
                                    "Click the game, then use Left and Right to move and Space to jump.",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        TextButton(
                            {
                                val firstLevel = state.project.scenes.getOrNull(1) ?: state.project.scenes.first()
                                state.stopPlay()
                                state.selectScene(firstLevel.id)
                                state.startPlay()
                            },
                            Modifier.heightIn(min = 48.dp).testTag("example-restart"),
                        ) { Text("Restart") }
                    }
                    if (state.play != null) {
                        Viewport(state, Modifier.weight(1f), touchControls = touch)
                    } else {
                        Text(
                            state.message ?: "Play stopped. Restart to play again.",
                            Modifier.padding(16.dp),
                        )
                    }
                }
            }
        }
    }
}
