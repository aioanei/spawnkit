package dev.spawnkit.gameplay

import dev.spawnkit.gameplay.kit.SheetRows
import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.runtime.StateCaptureContext
import dev.spawnkit.runtime.StateCodec
import dev.spawnkit.runtime.StateRestoreContext
import dev.spawnkit.runtime.StateValue
import dev.spawnkit.runtime.World
import kotlin.math.abs

/** Chooses sprite-sheet cells from the object's actual movement. */
public data class Animate(
    /** One of `side` or `topdown`; rows follow [SheetRows]. */
    public val style: String = "side",
    /** Number of sheet cells advanced per second. */
    public val fps: Double = 8.0,
    /** Whether a position has been recorded. */
    public val tracked: Boolean = false,
    /** Last world x coordinate. */
    public val lastX: Double = 0.0,
    /** Last world y coordinate. */
    public val lastY: Double = 0.0,
    /** Number of ticks in the current animation. */
    public val clock: Long = 0,
)

internal class AnimateSystem(
    private val gameplay: Gameplay,
    private val graphics: Graphics2D,
) {
    fun trackNew(world: World) {
        for (entity in world.entities(gameplay.animate, graphics.sprite)) {
            val animate = world.get(entity, gameplay.animate) ?: continue
            if (animate.tracked) continue
            val (x, y) = graphics.worldPose(world, entity)
            world.set(entity, gameplay.animate, animate.copy(tracked = true, lastX = x, lastY = y))
        }
    }

    fun update(world: World) {
        for (entity in world.entities(gameplay.animate, graphics.sprite)) {
            val animate = world.get(entity, gameplay.animate) ?: continue
            val sprite = world.get(entity, graphics.sprite) ?: continue
            val (x, y) = graphics.worldPose(world, entity)
            val dx = if (animate.tracked) x - animate.lastX else 0.0
            val dy = if (animate.tracked) y - animate.lastY else 0.0
            val moving = abs(dx) > EPSILON || abs(dy) > EPSILON
            val body = world.get(entity, gameplay.body)
            val inAir = body != null && body.gravity != 0.0 && !body.onGround && !body.climbing
            val top = animate.style == "topdown"
            val row =
                if (top) {
                    if (moving) {
                        if (abs(dx) >= abs(dy)) {
                            if (dx < 0.0) SheetRows.TOP_LEFT else SheetRows.TOP_RIGHT
                        } else {
                            if (dy < 0.0) SheetRows.TOP_UP else SheetRows.TOP_DOWN
                        }.toLong()
                    } else {
                        sprite.row
                    }
                } else {
                    when {
                        inAir && body.vy < 0.0 -> SheetRows.SIDE_JUMP
                        inAir -> SheetRows.SIDE_FALL
                        moving -> SheetRows.SIDE_WALK
                        else -> SheetRows.SIDE_IDLE
                    }.toLong()
                }
            // Top-down characters stand on frame 0; side-view rows (idle breathing too) play, restarting when the row changes.
            val clock =
                when {
                    top -> if (moving) animate.clock + 1L else 0L
                    row != sprite.row -> 1L
                    else -> animate.clock + 1L
                }
            val frame = (clock * animate.fps / TICKS).toLong() % sprite.columns.coerceAtLeast(1L)
            val mirror = if (!top && abs(dx) > EPSILON) dx < 0.0 else sprite.flipX
            world.set(entity, graphics.sprite, sprite.copy(row = row, frame = frame, flipX = mirror))
            world.set(entity, gameplay.animate, animate.copy(tracked = true, lastX = x, lastY = y, clock = clock))
        }
    }

    private companion object {
        const val EPSILON = 1e-6
    }
}

internal object AnimateCodec : StateCodec<Animate> {
    override fun capture(
        value: Animate,
        context: StateCaptureContext,
    ): StateValue =
        StateValue.Record(
            buildMap {
                put("style", StateValue.Text(value.style))
                put("fps", StateValue.Decimal(value.fps))
                if (value.tracked) put("tracked", StateValue.Flag(true))
                if (value.lastX != 0.0) put("lastX", StateValue.Decimal(value.lastX))
                if (value.lastY != 0.0) put("lastY", StateValue.Decimal(value.lastY))
                if (value.clock != 0L) put("clock", StateValue.Integer(value.clock))
            },
        )

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Animate {
        val fields = (state as StateValue.Record).fields
        return Animate(
            style = (fields.getValue("style") as StateValue.Text).value,
            fps = (fields.getValue("fps") as StateValue.Decimal).value,
            tracked = (fields["tracked"] as? StateValue.Flag)?.value ?: false,
            lastX = (fields["lastX"] as? StateValue.Decimal)?.value ?: 0.0,
            lastY = (fields["lastY"] as? StateValue.Decimal)?.value ?: 0.0,
            clock = (fields["clock"] as? StateValue.Integer)?.value ?: 0L,
        )
    }
}
