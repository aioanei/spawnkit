package dev.spawnkit.gameplay

import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.runtime.EntityHandle
import dev.spawnkit.runtime.StateCaptureContext
import dev.spawnkit.runtime.StateCodec
import dev.spawnkit.runtime.StateRestoreContext
import dev.spawnkit.runtime.StateValue
import dev.spawnkit.runtime.World
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Autonomous movement. A [Body], when present, handles collisions and gravity. */
public data class Mover(
    /** One of `patrol`, `chase`, `flee` or `wander`. */
    public val pattern: String = "patrol",
    /** Travel speed in world units per second. */
    public val speed: Double = 2.0,
    /** Patrol distance from the starting point. */
    public val distance: Double = 3.0,
    /** Patrol axis, `across` or `updown`. Bodies with gravity patrol across. */
    public val axis: String = "across",
    /** Tag sought by Chase and Flee. */
    public val target: String = "player",
    /** Chase and Flee activate within this many world units of the target. */
    public val range: Double = 6.0,
    /** Seconds between choices of direction while wandering. */
    public val every: Double = 2.0,
    /** Whether a grounded patrol turns at an unsupported edge. */
    public val turnAtEdges: Boolean = true,
    /** Whether the patrol origin has been recorded. */
    public val tracked: Boolean = false,
    /** World x coordinate of the patrol origin. */
    public val originX: Double = 0.0,
    /** World y coordinate of the patrol origin. */
    public val originY: Double = 0.0,
    /** Patrol sign or selected wander direction. */
    public val heading: Long = 1,
    /** Remaining ticks in the current wander direction. */
    public val timer: Long = 0,
)

internal class MoverSystem(
    private val gameplay: Gameplay,
    private val graphics: Graphics2D,
) {
    fun update(world: World) {
        for (entity in world.entities(gameplay.mover, graphics.transform)) {
            if (world.get(entity, gameplay.controls) != null) continue
            val mover = world.get(entity, gameplay.mover) ?: continue
            val body = world.get(entity, gameplay.body)
            val (x, y) = graphics.worldPose(world, entity)
            val groundedStyle = body != null && body.gravity > 0.0
            var next = mover
            val (vx, vy) =
                when (mover.pattern) {
                    "chase", "flee" -> {
                        val target = gameplay.tagged(world, mover.target).firstOrNull { it != entity }
                        if (target == null) {
                            0.0 to 0.0
                        } else {
                            val (targetX, targetY) = graphics.worldPose(world, target)
                            seek(mover, targetX - x, targetY - y)
                        }
                    }

                    "wander" -> {
                        if (mover.timer <= 0L) {
                            val directions = if (groundedStyle) 3 else 5
                            next =
                                mover.copy(
                                    heading = world.resource(gameplay.random).nextInt(directions).toLong(),
                                    timer = (mover.every * TICKS).toLong().coerceAtLeast(1),
                                )
                        }
                        val direction =
                            when (next.heading) {
                                1L -> -mover.speed to 0.0
                                2L -> mover.speed to 0.0
                                3L -> 0.0 to -mover.speed
                                4L -> 0.0 to mover.speed
                                else -> 0.0 to 0.0
                            }
                        next = next.copy(timer = next.timer - 1)
                        direction
                    }

                    else -> {
                        if (!mover.tracked) next = mover.copy(tracked = true, originX = x, originY = y)
                        val horizontal = groundedStyle || mover.axis != "updown"
                        val offset = if (horizontal) x - next.originX else y - next.originY
                        val blocked = if (horizontal) body?.wall else body?.verticalWall
                        var heading = if (next.heading < 0L) -1L else 1L
                        if (blocked == heading || (heading > 0 && offset >= mover.distance - EPSILON) ||
                            (heading < 0 && offset <= EPSILON) ||
                            (groundedStyle && body.onGround && mover.turnAtEdges && atLedge(world, entity, heading))
                        ) {
                            heading = -heading
                        }
                        next = next.copy(heading = heading)
                        val left = if (heading > 0) mover.distance - offset else offset
                        val speed = heading * min(mover.speed, max(0.0, left) * TICKS)
                        if (horizontal) speed to 0.0 else 0.0 to speed
                    }
                }
            if (body == null) {
                graphics.translate(world, entity, vx / TICKS, vy / TICKS)
            } else {
                world.set(entity, gameplay.body, body.copy(vx = vx, vy = if (groundedStyle) body.vy else vy))
            }
            if (next != mover) world.set(entity, gameplay.mover, next)
        }
    }

    private fun seek(
        mover: Mover,
        dx: Double,
        dy: Double,
    ): Pair<Double, Double> {
        val distance = sqrt(dx * dx + dy * dy)
        if (distance < PROBE || distance > mover.range) return 0.0 to 0.0
        val speed = if (mover.pattern == "flee") -mover.speed else mover.speed
        return (dx / distance * speed) to (dy / distance * speed)
    }

    private fun atLedge(
        world: World,
        entity: EntityHandle,
        heading: Long,
    ): Boolean {
        val own = gameplay.bounds(world, entity) ?: return false
        val x = if (heading > 0L) own.right + PROBE else own.left - PROBE
        val y = own.bottom + PROBE
        return world.entities(gameplay.solid).none { other ->
            other != entity && world.get(other, gameplay.solid)?.enabled == true &&
                gameplay.bounds(world, other)?.let { x >= it.left && x <= it.right && y >= it.top && y <= it.bottom } == true
        }
    }

    private companion object {
        const val EPSILON = 1e-9
        const val PROBE = 0.05
    }
}

