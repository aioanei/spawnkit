package dev.spawnkit.gameplay

import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The reachability check (#9) finds a way to the goal when there is one, and says where the player gets stuck. */
class ReachabilityTest {
    private val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val level =
        editor.project.scenes
            .first()
            .id

    init {
        // The flag needs a scene to go to.
        assertIs<OperationResult.Applied>(editor.apply(EditOperation.AddScene("Win")))
    }

    private fun put(
        piece: String,
        x: Double,
        y: Double,
    ): String {
        val applied =
            assertIs<OperationResult.Applied>(
                editor.apply(
                    engine.operations.build(
                        "add_kit_piece",
                        mapOf("scene" to level, "piece" to piece, "x" to x, "y" to y),
                        editor.catalogContext(),
                    ),
                ),
            )
        return applied.createdIds.first { editor.project.scene(level)!!.find(it) != null }
    }

    private fun ground(
        left: Double,
        right: Double,
    ) {
        val id = put("grass-ground", (left + right) / 2, 1.5)
        editor.apply(EditOperation.SetProperty(level, id, "graphics:sprite", "width", right - left))
    }

    private fun check() = Reachability.check(engine, editor.project, level, maxPlaces = 600)

    @Test
    fun aFlagAcrossAJumpableGapCanBeReached() {
        put("hero-side", -2.0, 0.5)
        ground(-4.0, 2.0)
        ground(4.0, 9.0)
        put("flag", 7.0, 0.5)

        val report = assertIs<Reachability.Report.Finishable>(check())
        assertTrue("Jump right" in report.moves, "the way crosses the gap with a jump: ${report.moves}")
    }

    @Test
    fun aGapTooWideToJumpLeavesThePlayerStuckAtItsEdge() {
        put("hero-side", -2.0, 0.5)
        ground(-4.0, 2.0)
        ground(8.0, 13.0)
        put("flag", 11.0, 0.5)

        val report = assertIs<Reachability.Report.Stuck>(check())
        assertTrue(report.farthest.first in 1.0..5.0, "the player got no further than the gap: ${report.farthest}")
    }

    @Test
    fun aLedgeTooHighToJumpNeedsALadder() {
        put("hero-side", -2.0, 0.5)
        ground(-4.0, 9.0)
        // A brick ledge whose top is 2.5 units above the ground: higher than a jump.
        val ledge = put("brick", 7.0, -1.0)
        editor.apply(EditOperation.SetProperty(level, ledge, "graphics:sprite", "width", 4.0))
        put("flag", 7.0, -2.0)
        assertIs<Reachability.Report.Stuck>(check())

        put("ladder", 4.5, -0.5)
        val report = assertIs<Reachability.Report.Finishable>(check(), "the ladder reaches the ledge")
        assertTrue("Up" in report.moves, "the way climbs: ${report.moves}")
    }

    @Test
    fun aSceneWithoutAWayToAnotherSceneHasNothingToFinish() {
        put("hero-side", -2.0, 0.5)
        ground(-4.0, 9.0)
        put("coin", 2.0, 0.4)
        assertEquals(Reachability.Report.NoExit, check())
    }

    @Test
    fun aSceneWithoutAPlayerHasNothingToCheck() {
        put("coin", 0.0, 0.0)
        assertEquals(Reachability.Report.NoPlayer, check())
    }
}
