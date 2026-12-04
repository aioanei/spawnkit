package dev.spawnkit.player

import dev.spawnkit.gameplay.Music
import dev.spawnkit.gameplay.SoundEffect
import dev.spawnkit.gameplay.SoundPreset
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * SpawnKit's own sound effects synthesizer (#134): it turns a [SoundEffect]'s few settings into 16-bit mono samples.
 * Every preset is a recipe of a wave shape, a pitch that slides, an envelope and a few flourishes, so games carry
 * settings rather than audio files and every sound is SpawnKit's own work (Apache-2.0).
 *
 * Sound is output only. The game never reads it back, so the floating-point maths here does not need the engine's
 * cross-platform determinism; the same settings still sound the same everywhere.
 */
object SoundSynth {
    /** Samples per second of every rendered sound. */
    const val SAMPLE_RATE: Int = 22_050

    /** The longest sound, in seconds; longer settings are cut off. */
    const val MAX_SECONDS: Double = 3.0

    private const val FADE_SECONDS = 0.05

    /** [sound] as 16-bit mono samples at [SAMPLE_RATE]. */
    fun render(sound: SoundEffect): ShortArray {
        val recipe = recipe(sound)
        val total = recipe.attack + recipe.sustain + recipe.decay
        val count = (total.coerceAtMost(MAX_SECONDS) * SAMPLE_RATE).roundToInt().coerceAtLeast(1)
        val samples = ShortArray(count)
        val crunch = sound.crunch / SoundEffect.MAX_CRUNCH.toDouble()
        // Crunch lowers the resolution, holds samples for longer and drives the wave into clipping, like old consoles.
        val levels = 2.0.pow(12.0 - 9.0 * crunch)
        val hold = 1 + (crunch * 6).toInt()
        val drive = 1.0 + 2.5 * crunch
        var phase = 0.0
        var noise = Noise(sound.variation * 7_919 + sound.preset.ordinal * 104_729 + 1)
        var noiseValue = 0.0
        var noisePhase = 0.0
        var held = 0.0
        for (i in 0 until count) {
            val t = i / SAMPLE_RATE.toDouble()
            val progress = t / total
            var frequency = recipe.start * (recipe.end / recipe.start).pow(progress)
            if (recipe.arpTime > 0.0 && t >= recipe.arpTime) frequency *= recipe.arpRatio
            if (recipe.vibratoDepth > 0.0) frequency *= 1.0 + recipe.vibratoDepth * sin(2 * PI * recipe.vibratoHz * t)
            phase = (phase + frequency / SAMPLE_RATE) % 1.0
            val wave =
                when (recipe.wave) {
                    Wave.Square -> {
                        if (phase < recipe.duty) 1.0 else -1.0
                    }

                    Wave.Saw -> {
                        2.0 * phase - 1.0
                    }

                    Wave.Triangle -> {
                        if (phase < 0.5) 4.0 * phase - 1.0 else 3.0 - 4.0 * phase
                    }

                    Wave.Sine -> {
                        sin(2 * PI * phase)
                    }

                    Wave.Noise -> {
                        // Noise changes value at a rate tied to the pitch, so sliding noise sounds like a falling rumble.
                        noisePhase += frequency * NOISE_SPEED / SAMPLE_RATE
                        while (noisePhase >= 1.0) {
                            noisePhase -= 1.0
                            noiseValue = noise.next()
                        }
                        noiseValue
                    }
                }
            val mixed =
                if (recipe.noise > 0.0 &&
                    recipe.wave != Wave.Noise
                ) {
                    wave * (1 - recipe.noise) + noise.next() * recipe.noise
                } else {
                    wave
                }
            val value = (mixed * envelope(recipe, t) * drive).coerceIn(-1.0, 1.0)
            if (i % hold == 0) held = (value * levels).roundToInt() / levels
            samples[i] = (held * VOLUME * Short.MAX_VALUE).roundToInt().toShort()
        }
        // A sound cut at MAX_SECONDS is still loud there: fade its last moment out instead of ending with a click.
        if (total > MAX_SECONDS) {
            val fade = minOf(count, (FADE_SECONDS * SAMPLE_RATE).roundToInt())
            for (k in 0 until fade) {
                val i = count - fade + k
                samples[i] = (samples[i] * (fade - 1 - k).toDouble() / fade).roundToInt().toShort()
            }
        }
        return samples
    }

