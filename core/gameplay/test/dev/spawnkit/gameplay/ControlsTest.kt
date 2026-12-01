package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.runtime.InputFrame
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ControlsTest : PlayHarness() {
    private fun controls(vararg values: Pair<String, Any>) = ComponentDoc("gameplay:controls", mapOf(*values))

    @Test
    fun sideWalksAtItsSpeed() {
        ground()
        add("Player", 0.0, 4.0, extra = listOf(controls(), body()))
        val play = play().hold(StandardActions.RIGHT).tick(60)

        assertEquals(5.0, play.x("player"), 1e-9)
        assertEquals(4.0, play.y("player"), 1e-9)
    }

    @Test
    fun sideJumpsOnlyFromTheGround() {
        ground()
        add("Player", 0.0, 4.0, extra = listOf(controls(), body()))
        val play = play().tick().hold(StandardActions.JUMP).tick()
        assertTrue(play.y("player") < 4.0)
        assertFalse(play.body("player").onGround)
        play.hold().tick(5)
        val before = play.body("player").vy
        play.hold(StandardActions.JUMP).tick()

        assertEquals(before + Body.DEFAULT_GRAVITY / TICKS, play.body("player").vy, 1e-9)
    }

    @Test
    fun fourWayIgnoresTheSecondAxis() {
        add("Player", 0.0, 0.0, extra = listOf(controls("style" to "four"), body("gravity" to 0.0)))
        val play = play().hold(StandardActions.RIGHT, StandardActions.DOWN).tick(60)

        assertEquals(5.0, play.x("player"), 1e-9)
        assertEquals(0.0, play.y("player"), 1e-9)
    }

    @Test
    fun eightWayDiagonalsAreNotFaster() {
        add("Player", 0.0, 0.0, extra = listOf(controls("style" to "eight"), body("gravity" to 0.0)))
        val play = play().hold(StandardActions.RIGHT, StandardActions.DOWN).tick(60)
        val x = play.x("player")
        val y = play.y("player")

        assertEquals(x, y, 1e-9)
        assertEquals(5.0, sqrt(x * x + y * y), 1e-9)
    }

    @Test
    fun isometricUpMovesUpTheScreen() {
        add("Player", 0.0, 0.0, extra = listOf(controls("style" to "isometric"), body("gravity" to 0.0)))
        val play = play().hold(StandardActions.UP).tick(60)

        assertTrue(play.x("player") < 0.0)
        assertEquals(play.x("player"), play.y("player"), 1e-9)
    }

    @Test
    fun accelerationRampsUpAndDown() {
        add("Player", 0.0, 0.0, extra = listOf(controls("acceleration" to 10.0), body("gravity" to 0.0)))
        val play = play().hold(StandardActions.RIGHT).tick(15)

        assertEquals(2.5, play.body("player").vx, 1e-9)
        play.hold().tick(15)
        assertEquals(0.0, play.body("player").vx, 1e-9)
    }

    @Test
    fun wallJumpPushesAway() {
        add("Wall", 1.0, 0.0, height = 10.0, extra = listOf(solid))
        add("Player", 0.0, 0.0, extra = listOf(controls("wallJump" to true), body()))
        val play = play().hold(StandardActions.RIGHT).tick()
        assertEquals(1L, play.body("player").wall)

        play.hold(StandardActions.RIGHT, StandardActions.JUMP).tick()
        assertEquals(-5.0, play.body("player").vx, 1e-9)
        assertEquals(-15.0 + Body.DEFAULT_GRAVITY / TICKS, play.body("player").vy, 1e-9)
        assertTrue(play.x("player") < 0.0)
    }

    @Test
    fun theWallJumpPushOutlastsHeldInput() {
        add("Wall", 1.0, 0.0, height = 10.0, extra = listOf(solid))
        add("Player", 0.0, 0.0, extra = listOf(controls("wallJump" to true), body()))
        val play = play().hold(StandardActions.RIGHT).tick()
        play.hold(StandardActions.RIGHT, StandardActions.JUMP).tick()
        play.hold(StandardActions.RIGHT).tick(9)
        val before = play.x("player")
        play.tick()

        assertTrue(play.x("player") < before, "10 ticks after the wall jump it still moves away from the wall")
        assertEquals(-5.0, play.body("player").vx, 1e-9)
        play.tick(2)
        assertEquals(-5.0, play.body("player").vx, 1e-9, "Left and Right wait for 12 ticks")
        play.tick()
        assertEquals(5.0, play.body("player").vx, 1e-9, "then Right steers again")
    }

    @Test
    fun jumpsFromTheFootOfALadder() {
        ground()
        add("Ladder", 0.0, 1.0, height = 7.0, extra = listOf(ComponentDoc("gameplay:climbable")))
        add("Player", 0.0, 4.0, extra = listOf(controls(), body()))
        val play = play().tick(5)
        assertFalse(play.body("player").climbing, "standing at the foot is not climbing")
        play.hold(StandardActions.JUMP).tick()
        play.hold().tick(10)

        assertTrue(play.y("player") < 2.5, "the jump rises up the ladder, was ${play.y("player")}")
        assertFalse(play.body("player").climbing)
        assertTrue(play.body("player").vy < 0.0, "still rising, not frozen on the ladder")
    }

    @Test
    fun fallsPastALadderWithoutFreezing() {
        ground()
        add("Ladder", 0.0, 0.0, height = 4.0, extra = listOf(ComponentDoc("gameplay:climbable")))
        add("Player", 0.0, -3.0, extra = listOf(controls(), body()))
        val play = play().tick(10)
        assertFalse(play.body("player").climbing)
        assertTrue(play.y("player") > -2.5)
        play.tick(80)

        assertEquals(4.0, play.y("player"), 1e-9, "it lands on the ground below the ladder")
    }

    @Test
    fun climbsWhileHoldingUpAndJumpsOffTheLadder() {
        ground()
        add("Ladder", 0.0, 1.0, height = 7.0, extra = listOf(ComponentDoc("gameplay:climbable")))
        add("Player", 0.0, 4.0, extra = listOf(controls(), body()))
        val play = play().tick(5).hold(StandardActions.UP).tick(30)

        assertTrue(play.body("player").climbing)
        assertEquals(1.5, play.y("player"), 1e-9, "climbs at 5 per second")
        play.hold(StandardActions.JUMP).tick()
        assertFalse(play.body("player").climbing)
        assertTrue(play.y("player") < 1.5, "Jump leaves the ladder upward")
        play.hold().tick(120)
        assertEquals(4.0, play.y("player"), 1e-9, "and lands on the ground")
        assertFalse(play.body("player").climbing)
    }

    @Test
    fun laddersLetYouClimbAndStopWithoutGravity() {
        add("Ladder", 0.0, 0.0, height = 8.0, extra = listOf(ComponentDoc("gameplay:climbable")))
        add("Player", 0.0, 0.0, extra = listOf(controls(), body()))
        val play = play().hold(StandardActions.UP).tick(30)

        assertTrue(play.body("player").climbing)
        assertEquals(-2.5, play.y("player"), 1e-9)
        play.hold().tick(15)
        assertEquals(-2.5, play.y("player"), 1e-9)
        play.hold(StandardActions.RIGHT).tick(20)
        assertFalse(play.body("player").climbing)
        assertTrue(play.y("player") > -2.5)
    }

    @Test
    fun noBodyMovesTheTransform() {
        add("Player", 0.0, 0.0, extra = listOf(controls()))
        val play = play().hold(StandardActions.LEFT).tick()

        assertEquals(-5.0 / TICKS, play.x("player"), 1e-9)
    }

    @Test
    fun controlledRunReplaysFromACheckpoint() {
        add("Player", 0.0, 0.0, extra = listOf(controls("acceleration" to 10.0)))
        val play = play().hold(StandardActions.RIGHT).tick(15)
        val replay = engine.runtime.restore(play.world.snapshot())
        val input = InputFrame(down = setOf(engine.actions.getValue(StandardActions.LEFT)))
        play.world.submitInput(input)
        replay.submitInput(input)
        play.tick(40)
        repeat(40) { replay.step() }

        assertEquals(play.world.stateHash(), replay.stateHash())
    }
}
