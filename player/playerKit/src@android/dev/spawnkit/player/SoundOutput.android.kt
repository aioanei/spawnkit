package dev.spawnkit.player

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import dev.spawnkit.gameplay.Music
import dev.spawnkit.gameplay.SoundEffect

/** Plays sounds as static `AudioTrack`s; each track is released when it has played, or when too many are alive. */
actual fun platformSoundOutput(): SoundOutput = AndroidSound

private object AndroidSound : SoundOutput {
    private val alive = ArrayDeque<AudioTrack>()

    override fun play(sound: SoundEffect) {
        val samples = SoundBank.samples(sound)
        try {
            while (alive.size >= LIMIT) alive.removeFirst().release()
            val track =
                AudioTrack
                    .Builder()
                    .setAudioAttributes(
                        AudioAttributes
                            .Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    ).setAudioFormat(
                        AudioFormat
                            .Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SoundSynth.SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    ).setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.size * 2)
                    .build()
            track.write(samples, 0, samples.size)
            track.notificationMarkerPosition = samples.size
            track.setPlaybackPositionUpdateListener(
                object : AudioTrack.OnPlaybackPositionUpdateListener {
                    override fun onMarkerReached(finished: AudioTrack) {
                        if (alive.remove(finished)) finished.release()
                    }

                    override fun onPeriodicNotification(track: AudioTrack) = Unit
                },
            )
            alive.addLast(track)
            track.play()
        } catch (_: Exception) {
            // No sound on this device: the game plays the same without it.
        }
    }

    private var current: Music? = null
    private var musicTrack: AudioTrack? = null

    override fun music(music: Music?) {
        if (music == current) return
        current = music
        musicTrack?.let {
            runCatching {
                it.stop()
                it.release()
            }
        }
        musicTrack = null
        if (music == null || music.silent) return
        try {
            val samples = SoundBank.song(music)
            val track =
                AudioTrack
                    .Builder()
                    .setAudioAttributes(
                        AudioAttributes
                            .Builder()
                            .setUsage(AudioAttributes.USAGE_GAME)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    ).setAudioFormat(
                        AudioFormat
                            .Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SoundSynth.SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    ).setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(samples.size * 2)
                    .build()
            track.write(samples, 0, samples.size)
            track.setLoopPoints(0, samples.size, -1)
            track.play()
            musicTrack = track
        } catch (_: Exception) {
            // No music on this device: the game plays the same without it.
        }
    }

    private const val LIMIT = 12
}
