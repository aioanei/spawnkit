package dev.spawnkit.gameplay

import dev.spawnkit.runtime.EntityHandle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

/** The starting points of the sound effects maker (#134). Each is a recipe for SpawnKit's own synthesizer. */
public enum class SoundPreset(
    /** Name shown to creators. */
    public val label: String,
) {
    /** A bright two-note chime. */
    Coin("Coin"),

    /** A quick rising boop. */
    Jump("Jump"),

    /** A short crunchy thud. */
    Hit("Hit"),

    /** A rising, wobbling arpeggio. */
    PowerUp("Power-up"),

    /** A long rumble of noise. */
    Explosion("Explosion"),

    /** A falling zap. */
    Laser("Laser"),

    /** A tiny tick, for buttons. */
    Click("Click"),
}

/**
 * A sound made by SpawnKit's synthesizer from a few settings rather than an audio file (#134), so games stay small and
 * every sound is SpawnKit's own work. The same settings always make the same sound on every platform.
 */
public data class SoundEffect(
    /** The recipe it starts from. */
    public val preset: SoundPreset = SoundPreset.Coin,
    /** Semitones up (positive) or down (negative), from [MIN_PITCH] to [MAX_PITCH]. */
    public val pitch: Long = 0,
    /** Length in percent of the preset's own, from [MIN_LENGTH] to [MAX_LENGTH]. */
    public val length: Long = 100,
    /** How rough it sounds, from 0 (clean) to 100 (very crunchy). */
    public val crunch: Long = 0,
    /** Which variation of the preset: 0 is the preset itself; other numbers change it a little, always the same way. */
    public val variation: Long = 0,
) {
    init {
        require(pitch in MIN_PITCH..MAX_PITCH) { "The pitch must be from $MIN_PITCH to $MAX_PITCH semitones" }
        require(length in MIN_LENGTH..MAX_LENGTH) { "The length must be from $MIN_LENGTH to $MAX_LENGTH percent" }
        require(crunch in 0..MAX_CRUNCH) { "The crunch must be from 0 to $MAX_CRUNCH" }
        require(variation in 0..MAX_VARIATION) { "The variation must be from 0 to $MAX_VARIATION" }
    }

    /** The settings as one line, the payload of a "Play sound" block. */
    public fun encode(): String = "${preset.name}|$pitch|$length|$crunch|$variation"

    /** Limits and decoding. */
    public companion object {
        /** Lowest pitch change. */
        public const val MIN_PITCH: Long = -12

        /** Highest pitch change. */
        public const val MAX_PITCH: Long = 12

        /** Shortest length, in percent. */
        public const val MIN_LENGTH: Long = 25

        /** Longest length, in percent. */
        public const val MAX_LENGTH: Long = 400

        /** Most crunch. */
        public const val MAX_CRUNCH: Long = 100

        /** Largest variation number. */
        public const val MAX_VARIATION: Long = 999

        /** The settings [encode] wrote, or `null` when [text] is not such a line. */
        public fun decode(text: String): SoundEffect? =
            runCatching {
                val (preset, pitch, length, crunch, variation) = text.split('|')
                SoundEffect(SoundPreset.valueOf(preset), pitch.toLong(), length.toLong(), crunch.toLong(), variation.toLong())
            }.getOrNull()
    }
}

/**
 * A visual effect a rule asked for (#134). Effects are drawn by players over the game and never change the game
 * itself, so a game plays out the same with or without them.
 */
public sealed interface ScreenEffect {
    /** Shakes the camera by up to [strength] tenths of a unit for [seconds]. */
    public data class Shake(
        /** How far the view moves, from 1 to 10. */
        public val strength: Long,
        /** How long it shakes. */
        public val seconds: Double,
    ) : ScreenEffect

    /** Covers the screen with [color] that fades out over [seconds]. */
    public data class Flash(
        /** ARGB colour. */
        public val color: Long,
        /** How long it takes to fade. */
        public val seconds: Double,
    ) : ScreenEffect

    /** Throws [count] small squares of [color] out from the object that asked. */
    public data class Burst(
        /** ARGB colour. */
        public val color: Long,
        /** How many squares. */
        public val count: Long,
    ) : ScreenEffect

    /** Makes the object that asked blink for [seconds]. */
    public data class Blink(
        /** How long it blinks. */
        public val seconds: Double,
    ) : ScreenEffect

    /** Encoding of effect payloads. */
    public companion object {
        /** [effect] as the payload of a rule block. */
        public fun encode(effect: ScreenEffect): String =
            buildJsonObject {
                when (effect) {
                    is Shake -> {
                        put("effect", JsonPrimitive("shake"))
                        put("strength", JsonPrimitive(effect.strength))
                        put("seconds", decimal(effect.seconds))
                    }

                    is Flash -> {
                        put("effect", JsonPrimitive("flash"))
                        put("color", JsonPrimitive(effect.color))
                        put("seconds", decimal(effect.seconds))
                    }

                    is Burst -> {
                        put("effect", JsonPrimitive("burst"))
                        put("color", JsonPrimitive(effect.color))
                        put("count", JsonPrimitive(effect.count))
                    }

                    is Blink -> {
                        put("effect", JsonPrimitive("blink"))
                        put("seconds", decimal(effect.seconds))
                    }
                }
            }.toString()

        /**
         * The effect [encode] wrote, or `null` when [payload] is not one or is outside the limits of the Show effect
         * block (a program or a shared game can ask directly, and a huge burst would freeze the player).
         */
        public fun decode(payload: String): ScreenEffect? =
            runCatching {
                val json = Json.parseToJsonElement(payload).jsonObject

                fun whole(key: String) = json.getValue(key).jsonPrimitive.longOrNull!!

                fun seconds() = json.getValue("seconds").jsonPrimitive.doubleOrNull!!
                when (json.getValue("effect").jsonPrimitive.content) {
                    "shake" -> Shake(whole("strength"), seconds())
                    "flash" -> Flash(whole("color"), seconds())
                    "burst" -> Burst(whole("color"), whole("count"))
                    "blink" -> Blink(seconds())
                    else -> null
                }?.let { Action.ShowEffect(it).effect }
            }.getOrNull()
    }
}

/** A screen effect with the object whose rule asked for it, which blinks, and for a burst where that object was. */
public data class ScreenRequest(
    /** The effect. */
    public val effect: ScreenEffect,
    /** The object whose rule asked. */
    public val entity: EntityHandle,
    /** For a burst, the world position of the object when its rule asked; it may be gone by the time it is drawn. */
    public val at: Pair<Double, Double>? = null,
) {
    /** Decoding of effect payloads. */
    public companion object {
        /** The request in [payload] from [entity]'s rule, or `null` when it is damaged. */
        public fun parse(
            payload: String,
            entity: EntityHandle,
        ): ScreenRequest? {
            val lines = payload.split('\n')
            val effect = ScreenEffect.decode(lines.first()) ?: return null
            val at = if (lines.size == 3) lines[1].toDoubleOrNull()?.let { x -> lines[2].toDoubleOrNull()?.let { x to it } } else null
            return ScreenRequest(effect, entity, at)
        }
    }
}
