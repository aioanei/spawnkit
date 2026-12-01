package dev.spawnkit.gameplay

import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.runtime.InputAction
import dev.spawnkit.runtime.StateCaptureContext
import dev.spawnkit.runtime.StateCodec
import dev.spawnkit.runtime.StateRestoreContext
import dev.spawnkit.runtime.StateValue
import dev.spawnkit.runtime.World
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** Drive an object with the standard movement actions. A [Body], when present, handles collisions and gravity. */
public data class Controls(
    /** One of `side`, `four`, `eight` or `isometric`. */
    public val style: String = "side",
    /** Target walk or climb speed in units per second. */
    public val speed: Double = 5.0,
    /** Change in speed per second. Zero responds immediately. */
    public val acceleration: Double = 0.0,
    /** Upward speed at the start of a side-view jump. */
    public val jump: Double = 15.0,
    /** Whether pressing Jump against a wall sends the body away from it. */
    public val wallJump: Boolean = false,
    /** Current horizontal velocity for an object without a body. */
    public val vx: Double = 0.0,
    /** Current vertical velocity for an object without a body. */
    public val vy: Double = 0.0,
    /** Ticks left during which a wall jump's push away from the wall ignores Left and Right. Play state. */
    public val wallJumpTicks: Long = 0,
)

/** Marks an object's bounds as a ladder for side-view [Controls]. */
public data class Climbable(
    /** Whether the ladder currently supports climbing. */
    public val enabled: Boolean = true,
)

internal class ControlsSystem(
    private val gameplay: Gameplay,
    private val graphics: Graphics2D,
    private val actions: Map<String, InputAction>,
) {
    fun update(world: World) {
        val controlled = world.entities(gameplay.controls, graphics.transform)
        if (controlled.isEmpty()) return
        val input = world.input

        fun held(id: String): Double = if (actions[id]?.let(input::isDown) == true) 1.0 else 0.0

        fun pressed(id: String): Boolean = actions[id]?.let(input::wasPressed) == true
        val horizontal = held(StandardActions.RIGHT) - held(StandardActions.LEFT)
        val vertical = held(StandardActions.DOWN) - held(StandardActions.UP)
        val jump = pressed(StandardActions.JUMP)
        val up = pressed(StandardActions.UP)
        val climbHeld = vertical != 0.0
        val ladders =
            world.entities(gameplay.climbable).mapNotNull { entity ->
                if (world.get(entity, gameplay.climbable)?.enabled == true) {
                    gameplay.bounds(world, entity)?.let { entity to it }
                } else {
                    null
                }
            }
        for (entity in controlled) {
            val controls = world.get(entity, gameplay.controls) ?: continue
            val body = world.get(entity, gameplay.body)
            val (dx, dy) = direction(controls.style, horizontal, vertical)
            val step = controls.acceleration / TICKS
            var vx = approach(body?.vx ?: controls.vx, dx * controls.speed, step)
            var vy = approach(body?.vy ?: controls.vy, dy * controls.speed, step)
            if (body == null) {
                graphics.translate(world, entity, vx / TICKS, vy / TICKS)
                world.set(entity, gameplay.controls, controls.copy(vx = vx, vy = vy))
                continue
            }
            var climbing = false
            var wallJumpTicks = max(0L, controls.wallJumpTicks - 1L)
            if (controls.style == "side") {
                // Just after a wall jump, the push away from the wall wins over Left and Right.
                if (controls.wallJumpTicks > 0L) vx = body.vx
                val bounds = if (ladders.isEmpty()) null else gameplay.bounds(world, entity)
                val onLadder = bounds != null && ladders.any { (ladder, box) -> ladder != entity && bounds.overlaps(box) }
                // Up grabs a ladder; Down grabs it only in the air, so standing at its foot and holding Down stays put.
                val grabs = held(StandardActions.UP) > 0.0 || (held(StandardActions.DOWN) > 0.0 && !body.onGround)
                // A climber stays on while it overlaps the ladder, and steps off at the bottom unless it climbs up.
                val landed = body.climbing && body.onGround && held(StandardActions.UP) == 0.0
                climbing = onLadder && !landed && (body.climbing || grabs)
                vy = if (climbing) (if (climbHeld) vertical * controls.speed else 0.0) else body.vy
                if (jump || (up && !onLadder)) {
                    if (body.onGround || climbing) {
                        vy = -controls.jump
                        climbing = false
                    } else if (controls.wallJump && body.wall != 0L) {
                        vy = -controls.jump
                        vx = -body.wall * controls.speed
                        climbing = false
                        wallJumpTicks = WALL_JUMP_TICKS
                    }
                }
            }
            if (wallJumpTicks != controls.wallJumpTicks) world.set(entity, gameplay.controls, controls.copy(wallJumpTicks = wallJumpTicks))
            world.set(entity, gameplay.body, body.copy(vx = vx, vy = vy, climbing = climbing))
        }
    }

    private fun direction(
        style: String,
        horizontal: Double,
        vertical: Double,
    ): Pair<Double, Double> =
        when (style) {
            "four" -> horizontal to if (horizontal == 0.0) vertical else 0.0
            "eight" -> unitDirection(horizontal, vertical)
            "isometric" -> unitDirection((horizontal + vertical) * DIAGONAL, (vertical - horizontal) * DIAGONAL)
            else -> horizontal to 0.0
        }

    private companion object {
        const val DIAGONAL = 0.7071067811865476

        /** Ticks after a wall jump during which Left and Right do not steer: 0.2 seconds. */
        const val WALL_JUMP_TICKS = 12L
    }
}

