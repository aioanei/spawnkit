package dev.spawnkit.player

import dev.spawnkit.gameplay.Music
import dev.spawnkit.gameplay.SoundEffect
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.get
import kotlinx.cinterop.set
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioFormat
import platform.AVFAudio.AVAudioPCMBuffer
import platform.AVFAudio.AVAudioPlayerNode
import platform.AVFAudio.AVAudioPlayerNodeBufferLoops
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryAmbient

/** Plays sounds through `AVAudioEngine` with a few player nodes, so sounds overlap; without audio it stays silent. */
actual fun platformSoundOutput(): SoundOutput = IosSound

@OptIn(ExperimentalForeignApi::class)
private object IosSound : SoundOutput {
    private val engine = AVAudioEngine()
    private val format = AVAudioFormat(standardFormatWithSampleRate = SoundSynth.SAMPLE_RATE.toDouble(), channels = 1u)
    private val players = List(VOICES) { AVAudioPlayerNode() }
    private val musicPlayer = AVAudioPlayerNode()
    private var current: Music? = null

    // 0: not started yet, 1: running, -1: no sound on this device.
    private var state = 0
    private var next = 0

    private fun ready(): Boolean {
        if (state == 0) {
            state =
                try {
                    // Ambient: game sounds mix with other audio and follow the silent switch.
                    AVAudioSession.sharedInstance().setCategory(AVAudioSessionCategoryAmbient, null)
                    (players + musicPlayer).forEach {
                        engine.attachNode(it)
                        engine.connect(it, engine.mainMixerNode, format)
                    }
                    if (engine.startAndReturnError(null)) 1 else -1
                } catch (_: Throwable) {
                    -1
                }
        }
        // iOS stops the engine on interruptions (a call, Siri) and route changes, and playing a node of a stopped engine
        // raises an exception Kotlin cannot catch: start it again first, or skip this sound.
        return state == 1 && (engine.isRunning() || engine.startAndReturnError(null))
    }

    override fun play(sound: SoundEffect) {
        if (!ready()) return
        val samples = SoundBank.samples(sound)
        val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = samples.size.toUInt())
        buffer.frameLength = samples.size.toUInt()
        val channel = buffer.floatChannelData?.get(0) ?: return
        for (i in samples.indices) channel[i] = samples[i] / 32_768f
        val player = players[next]
        next = (next + 1) % VOICES
        player.scheduleBuffer(buffer, completionHandler = null)
        if (!player.isPlaying()) player.play()
    }

    override fun music(music: Music?) {
        // Called every frame: the same song that is still playing is left alone. After an interruption stopped the
        // engine (a call, Siri), the player is no longer playing, so the song is scheduled again.
        val quiet = music == null || music.silent
        if (music == current && (quiet || musicPlayer.isPlaying())) return
        if (!ready()) return
        musicPlayer.stop()
        current = music
        if (music == null || quiet) return
        val samples = SoundBank.song(music)
        val buffer = AVAudioPCMBuffer(pCMFormat = format, frameCapacity = samples.size.toUInt())
        buffer.frameLength = samples.size.toUInt()
        val channel = buffer.floatChannelData?.get(0) ?: return
        for (i in samples.indices) channel[i] = samples[i] / 32_768f
        musicPlayer.scheduleBuffer(buffer, atTime = null, options = AVAudioPlayerNodeBufferLoops, completionHandler = null)
        musicPlayer.play()
    }

    private const val VOICES = 4
}
