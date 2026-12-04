package dev.spawnkit.gameplay

import dev.spawnkit.runtime.CheckpointSystem
import dev.spawnkit.runtime.StateCaptureContext
import dev.spawnkit.runtime.StateCodec
import dev.spawnkit.runtime.StateRestoreContext
import dev.spawnkit.runtime.StateValue
import dev.spawnkit.runtime.World
import dev.spawnkit.runtime.WorldCommands
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Counts an object's number down by one every [seconds] while it is above zero (#136), for a time limit such as
 * "Time: 30". "Number is = 0" then tells when time is up.
 */
public data class Countdown(
    /** Seconds between steps. */
    public val seconds: Double = 1.0,
    /** Moments since the last step. Play state, not a property. */
    public val ticks: Long = 0,
)

/** Steps countdowns; it runs inside the movement system, so worlds keep their saved-state fingerprints. */
internal class CountdownSystem(
    private val gameplay: Gameplay,
) : CheckpointSystem {
    override fun update(
        world: World,
        commands: WorldCommands,
    ) {
        for (entity in world.entities(gameplay.countdown, gameplay.number)) {
            val countdown = world.get(entity, gameplay.countdown) ?: continue
            val number = world.get(entity, gameplay.number) ?: continue
            if (number.value <= 0) continue
            val period = (countdown.seconds * TICKS).toLong().coerceAtLeast(1)
            val ticks = countdown.ticks + 1
            if (ticks >= period) {
                world.set(entity, gameplay.number, number.copy(value = number.value - 1))
                world.set(entity, gameplay.countdown, countdown.copy(ticks = 0))
            } else {
                world.set(entity, gameplay.countdown, countdown.copy(ticks = ticks))
            }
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

internal object CountdownCodec : StateCodec<Countdown> {
    override fun capture(
        value: Countdown,
        context: StateCaptureContext,
    ): StateValue =
        StateValue.Record(
            buildMap {
                put("seconds", StateValue.Decimal(value.seconds))
                if (value.ticks != 0L) put("ticks", StateValue.Integer(value.ticks))
            },
        )

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Countdown {
        val f = (state as StateValue.Record).fields
        return Countdown((f.getValue("seconds") as StateValue.Decimal).value, (f["ticks"] as? StateValue.Integer)?.value ?: 0L)
    }
}

/** A line a "Say" block asked players to show (#136): who says it and what. */
public data class DialogueLine(
    /** Speaker's name; may be empty. */
    public val speaker: String,
    /** What is said. */
    public val text: String,
) {
    /** Encoding of the block payload. */
    public companion object {
        /** [line] as the payload of a Say block. */
        public fun encode(line: DialogueLine): String =
            buildJsonObject {
                put("speaker", JsonPrimitive(line.speaker))
                put("text", JsonPrimitive(line.text))
            }.toString()

        /** The line [encode] wrote, or `null` when [payload] is not one. */
        public fun decode(payload: String): DialogueLine? =
            runCatching {
                val json = Json.parseToJsonElement(payload).jsonObject
                DialogueLine(json.getValue("speaker").jsonPrimitive.content, json.getValue("text").jsonPrimitive.content)
            }.getOrNull()
    }
}
