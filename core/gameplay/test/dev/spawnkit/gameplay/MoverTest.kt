package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MoverTest : PlayHarness() {
    private fun mover(vararg values: Pair<String, Any>) = ComponentDoc("gameplay:mover", mapOf(*values))

    @Test
    fun patrolTurnsAtItsDistance() {
        add("Guard", 0.0, 0.0, extra = listOf(mover()))
        val play = play()
        val positions = List(600) { play.tick().x("guard") }

        assertTrue(positions.all { it in -1e-9..3.000000001 })
        assertEquals(0.0, positions.min(), 1e-9)
        assertEquals(3.0, positions.max(), 1e-9)
    }

    @Test
    fun patrolTurnsAtAWall() {
        add("Wall", 2.0, 0.0, extra = listOf(solid))
        add("Guard", 0.0, 0.0, extra = listOf(mover(), body("gravity" to 0.0)))
        val play = play().tick(35)

        assertTrue(play.body("guard").vx < 0.0)
        assertTrue(play.x("guard") < 1.0)
    }

    @Test
    fun verticalPatrolTurnsAtAWall() {
        add("Wall", 0.0, 2.0, extra = listOf(solid))
        add("Guard", 0.0, 0.0, extra = listOf(mover("axis" to "updown"), body("gravity" to 0.0)))
        val play = play().tick(35)

        assertTrue(play.body("guard").vy < 0.0)
        assertTrue(play.y("guard") < 1.0)
    }

    @Test
    fun patrolTurnsAtALedgeInsteadOfFalling() {
        add("Platform", 0.0, 1.0, width = 4.0, extra = listOf(solid))
        add("Guard", 0.0, 0.0, extra = listOf(mover(), body()))
        val play = play()
        val positions =
            List(600) {
                play.tick()
                assertEquals(0.0, play.y("guard"), 1e-9)
                play.x("guard")
            }

        assertTrue(positions.max() in 1.3..1.55)
        assertTrue(positions.min() < 0.01)
    }

    @Test
    fun chaseClosesInWithinRange() {
        add("Player", 4.0, 0.0)
        add("Bat", 0.0, 0.0, extra = listOf(mover("pattern" to "chase")))

        assertEquals(2.0, play().tick(60).x("bat"), 1e-9)
    }

    @Test
    fun chaseIgnoresATargetOutOfRange() {
        add("Player", 10.0, 0.0)
        add("Bat", 0.0, 0.0, extra = listOf(mover("pattern" to "chase")))

        assertEquals(0.0, play().tick(60).x("bat"))
    }

    @Test
    fun fleeMovesAway() {
        add("Player", 4.0, 0.0)
        add("Bat", 0.0, 0.0, extra = listOf(mover("pattern" to "flee")))

        assertEquals(-2.0, play().tick(60).x("bat"), 1e-9)
    }

    @Test
    fun wanderIsTheSameForTheSameSeed() {
        add("Villager", 0.0, 0.0, extra = listOf(mover("pattern" to "wander")))
        val first = play()
        val second = play()

        repeat(600) {
            first.tick()
            second.tick()
            assertEquals(first.x("villager"), second.x("villager"))
            assertEquals(first.y("villager"), second.y("villager"))
        }
        assertEquals(first.world.stateHash(), second.world.stateHash())
    }

    @Test
    fun moverRunReplaysFromACheckpoint() {
        add("Villager", 0.0, 0.0, extra = listOf(mover("pattern" to "wander")))
        val live = play().tick(135)
        val replay = engine.runtime.restore(live.world.snapshot())
        live.tick(600)
        repeat(600) { replay.step() }

        assertEquals(live.world.stateHash(), replay.stateHash())
    }
}
