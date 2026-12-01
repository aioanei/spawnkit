package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhysicsUpgradesTest : PlayHarness() {
    private val platform = ComponentDoc("gameplay:solid", mapOf("oneWay" to true))
    private val crate = ComponentDoc("gameplay:solid", mapOf("pushable" to true))

    @Test
    fun oldBodiesAndSolidsCaptureAsBefore() {
        val world = engine.runtime.createWorld()
        val objectWithPhysics = world.spawn()
        world.set(objectWithPhysics, engine.gameplay.body, Body())
        world.set(objectWithPhysics, engine.gameplay.solid, Solid())

        // Recorded on pre-C21 code: default bodies and solids must keep this hash. Never re-record it.
        assertEquals(-8259274085217746461L, world.stateHash())
    }

    @Test
    fun frictionStopsASlidingBody() {
        add("Player", 0.0, 0.0, extra = listOf(body("gravity" to 0.0, "vx" to 5.0, "vy" to -5.0, "friction" to 10.0)))
        val play = play().tick(30)

        assertEquals(1.25, play.x("player"), 0.05)
        assertEquals(-1.25, play.y("player"), 0.05)
        assertEquals(0.0, play.body("player").vx, 1e-9)
        assertEquals(0.0, play.body("player").vy, 1e-9)
    }

    @Test
    fun aBodyJumpsUpThroughAOneWayPlatformAndLandsOnIt() {
        add("Platform", 0.0, 0.0, width = 8.0, extra = listOf(platform))
        add("Player", 0.0, 1.5, extra = listOf(body("vy" to -20.0)))
        val play = play().tick(16)
        assertTrue(play.y("player") < -1.0)

        play.tick(60)
        assertEquals(-1.0, play.y("player"), 1e-9)
        assertTrue(play.body("player").onGround)
    }

    @Test
    fun aBodyStandingOnAOneWayPlatformStaysOnIt() {
        add("Platform", 0.0, 0.0, width = 8.0, extra = listOf(platform))
        add("Player", 0.0, -1.0, extra = listOf(body()))
        val play = play().tick(60)

        assertEquals(-1.0, play.y("player"), 1e-9)
        assertTrue(play.body("player").onGround)
    }

    @Test
    fun walkingIntoACratePushesIt() {
        add("Crate", 1.0, 0.0, extra = listOf(crate))
        add("Player", 0.0, 0.0, extra = listOf(body("gravity" to 0.0, "vx" to 3.0)))
        val play = play().tick(60)

        assertEquals(3.0, play.x("player"), 1e-9)
        assertEquals(4.0, play.x("crate"), 1e-9)
    }

    @Test
    fun aCrateAgainstAWallStopsThePusher() {
        add("Wall", 3.0, 0.0, extra = listOf(solid))
        add("Crate", 1.0, 0.0, extra = listOf(crate))
        add("Player", 0.0, 0.0, extra = listOf(body("gravity" to 0.0, "vx" to 3.0)))
        val play = play().tick(60)

        assertEquals(1.0, play.x("player"), 1e-9)
        assertEquals(2.0, play.x("crate"), 1e-9)
        assertEquals(0.0, play.body("player").vx)
    }

    @Test
    fun aPushedCrateFallsOffALedge() {
        add("Ledge", 0.0, 1.0, width = 4.0, extra = listOf(solid))
        add("Crate", 1.0, 0.0, extra = listOf(crate, body()))
        add("Player", 0.0, 0.0, extra = listOf(body("gravity" to 0.0, "vx" to 3.0)))
        val play = play().tick(80)

        assertTrue(play.x("crate") > 2.5)
        assertTrue(play.y("crate") > 0.0)
    }

    @Test
    fun twoSolidBodiesWalkingTogetherNeverOverlap() {
        add("First", -2.0, 0.0, extra = listOf(solid, body("gravity" to 0.0, "vx" to 4.0)))
        add("Second", 2.0, 0.0, extra = listOf(solid, body("gravity" to 0.0, "vx" to -4.0)))
        val play = play()

        repeat(120) {
            play.tick()
            assertTrue(play.x("second") - play.x("first") >= 1.0 - 1e-9)
        }
    }

    @Test
    fun aTopDownBodyPushedOutOfAWallIsNotOnTheGround() {
        add("Wall", 0.0, 0.0, width = 4.0, extra = listOf(solid))
        add("Player", 0.0, -0.75, extra = listOf(body("gravity" to 0.0)))
        val play = play().tick()

        assertEquals(-1.0, play.y("player"), 1e-9)
        assertFalse(play.body("player").onGround)
    }
}
