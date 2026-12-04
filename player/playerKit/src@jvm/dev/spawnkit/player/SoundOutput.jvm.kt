package dev.spawnkit.player

import dev.spawnkit.gameplay.Music
import dev.spawnkit.gameplay.SoundEffect
import java.util.concurrent.Executors
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.Clip
import javax.sound.sampled.LineEvent
import javax.sound.sampled.LineUnavailableException

/**
 * Plays sounds through Java Sound on a background thread; a computer without a sound device stays silent. The system
 * property `spawnkit.sound=off` silences it, for example in tests.
 */
actual fun platformSoundOutput(): SoundOutput = DesktopSound

private object DesktopSound : SoundOutput {
    private val worker =
        Executors.newSingleThreadExecutor { task -> Thread(task, "spawnkit-sound").apply { isDaemon = true } }

    @Volatile
    private var unavailable = System.getProperty("spawnkit.sound") == "off"

    // Busy lines fail now and then (overlapping sounds without a software mixer): only a run of failures means no sound.
    private var failures = 0

    override fun play(sound: SoundEffect) {
        if (unavailable) return
        val samples = SoundBank.samples(sound)
        worker.execute {
            try {
                val bytes = ByteArray(samples.size * 2)
                samples.forEachIndexed { i, sample ->
                    bytes[2 * i] = sample.toInt().toByte()
                    bytes[2 * i + 1] = (sample.toInt() shr 8).toByte()
                }
                val clip = AudioSystem.getClip()
                try {
                    clip.addLineListener { if (it.type == LineEvent.Type.STOP) clip.close() }
                    clip.open(AudioFormat(SoundSynth.SAMPLE_RATE.toFloat(), 16, 1, true, false), bytes, 0, bytes.size)
                    clip.start()
                } catch (busy: LineUnavailableException) {
                    clip.close()
                    throw busy
                }
                failures = 0
            } catch (_: LineUnavailableException) {
                // Skip just this sound. While music holds a line, a busy line says nothing about the computer.
                if (musicClip == null && ++failures >= MAX_FAILURES) unavailable = true
            } catch (_: Exception) {
                unavailable = true
            } catch (_: LinkageError) {
                unavailable = true
            }
        }
    }

    @Volatile
    private var current: Music? = null

    // When the music last failed to open, in milliseconds; a busy line is tried again a few seconds later.
    @Volatile
    private var musicFailedAt = 0L

    // Touched only on the worker.
    private var musicClip: Clip? = null

    override fun music(music: Music?) {
        if (music == current) return
        if (unavailable || System.currentTimeMillis() - musicFailedAt < MUSIC_RETRY_MILLIS) return
        current = music
        worker.execute {
            musicClip?.close()
            musicClip = null
            if (music == null || music.silent) return@execute
            try {
                val samples = SoundBank.song(music)
                val bytes = ByteArray(samples.size * 2)
                samples.forEachIndexed { i, sample ->
                    bytes[2 * i] = sample.toInt().toByte()
                    bytes[2 * i + 1] = (sample.toInt() shr 8).toByte()
                }
                val clip = AudioSystem.getClip()
                clip.open(AudioFormat(SoundSynth.SAMPLE_RATE.toFloat(), 16, 1, true, false), bytes, 0, bytes.size)
                clip.loop(Clip.LOOP_CONTINUOUSLY)
                musicClip = clip
            } catch (_: LineUnavailableException) {
                // Busy: forget the song, so a later frame tries again.
                musicFailedAt = System.currentTimeMillis()
                current = null
            } catch (_: Exception) {
                // No music on this computer: the game plays the same without it.
            } catch (_: LinkageError) {
            }
        }
    }

    private const val MAX_FAILURES = 20
    private const val MUSIC_RETRY_MILLIS = 3_000L
}