    /**
     * [music] as one loop of 16-bit mono samples at [SAMPLE_RATE] (#147): [Music.STEPS] eighth notes at its tempo. A
     * note that rings past the end of the loop continues at its start, so the loop repeats without a seam. An empty or
     * silent song gives silence of the same length.
     */
    fun renderSong(music: Music): ShortArray {
        val step = 60.0 / music.tempo.coerceIn(Music.MIN_TEMPO, Music.MAX_TEMPO) / 2
        val length = (Music.STEPS * step * SAMPLE_RATE).roundToInt()
        val mix = DoubleArray(length)
        val scale = scaleSemitones[music.scale] ?: scaleSemitones.getValue(Music.MAJOR)

        fun frequency(
            root: Double,
            note: Int,
        ) = root * 2.0.pow(scale[note] / 12.0)

        fun add(
            at: Int,
            seconds: Double,
            amplitude: Double,
            voice: (t: Double) -> Double,
        ) {
            val count = (seconds * SAMPLE_RATE).roundToInt()
            for (i in 0 until count) {
                val t = i / SAMPLE_RATE.toDouble()
                mix[(at + i) % length] += amplitude * voice(t)
            }
        }
        val noise = Noise(music.hashCode().toLong())
        for (k in 0 until Music.STEPS) {
            val at = (k * step * SAMPLE_RATE).roundToInt()
            music.melodySteps()[k]?.let { note ->
                val hz = frequency(MELODY_ROOT, note)
                add(at, step * 0.9, 0.22) { t -> square(hz * t, 0.25) * pluck(t, step * 0.9) }
            }
            music.bassSteps()[k]?.let { note ->
                val hz = frequency(BASS_ROOT, note)
                add(at, step * 1.8, 0.32) { t -> triangle(hz * t) * pluck(t, step * 1.8) }
            }
            when (music.drumSteps()[k]) {
                Music.Drum.Kick -> {
                    add(at, 0.14, 0.7) { t -> sin(2 * PI * (150.0 * t - 380.0 * t * t)) * (1 - t / 0.14) }
                }

                Music.Drum.Snare -> {
                    add(at, 0.12, 0.3) { t -> (0.7 * noise.next() + 0.3 * sin(2 * PI * 190.0 * t)) * (1 - t / 0.12) }
                }

                Music.Drum.HiHat -> {
                    add(at, 0.035, 0.12) { t -> noise.next() * (1 - t / 0.035) }
                }

                null -> {}
            }
        }
        val gain = MUSIC_VOLUME * music.volume.coerceIn(0, 100) / 100.0
        return ShortArray(length) { i ->
            (mix[i] * gain)
                .coerceIn(-1.0, 1.0)
                .times(Short.MAX_VALUE)
                .roundToInt()
                .toShort()
        }
    }

    private fun square(
        cycles: Double,
        duty: Double,
    ) = if (cycles % 1.0 < duty) 1.0 else -1.0

    private fun triangle(cycles: Double): Double {
        val phase = cycles % 1.0
        return if (phase < 0.5) 4.0 * phase - 1.0 else 3.0 - 4.0 * phase
    }

    /** A quick rise, then a fall to silence at [seconds]. */
    private fun pluck(
        t: Double,
        seconds: Double,
    ) = minOf(1.0, t / 0.005) * (1.0 - t / seconds).coerceAtLeast(0.0)

    /** Semitones above the root of notes 1 to 8 of each scale. */
    private val scaleSemitones: Map<String, List<Int>> =
        mapOf(
            Music.MAJOR to listOf(0, 2, 4, 5, 7, 9, 11, 12),
            Music.MINOR to listOf(0, 2, 3, 5, 7, 8, 10, 12),
            Music.PENTATONIC to listOf(0, 2, 4, 7, 9, 12, 14, 16),
        )

    /** Note 1 of the melody (C5) and of the bass (C3), in hertz. */
    private const val MELODY_ROOT = 523.25
    private const val BASS_ROOT = 130.81
    private const val MUSIC_VOLUME = 0.6

    /** Loudness over time: a rise, a punchy hold, then a fade to silence. */
    private fun envelope(
        recipe: Recipe,
        t: Double,
    ): Double =
        when {
            t < recipe.attack -> {
                t / recipe.attack
            }

            t < recipe.attack + recipe.sustain -> {
                1.0 + recipe.punch * (1.0 - (t - recipe.attack) / recipe.sustain)
            }

            else -> {
                (1.0 - (t - recipe.attack - recipe.sustain) / recipe.decay).coerceAtLeast(0.0)
            }
        }

    /** The preset's recipe with the sound's pitch, length and variation applied. */
    internal fun recipe(sound: SoundEffect): Recipe {
        val base = presets.getValue(sound.preset)
        val pitch = 2.0.pow(sound.pitch / 12.0)
        val length = sound.length / 100.0
        val varied =
            if (sound.variation == 0L) {
                base
            } else {
                val random = Noise(sound.variation * 31 + sound.preset.ordinal + 17)

                fun around(spread: Double) = 1.0 + spread * random.next()
                base.copy(
                    start = base.start * around(0.15),
                    end = base.end * around(0.2),
                    sustain = base.sustain * around(0.2),
                    decay = base.decay * around(0.2),
                    duty = (base.duty + 0.15 * random.next()).coerceIn(0.1, 0.9),
                    arpRatio = if (base.arpTime > 0.0) base.arpRatio * around(0.05) else base.arpRatio,
                    vibratoHz = base.vibratoHz * around(0.3),
                )
            }
        return varied.copy(
            start = varied.start * pitch,
            end = varied.end * pitch,
            attack = varied.attack * length,
            sustain = varied.sustain * length,
            decay = varied.decay * length,
            arpTime = varied.arpTime * length,
        )
    }

