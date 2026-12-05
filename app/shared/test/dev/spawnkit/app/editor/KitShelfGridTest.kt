package dev.spawnkit.app.editor

import kotlin.test.Test
import kotlin.test.assertEquals

/** Tiles from the Kit shelf sit on the tile brush's grid, so painted rows join them (#135). */
class KitShelfGridTest {
    private fun EditorState.at(name: String): Pair<Double, Double> {
        val transform =
            scene.objects
                .single { it.name == name }
                .component("graphics:transform")!!
                .values
        return (transform["x"] as Number).toDouble() to (transform["y"] as Number).toDouble()
    }

    @Test
    fun groundFromTheShelfLinesUpWithPaintedTiles() {
        val state = EditorState()
        state.addKitPiece("grass-ground")
        val (x, y) = state.at("Grass ground")
        // Grass ground is 6 × 1: its left and top edges fall on whole units, where the brush's cells start.
        assertEquals(x - 3.0, kotlin.math.floor(x - 3.0), "left edge at $x")
        assertEquals(y - 0.5, kotlin.math.floor(y - 0.5), "top edge at $y")
    }

    @Test
    fun aHeroDroppedOnShelfGroundRestsOnItsTop() {
        val state = EditorState()
        state.addKitPiece("grass-ground")
        state.addKitPiece("hero-side")
        val groundTop = state.at("Grass ground").second - 0.5
        val heroBottom = state.at("Side-view hero").second + 0.5
        assertEquals(groundTop, heroBottom)
    }
}
