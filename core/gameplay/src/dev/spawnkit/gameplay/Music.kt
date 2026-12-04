package dev.spawnkit.gameplay

import dev.spawnkit.runtime.StateCaptureContext
import dev.spawnkit.runtime.StateCodec
import dev.spawnkit.runtime.StateRestoreContext
import dev.spawnkit.runtime.StateValue

/**
 * Background music (#147): a tiny step sequencer song. While an object with Music is in the scene being played, players
 * loop its song; removing the object or leaving the scene stops it. Like sound effects it is output only, so a game plays
 * the same without it.
 *
 * Each track has [STEPS] steps, one character per step, played as eighth notes at [tempo] beats a minute:
 * - [melody] and [bass]: `1` to `8` are the notes of the [scale] from its lowest, and `.` is a rest. In the bright and
 *   dark scales `8` is an octave above `1`; the calm scale has five notes to an octave, so there `6` is the octave and
 *   `8` goes higher;
 * - [drums]: `k` kick, `s` snare, `h` hi-hat, and `.` silence.
 *
 * Other characters are rests, and a track shorter than [STEPS] is padded with rests.
 */
public data class Music(
    /** The tune, high up. */
    public val melody: String = SUNNY_MELODY,
    /** The low notes under it. */
    public val bass: String = SUNNY_BASS,
    /** The beat. */
    public val drums: String = SUNNY_DRUMS,
    /** Beats a minute, from [MIN_TEMPO] to [MAX_TEMPO]; each step is half a beat. */
    public val tempo: Long = DEFAULT_TEMPO,
    /** Which notes `1` to `8` are: one of [SCALES]. */
    public val scale: String = MAJOR,
    /** Loudness, from 0 to 100. */
    public val volume: Long = DEFAULT_VOLUME,
) {
    /** [melody] as [STEPS] scale steps from 0, or `null` for a rest. */
    public fun melodySteps(): List<Int?> = notes(melody)

    /** [bass] as [STEPS] scale steps from 0, or `null` for a rest. */
    public fun bassSteps(): List<Int?> = notes(bass)

    /** [drums] as [STEPS] drum hits, or `null` for silence. */
    public fun drumSteps(): List<Drum?> = steps(drums).map { c -> Drum.entries.firstOrNull { it.symbol == c } }

    /** Whether no track plays anything. */
    public val silent: Boolean get() = melodySteps().all { it == null } && bassSteps().all { it == null } && drumSteps().all { it == null }

    /** A drum sound of the [drums] track. */
    public enum class Drum(
        /** Its character in the track. */
        public val symbol: Char,
        /** Its name in the builder. */
        public val label: String,
    ) {
        /** A low thump. */
        Kick('k', "Kick"),

        /** A sharp crack. */
        Snare('s', "Snare"),

        /** A short tick. */
        HiHat('h', "Hi-hat"),
    }

    /** Track format and the ready-made songs. */
    public companion object {
        /** Steps in every track. */
        public const val STEPS: Int = 16

        /** Highest note number in [melody] and [bass]. */
        public const val NOTES: Int = 8

        /** Slowest tempo. */
        public const val MIN_TEMPO: Long = 60

        /** Fastest tempo. */
        public const val MAX_TEMPO: Long = 200

        /** Tempo of a new song. */
        public const val DEFAULT_TEMPO: Long = 120

        /** Loudness of a new song. */
        public const val DEFAULT_VOLUME: Long = 60

        /** Bright and happy. */
        public const val MAJOR: String = "major"

        /** Dark or spooky. */
        public const val MINOR: String = "minor"

        /** Calm: five notes that always sound well together. */
        public const val PENTATONIC: String = "pentatonic"

        /** Every scale, with its name in the builder. */
        public val SCALES: List<Pair<String, String>> =
            listOf(MAJOR to "Bright (major)", MINOR to "Dark (minor)", PENTATONIC to "Calm (pentatonic)")

        internal const val SUNNY_MELODY = "1.3.5.8.6.5.3.5."
        internal const val SUNNY_BASS = "1...1...4...5..."
        internal const val SUNNY_DRUMS = "k.h.s.h.k.k.s.h."

        /** A cheerful song, the default. */
        public val SUNNY: Music = Music()

        /** A slow, dark song for spooky games. */
        public val SPOOKY: Music =
            Music(melody = "1.2.3.2.1...5.4.", bass = "1.......6...5...", drums = "k...s...k.k.s...", tempo = 90, scale = MINOR)

        /** [track] cut or padded to [STEPS] characters. */
        public fun steps(track: String): List<Char> = List(STEPS) { track.getOrElse(it) { '.' } }

        private fun notes(track: String): List<Int?> = steps(track).map { c -> c.digitToIntOrNull()?.takeIf { it in 1..NOTES }?.minus(1) }

        /** Whether [track] is a valid melody or bass track: [STEPS] characters at most, each a note or a rest. */
        public fun isNoteTrack(track: String): Boolean = track.length <= STEPS && track.all { it == '.' || it in '1'..'8' }

        /** Whether [track] is a valid drum track: [STEPS] characters at most, each a drum or a rest. */
        public fun isDrumTrack(track: String): Boolean =
            track.length <= STEPS && track.all { c -> c == '.' || Drum.entries.any { it.symbol == c } }
    }
}

internal object MusicCodec : StateCodec<Music> {
    override fun capture(
        value: Music,
        context: StateCaptureContext,
    ): StateValue =
        StateValue.Record(
            mapOf(
                "melody" to StateValue.Text(value.melody),
                "bass" to StateValue.Text(value.bass),
                "drums" to StateValue.Text(value.drums),
                "tempo" to StateValue.Integer(value.tempo),
                "scale" to StateValue.Text(value.scale),
                "volume" to StateValue.Integer(value.volume),
            ),
        )

    override fun restore(
        state: StateValue,
        context: StateRestoreContext,
    ): Music {
        val f = (state as StateValue.Record).fields

        fun text(key: String) = (f.getValue(key) as StateValue.Text).value

        fun whole(key: String) = (f.getValue(key) as StateValue.Integer).value
        return Music(text("melody"), text("bass"), text("drums"), whole("tempo"), text("scale"), whole("volume"))
    }
}
