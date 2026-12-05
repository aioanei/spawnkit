package dev.spawnkit.app.editor

import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.Project
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class FirstLevelGuideTest {
    @Test
    fun thePlayStepCountsOnlyForTheScenePlayedWithTheGuidePieces() {
        val state = EditorState()
        val level = state.sceneId
        state.startPlay()
        state.stopPlay()
        for (piece in listOf("grass-ground", "hero-side", "coin")) {
            assertIs<OperationResult.Applied>(
                state.applyCatalog("add_kit_piece", mapOf("scene" to level, "piece" to piece, "x" to 0.0, "y" to 0.0)),
            )
        }
        assertTrue(state.hasFirstLevelPieces())
        assertFalse(state.played, "an earlier play of the empty level does not count")

        state.startPlay()
        state.stopPlay()
        assertTrue(state.played)

        val otherScene = assertIs<OperationResult.Applied>(state.apply(EditOperation.AddScene("Bonus"))).createdIds.single()
        state.selectScene(otherScene)
        assertFalse(state.played, "the guide check belongs to the scene that was played")
        state.selectScene(level)
        assertTrue(state.played)

        state.loadProject(Project.blank())
        assertFalse(state.played, "a new game starts with an empty guide")
    }
}
