package dev.spawnkit.app.editor

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Pieces from the Kit shelf land in the nearest clear spot, so on a phone they stay in view. */
class KitShelfPlacementTest {
    private fun EditorState.x(name: String): Double =
        (
            scene.objects
                .single { it.name == name }
                .component("graphics:transform")!!
                .values["x"] as Number
        ).toDouble()

    @Test
    fun aPieceTakesTheNearestClearSpotOnEitherSide() {
        val state = EditorState()
        state.addKitPiece("hero-side")
        state.addKitPiece("coin")
        state.addKitPiece("gem")
        assertTrue(state.x("Coin") > 0.0, "the first step goes right: ${state.x("Coin")}")
        assertTrue(state.x("Gem") < 0.0, "with the right taken, the next nearest spot is on the left: ${state.x("Gem")}")
        assertEquals(state.x("Coin"), -state.x("Gem"), 0.2, "one step on each side")
    }

    @Test
    fun severalPiecesStayWithinAPhonesView() {
        val state = EditorState()
        state.addKitPiece("hero-side")
        for (piece in listOf("coin", "gem", "star", "key")) state.addKitPiece(piece)
        for (name in listOf("Coin", "Gem", "Star", "Key")) {
            assertTrue(abs(state.x(name)) <= 3.5, "$name at ${state.x(name)} is within a phone's view of about ±3.8")
        }
    }
}