internal const val TICKS = 60.0

internal fun approach(
    current: Double,
    target: Double,
    step: Double,
): Double =
    when {
        step == 0.0 -> target
        current < target -> min(current + step, target)
        else -> max(current - step, target)
    }

internal fun unitDirection(
    x: Double,
    y: Double,
): Pair<Double, Double> {
    val length = sqrt(x * x + y * y)
    return if (length > 1.0) x / length to y / length else x to y
}

internal object ControlsCodec : StateCodec<Controls> {
    override fun capture(
        value: Controls,
        context: StateCaptureContext,
    ): StateValue =
        StateValue.Record(
            buildMap {
                put("style", StateValue.Text(value.style))
                put("speed", StateValue.Decimal(value.speed))
                put("acceleration", StateValue.Decimal(value.acceleration))
                put("jump", StateValue.Decimal(value.jump))
                put("wallJump", StateValue.Flag(value.wallJump))
                if (value.vx != 0.0) put("vx", StateValue.Decimal(value.vx))
                if (value.vy != 0.0) put("vy", StateValue.Decimal(value.vy))
                if (value.wallJumpTicks != 0L) put("wallJumpTicks", StateValue.Integer(value.wallJumpTicks))
            },
        )

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Controls {
        val fields = (state as StateValue.Record).fields
        return Controls(
            style = (fields.getValue("style") as StateValue.Text).value,
            speed = (fields.getValue("speed") as StateValue.Decimal).value,
            acceleration = (fields.getValue("acceleration") as StateValue.Decimal).value,
            jump = (fields.getValue("jump") as StateValue.Decimal).value,
            wallJump = (fields.getValue("wallJump") as StateValue.Flag).value,
            vx = (fields["vx"] as? StateValue.Decimal)?.value ?: 0.0,
            vy = (fields["vy"] as? StateValue.Decimal)?.value ?: 0.0,
            wallJumpTicks = (fields["wallJumpTicks"] as? StateValue.Integer)?.value ?: 0L,
        )
    }
}

internal object ClimbableCodec : StateCodec<Climbable> {
    override fun capture(
        value: Climbable,
        context: StateCaptureContext,
    ): StateValue = StateValue.Flag(value.enabled)

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Climbable = Climbable((state as StateValue.Flag).value)
}
