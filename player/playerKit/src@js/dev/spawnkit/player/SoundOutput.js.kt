package dev.spawnkit.player

import dev.spawnkit.gameplay.Music
import dev.spawnkit.gameplay.SoundEffect
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi

/** Plays sounds as WAV data in `Audio` elements; a browser that blocks sound simply stays silent. */
actual fun platformSoundOutput(): SoundOutput = WebSound

private object WebSound : SoundOutput {
    private val files = HashMap<SoundEffect, String>()

    @OptIn(ExperimentalEncodingApi::class)
    override fun play(sound: SoundEffect) {
        val uri = files.getOrPut(sound) { "data:audio/wav;base64," + Base64.encode(wavFile(SoundBank.samples(sound))) }
        js("(function (u) { try { var p = new Audio(u).play(); if (p && p.catch) p.catch(function () {}); } catch (e) {} })")(uri)
    }

    private var current: Music? = null
    private var playing: dynamic = null
    private var calls = 0

    @OptIn(ExperimentalEncodingApi::class)
    override fun music(music: Music?) {
        if (music == current) {
            // A browser blocks sound until the visitor interacts with the page: try again about once a second.
            if (playing != null && ++calls % 60 == 0 && playing.paused == true) {
                js("(function (a) { try { var p = a.play(); if (p && p.catch) p.catch(function () {}); } catch (e) {} })")(playing)
            }
            return
        }
        current = music
        try {
            playing?.pause()
        } catch (_: Throwable) {
        }
        playing = null
        if (music == null || music.silent) return
        val uri = "data:audio/wav;base64," + Base64.encode(wavFile(SoundBank.song(music)))
        playing =
            js(
                "(function (u) { try { var a = new Audio(u); a.loop = true; var p = a.play(); " +
                    "if (p && p.catch) p.catch(function () {}); return a; } catch (e) { return null; } })",
            )(uri)
    }
}
