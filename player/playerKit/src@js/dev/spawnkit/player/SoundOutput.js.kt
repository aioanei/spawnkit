package dev.spawnkit.player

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
}