internal object MoverCodec : StateCodec<Mover> {
    override fun capture(
        value: Mover,
        context: StateCaptureContext,
    ): StateValue =
        StateValue.Record(
            buildMap {
                put("pattern", StateValue.Text(value.pattern))
                put("speed", StateValue.Decimal(value.speed))
                put("distance", StateValue.Decimal(value.distance))
                put("axis", StateValue.Text(value.axis))
                put("target", StateValue.Text(value.target))
                put("range", StateValue.Decimal(value.range))
                put("every", StateValue.Decimal(value.every))
                put("turnAtEdges", StateValue.Flag(value.turnAtEdges))
                if (value.tracked) put("tracked", StateValue.Flag(true))
                if (value.originX != 0.0) put("originX", StateValue.Decimal(value.originX))
                if (value.originY != 0.0) put("originY", StateValue.Decimal(value.originY))
                if (value.heading != 1L) put("heading", StateValue.Integer(value.heading))
                if (value.timer != 0L) put("timer", StateValue.Integer(value.timer))
            },
        )

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Mover {
        val fields = (state as StateValue.Record).fields
        return Mover(
            pattern = (fields.getValue("pattern") as StateValue.Text).value,
            speed = (fields.getValue("speed") as StateValue.Decimal).value,
            distance = (fields.getValue("distance") as StateValue.Decimal).value,
            axis = (fields.getValue("axis") as StateValue.Text).value,
            target = (fields.getValue("target") as StateValue.Text).value,
            range = (fields.getValue("range") as StateValue.Decimal).value,
            every = (fields.getValue("every") as StateValue.Decimal).value,
            turnAtEdges = (fields.getValue("turnAtEdges") as StateValue.Flag).value,
            tracked = (fields["tracked"] as? StateValue.Flag)?.value ?: false,
            originX = (fields["originX"] as? StateValue.Decimal)?.value ?: 0.0,
            originY = (fields["originY"] as? StateValue.Decimal)?.value ?: 0.0,
            heading = (fields["heading"] as? StateValue.Integer)?.value ?: 1L,
            timer = (fields["timer"] as? StateValue.Integer)?.value ?: 0L,
        )
    }
}
