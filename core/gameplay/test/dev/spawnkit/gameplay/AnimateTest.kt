package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.SceneWorld
import dev.spawnkit.gameplay.kit.SheetRows
import dev.spawnkit.graphics.Sprite2D
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AnimateTest : PlayHarness() {
    private fun character(
        style: String = "side",
        physics: Boolean = false,
    ) = add(
        "Hero",
        0.0,
        if (physics) 4.0 else 0.0,
        extra =
            listOf(
                ComponentDoc("graphics:sprite", mapOf("columns" to 4L, "rows" to 4L)),
                ComponentDoc("gameplay:animate", mapOf("style" to style)),
                ComponentDoc("gameplay:controls", mapOf("style" to if (style == "topdown") "eight" else "side")),
            ) + listOfNotNull(if (physics) body() else null),
    )

    private fun SceneWorld.sprite(): Sprite2D = world.get(the("hero"), engine.graphics.sprite)!!

    @Test
    fun walkingRightUsesTheWalkRowAtItsFps() {
        character()
        val play = play().hold(StandardActions.RIGHT).tick(7)
        assertEquals(SheetRows.SIDE_WALK.toLong(), play.sprite().row)
        assertEquals(0L, play.sprite().frame)

        assertEquals(1L, play.tick().sprite().frame)
    }

    @Test
    fun standingStillInSideViewPlaysTheIdleRow() {
        character()
        val play = play().tick(7)
        assertEquals(SheetRows.SIDE_IDLE.toLong(), play.sprite().row)
        assertEquals(0L, play.sprite().frame)

        assertEquals(1L, play.tick().sprite().frame, "the idle row's frame advances at its fps")
        assertEquals(SheetRows.SIDE_IDLE.toLong(), play.sprite().row)
    }

    @Test
    fun walkingLeftMirrors() {
        character()
        val play = play().hold(StandardActions.LEFT).tick()

        assertTrue(play.sprite().flipX)
        assertTrue(
            play
                .hold()
                .tick()
                .sprite()
                .flipX,
        )
    }

    @Test
    fun risingThenFallingUsesJumpThenFallRows() {
        ground()
        character(physics = true)
        val play = play().tick().hold(StandardActions.JUMP).tick()

        assertEquals(SheetRows.SIDE_JUMP.toLong(), play.sprite().row)
        assertEquals(
            SheetRows.SIDE_FALL.toLong(),
            play
                .hold()
                .tick(20)
                .sprite()
                .row,
        )
        assertEquals(SheetRows.SIDE_IDLE.toLong(), play.tick(40).sprite().row)
    }

    @Test
    fun standingStillInTopDownShowsFrameZero() {
        character("topdown")
        val play = play().hold(StandardActions.LEFT).tick(10)
        assertEquals(1L, play.sprite().frame)
        play.hold().tick()

        assertEquals(0L, play.sprite().frame)
        assertEquals(SheetRows.TOP_LEFT.toLong(), play.sprite().row)
    }

    @Test
    fun walkingUpInTopDownUsesTheUpRow() {
        character("topdown")

        assertEquals(
            SheetRows.TOP_UP.toLong(),
            play()
                .hold(StandardActions.UP)
                .tick()
                .sprite()
                .row,
        )
    }

    @Test
    fun animationReplaysFromACheckpoint() {
        character()
        val live = play().hold(StandardActions.RIGHT).tick(15)
        val replay = engine.runtime.restore(live.world.snapshot())
        live.tick(43)
        repeat(43) { replay.step() }

        assertEquals(live.world.stateHash(), replay.stateHash())
    }
}