    /** One preset: a wave and how its pitch and loudness change. Times are in seconds, pitches in hertz. */
    internal data class Recipe(
        val wave: Wave,
        val start: Double,
        val end: Double = start,
        val attack: Double = 0.0,
        val sustain: Double,
        val decay: Double,
        val punch: Double = 0.0,
        val duty: Double = 0.5,
        val arpTime: Double = 0.0,
        val arpRatio: Double = 1.0,
        val vibratoDepth: Double = 0.0,
        val vibratoHz: Double = 0.0,
        val noise: Double = 0.0,
    )

    internal enum class Wave { Square, Saw, Triangle, Sine, Noise }

    private val presets: Map<SoundPreset, Recipe> =
        mapOf(
            SoundPreset.Coin to Recipe(Wave.Square, 988.0, sustain = 0.07, decay = 0.25, punch = 0.4, arpTime = 0.07, arpRatio = 1.335),
            SoundPreset.Jump to Recipe(Wave.Square, 280.0, 620.0, sustain = 0.06, decay = 0.16, duty = 0.3),
            SoundPreset.Hit to Recipe(Wave.Square, 240.0, 70.0, sustain = 0.03, decay = 0.14, punch = 0.6, noise = 0.55),
            SoundPreset.PowerUp to
                Recipe(
                    Wave.Square,
                    440.0,
                    880.0,
                    sustain = 0.22,
                    decay = 0.3,
                    arpTime = 0.12,
                    arpRatio = 1.25,
                    vibratoDepth = 0.04,
                    vibratoHz = 14.0,
                ),
            SoundPreset.Explosion to Recipe(Wave.Noise, 220.0, 40.0, sustain = 0.12, decay = 0.75, punch = 0.8),
            SoundPreset.Laser to Recipe(Wave.Saw, 1_500.0, 220.0, sustain = 0.04, decay = 0.18),
            SoundPreset.Click to Recipe(Wave.Square, 1_800.0, 1_500.0, sustain = 0.008, decay = 0.03, duty = 0.25),
        )

    /** A tiny seeded generator of values from -1 to 1, so noise and variations repeat exactly. */
    private class Noise(
        seed: Long,
    ) {
        private var state = seed xor 0x5DEECE66DL

        fun next(): Double {
            state = (state * 0x5DEECE66DL + 0xBL) and ((1L shl 48) - 1)
            return (state ushr 16).toDouble() / (1L shl 32).toDouble() * 2.0 - 1.0
        }
    }

    private const val VOLUME = 0.55
    private const val NOISE_SPEED = 8.0
}

/** [samples] as a WAV file: 16-bit mono PCM at [sampleRate]. */
fun wavFile(
    samples: ShortArray,
    sampleRate: Int = SoundSynth.SAMPLE_RATE,
): ByteArray {
    val data = samples.size * 2
    val out = ByteArray(44 + data)
    var at = 0

    fun text(value: String) = value.forEach { out[at++] = it.code.toByte() }

    fun int(value: Int) = repeat(4) { out[at++] = (value ushr (8 * it)).toByte() }

    fun short(value: Int) = repeat(2) { out[at++] = (value ushr (8 * it)).toByte() }
    text("RIFF")
    int(36 + data)
    text("WAVEfmt ")
    int(16)
    short(1)
    short(1)
    int(sampleRate)
    int(sampleRate * 2)
    short(2)
    short(16)
    text("data")
    int(data)
    samples.forEach { short(it.toInt()) }
    return out
}

/**
 * Plays sounds on the platform's audio output. Implementations never throw: a device without sound simply stays silent,
 * because a game must play the same with or without it.
 */
interface SoundOutput {
    /** Plays [sound] once, overlapping sounds already playing. */
    fun play(sound: SoundEffect)

    /**
     * Loops [music] as background music in place of any music playing, or stops the music when `null` (#147). Calling it
     * again with the same song keeps it playing without starting over.
     */
    fun music(music: Music?) = Unit
}

/** Plays nothing; for tests and hosts without audio. */
object SilentSound : SoundOutput {
    override fun play(sound: SoundEffect) = Unit
}

/** Rendered samples of recent sounds, so a sound a game plays often is synthesized once. */
internal object SoundBank {
    private val cache = LinkedHashMap<SoundEffect, ShortArray>()

    fun samples(sound: SoundEffect): ShortArray =
        cache.getOrPut(sound) {
            if (cache.size >= LIMIT) cache.remove(cache.keys.first())
            SoundSynth.render(sound)
        }

    private const val LIMIT = 64

    private val songs = LinkedHashMap<Music, ShortArray>()

    /** One loop of [music], rendered once while it is among the last few songs. */
    fun song(music: Music): ShortArray =
        songs.getOrPut(music) {
            if (songs.size >= SONGS) songs.remove(songs.keys.first())
            SoundSynth.renderSong(music)
        }

    private const val SONGS = 4
}

/** The platform's sound output: Web Audio elements, Android `AudioTrack`, Java Sound or `AVAudioEngine`. */
expect fun platformSoundOutput(): SoundOutput
