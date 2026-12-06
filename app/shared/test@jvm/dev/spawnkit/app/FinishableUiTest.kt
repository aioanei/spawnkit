package dev.spawnkit.app

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.runDesktopComposeUiTest
import dev.spawnkit.ai.AgentToolbox
import dev.spawnkit.app.editor.EditorScreen
import dev.spawnkit.app.editor.EditorState
import dev.spawnkit.editing.StagedChanges
import dev.spawnkit.presets.GamePresets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** "Can it be finished?" in the Scene tools and the AI's check_game give the same answer (#9, ADR-0009). */
@OptIn(ExperimentalTestApi::class)
class FinishableUiTest {
    @Test
    fun aCreatorAsksWhetherTheMeadowCanBeFinished() =
        runDesktopComposeUiTest(width = 412, height = 915) {
            val state = EditorState()
            val project = GamePresets.all.single { it.id == "pixel-peaks" }.project()
            state.loadProject(project)
            state.selectScene(project.scenes.single { it.name == "Meadow" }.id)
            setContent { MaterialTheme(colorScheme = darkColorScheme()) { EditorScreen(state) } }
            onNodeWithTag("tab:Scene").performClick()
            waitForIdle()
            onNodeWithTag("scene-finishable").performScrollTo().performClick()
            waitUntil(timeoutMillis = 60_000) { state.message?.startsWith("Meadow:") == true }

            val answer = state.message.orEmpty()
            assertTrue(answer.startsWith("Meadow: Can be finished: the player reaches Night"), answer)

            // The AI's check_game reports the same words for the same scene.
            val toolbox = AgentToolbox(state.engine, StagedChanges(state.editor), state.sceneId)
            val check = toolbox.call(AgentToolbox.CHECK, Json.parseToJsonElement("""{"scene":"${state.sceneId}"}""").jsonObject).text
            assertTrue(answer.removePrefix("Meadow: ") in check, "check_game says: $check")
            assertEquals(project, state.project, "checking changes nothing")
        }
}
