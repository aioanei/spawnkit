package dev.spawnkit.app.editor

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The Kit shelf tries positions close to the view centre, checking each at its resting height. */
class KitShelfPlacementTest {
    private fun EditorState.coordinate(
        name: String,
        axis: String = "x",
    ): Double {
        val transform = scene.objects.single { it.name == name }.component("graphics:transform")!!
        return (transform.values[axis] as Number).toDouble()
    }

    @Test
    fun aPieceTakesTheNearestClearSpotOnEitherSide() {
        val state = EditorState()
        state.addKitPiece("hero-side")
        state.addKitPiece("coin")
        state.addKitPiece("gem")
        assertTrue(state.coordinate("Coin") > 0.0, "the first step goes right")
        assertTrue(state.coordinate("Gem") < 0.0, "the next nearest spot is on the left")
        assertEquals(state.coordinate("Coin"), -state.coordinate("Gem"), 0.2, "one step on each side")
    }

    @Test
    fun severalPiecesStayWithinAPhonesView() {
        val state = EditorState()
        state.addKitPiece("hero-side")
        for (piece in listOf("coin", "gem", "star", "key")) state.addKitPiece(piece)
        for (name in listOf("Coin", "Gem", "Star", "Key")) {
            assertTrue(abs(state.coordinate(name)) <= 3.5, "$name is within a phone's view of about ±3.8")
        }
    }

    @Test
    fun aPieceRestsOnTheLedgeAtItsChosenPosition() {
        val state = EditorState()

        fun ledge(
            name: String,
            x: Double,
            y: Double,
        ) {
            state.apply(
                EditOperation.AddObject(
                    state.scene.id,
                    name,
                    components =
                        listOf(
                            ComponentDoc("graphics:transform", mapOf("x" to x, "y" to y)),
                            ComponentDoc("graphics:shape", mapOf("width" to 0.6, "height" to 1.0)),
                            ComponentDoc("gameplay:solid"),
                        ),
                ),
            )
        }

        ledge("High ledge", 0.0, 0.0)
        ledge("Low ledge", 1.1, 0.25)
        state.addKitPiece("hero-side")
        state.addKitPiece("coin")

        assertEquals(1.1, state.coordinate("Coin"), 0.01)
        assertEquals(-0.25, state.coordinate("Coin", "y") + 0.3, 0.01, "the coin rests on the lower ledge")
    }
}
