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
        playUri(files.getOrPut(sound) { "data:audio/wav;base64," + Base64.encode(wavFile(SoundBank.samples(sound))) })
    }

    private var current: Music? = null

    @OptIn(ExperimentalEncodingApi::class)
    override fun music(music: Music?) {
        if (music == current) return
        current = music
        stopMusic()
        if (music == null || music.silent) return
        loopUri("data:audio/wav;base64," + Base64.encode(wavFile(SoundBank.song(music))))
    }
}

// One looping `Audio` element at a time, kept on the page's global object (#147).
private fun loopUri(uri: String): Unit =
    js(
        "{ try { var a = new Audio(uri); a.loop = true; globalThis.__spawnkitMusic = a; " +
            "var p = a.play(); if (p && p.catch) p.catch(function () {}); } catch (e) {} }",
    )

private fun stopMusic(): Unit = js("{ try { if (globalThis.__spawnkitMusic) { globalThis.__spawnkitMusic.pause(); } } catch (e) {} }")

private fun playUri(uri: String): Unit =
    js("{ try { var p = new Audio(uri).play(); if (p && p.catch) p.catch(function () {}); } catch (e) {} }")
