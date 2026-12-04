package dev.spawnkit.gameplay

import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.runtime.CheckpointSystem
import dev.spawnkit.runtime.StateCaptureContext
import dev.spawnkit.runtime.StateCodec
import dev.spawnkit.runtime.StateRestoreContext
import dev.spawnkit.runtime.StateValue
import dev.spawnkit.runtime.World
import dev.spawnkit.runtime.WorldCommands

/**
 * Hearts an object has (Bundle A, issue #134). "Take damage" and "Heal" blocks ask for a change; after the rules of a
 * moment, the engine applies it: a hit takes hearts, knocks a body back and keeps the object safe for [safeSeconds],
 * while it blinks; healing never goes past [max].
 */
public data class Health(
    /** Most hearts. */
    public val max: Long = DEFAULT_HEARTS,
    /** Hearts now; 0 means out of hearts. */
    public val current: Long = DEFAULT_HEARTS,
    /** Seconds the object cannot be hurt again after a hit. */
    public val safeSeconds: Double = DEFAULT_SAFE_SECONDS,
    /** How hard a hit pushes a body up and back, in units per second; 0 for no push. */
    public val knockback: Double = DEFAULT_KNOCKBACK,
    /** Moments of safety left after the last hit. Play state, not a property. */
    public val safeTicks: Long = 0,
    /** Damage asked for during this moment, applied after the rules. Play state, not a property. */
    public val damage: Long = 0,
    /** Healing asked for during this moment, applied after the rules. Play state, not a property. */
    public val healing: Long = 0,
    /** Whether the object lost hearts in the last moment, so "Was hurt" is true for one moment. Play state. */
    public val hurt: Boolean = false,
) {
    /** Whether the object is safe from hits now, so it blinks. */
    public val safe: Boolean get() = safeTicks > 0

    /** Default values. */
    public companion object {
        /** Hearts of a new health. */
        public const val DEFAULT_HEARTS: Long = 3

        /** Safe time after a hit. */
        public const val DEFAULT_SAFE_SECONDS: Double = 1.0

        /** Push of a hit. */
        public const val DEFAULT_KNOCKBACK: Double = 8.0

        /** Most hearts an object can have. */
        public const val MAX_HEARTS: Long = 99
    }
}

/**
 * Shows the hearts of the first object tagged [tag]: the object's sprite (a heart, tiled) is made as wide as that
 * many hearts, so three hearts show three pictures side by side. With no hearts left, nothing is shown.
 */
public data class HeartsDisplay(
    /** Tag of the object whose hearts are shown, usually `player`. */
    public val tag: String = "player",
    /** Width of one heart in world units. */
    public val heartWidth: Double = 1.0,
)

/** Applies the damage and healing rules asked for, counts down safe time, and sizes hearts displays. */
internal class HealthSystem(
    private val gameplay: Gameplay,
    private val graphics: Graphics2D,
) : CheckpointSystem {
    override fun update(
        world: World,
        commands: WorldCommands,
    ) {
        for (entity in world.entities(gameplay.health)) {
            val before = world.get(entity, gameplay.health) ?: continue
            var health = before.copy(safeTicks = (before.safeTicks - 1).coerceAtLeast(0), hurt = false)
            if (health.damage > 0 && !before.safe && health.current > 0) {
                health =
                    health.copy(
                        current = (health.current - health.damage).coerceAtLeast(0),
                        safeTicks = (health.safeSeconds * TICKS).toLong().coerceAtLeast(0),
                        hurt = true,
                    )
                knockBack(world, entity, health.knockback)
            }
            if (health.healing > 0) health = health.copy(current = (health.current + health.healing).coerceAtMost(health.max))
            health = health.copy(damage = 0, healing = 0)
            if (health != before) world.set(entity, gameplay.health, health)
        }
        for (entity in world.entities(gameplay.hearts, graphics.sprite)) {
            val display = world.get(entity, gameplay.hearts) ?: continue
            val sprite = world.get(entity, graphics.sprite) ?: continue
            val hearts =
                gameplay
                    .tagged(world, display.tag)
                    .firstNotNullOfOrNull { world.get(it, gameplay.health) }
                    ?.current ?: 0L
            val width = hearts * display.heartWidth
            val shown = hearts > 0
            if ((shown && sprite.width != width) || sprite.visible != shown) {
                world.set(entity, graphics.sprite, sprite.copy(width = if (shown) width else sprite.width, visible = shown))
            }
        }
    }

    /**
     * Sends a hit body back the way it was going. With gravity it also pops up; without (seen from above) it goes back
     * along both axes, so a hit never slides it toward the top of the screen.
     */
    private fun knockBack(
        world: World,
        entity: dev.spawnkit.runtime.EntityHandle,
        push: Double,
    ) {
        if (push <= 0.0) return
        val body = world.get(entity, gameplay.body) ?: return

        fun back(speed: Double) =
            when {
                speed > 0.0 -> -push
                speed < 0.0 -> push
                else -> 0.0
            }
        val backX = back(body.vx)
        val topDown = body.gravity == 0.0
        val backY = if (topDown) back(body.vy) else -push
        world.set(entity, gameplay.body, body.copy(vx = backX, vy = backY))
        // Controls keep their own speed; turn it round too, or the next moment walks straight back in.
        world.get(entity, gameplay.controls)?.let {
            world.set(entity, gameplay.controls, if (topDown) it.copy(vx = backX, vy = backY) else it.copy(vx = backX))
        }
    }

    override fun captureState(context: StateCaptureContext): StateValue = StateValue.Null

    override fun restoreState(
        state: StateValue,
        context: StateRestoreContext,
    ) = Unit

    private companion object {
        const val TICKS = 60.0
    }
}

internal object HealthCodec : StateCodec<Health> {
    override fun capture(
        value: Health,
        context: StateCaptureContext,
    ): StateValue =
        StateValue.Record(
            buildMap {
                put("max", StateValue.Integer(value.max))
                put("current", StateValue.Integer(value.current))
                put("safeSeconds", StateValue.Decimal(value.safeSeconds))
                put("knockback", StateValue.Decimal(value.knockback))
                if (value.safeTicks != 0L) put("safeTicks", StateValue.Integer(value.safeTicks))
                if (value.damage != 0L) put("damage", StateValue.Integer(value.damage))
                if (value.healing != 0L) put("healing", StateValue.Integer(value.healing))
                if (value.hurt) put("hurt", StateValue.Flag(true))
            },
        )

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Health {
        val f = (state as StateValue.Record).fields

        fun whole(key: String) = (f[key] as? StateValue.Integer)?.value ?: 0L
        return Health(
            whole("max"),
            whole("current"),
            (f.getValue("safeSeconds") as StateValue.Decimal).value,
            (f.getValue("knockback") as StateValue.Decimal).value,
            whole("safeTicks"),
            whole("damage"),
            whole("healing"),
            (f["hurt"] as? StateValue.Flag)?.value ?: false,
        )
    }
}

internal object HeartsDisplayCodec : StateCodec<HeartsDisplay> {
    override fun capture(
        value: HeartsDisplay,
        context: StateCaptureContext,
    ): StateValue = StateValue.Record(mapOf("tag" to StateValue.Text(value.tag), "heartWidth" to StateValue.Decimal(value.heartWidth)))

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): HeartsDisplay {
        val f = (state as StateValue.Record).fields
        return HeartsDisplay((f.getValue("tag") as StateValue.Text).value, (f.getValue("heartWidth") as StateValue.Decimal).value)
    }
}
