package dev.spawnkit.player

import dev.spawnkit.gameplay.ScreenEffect
import dev.spawnkit.gameplay.ScreenRequest
import dev.spawnkit.gameplay.SoundEffect
import dev.spawnkit.runtime.EntityHandle
import dev.spawnkit.runtime.World
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** One flying piece of a burst, in world units. */
data class Particle(
    /** Across. */
    val x: Double,
    /** Down. */
    val y: Double,
    /** Speed across, per second. */
    val vx: Double,
    /** Speed down, per second. */
    val vy: Double,
    /** ARGB colour. */
    val color: Long,
    /** Moments left. */
    val life: Int,
)

/**
 * What a play session shows and plays on top of the game (#134): sounds waiting to be played, a camera shake, a
 * screen flash, burst pieces and blinking objects. None of it is game state, so a game plays the same without it; it is
 * advanced once per tick, so it keeps time with the game.
 */
class PlayEffects(
    /** Objects that blink by themselves in [world], such as an object that is safe after a hit. */
    private val blinking: (World) -> Collection<EntityHandle> = { emptyList() },
) {
    private val sounds = ArrayDeque<SoundEffect>()
    private val blinks = HashMap<EntityHandle, Int>()
    private val pieces = ArrayList<Particle>()
    private var tick = 0L
    private var shakeStrength = 0L
    private var shakeLeft = 0
    private var shakeTotal = 0
    private var flashColor = 0L
    private var flashLeft = 0
    private var flashTotal = 0

    /** Burst pieces in flight. */
    val particles: List<Particle> get() = pieces

    /** Queues [sound] to be played; a game that asks for many sounds at once plays the first few. */
    fun sound(sound: SoundEffect) {
        if (sounds.size < MAX_QUEUED) sounds.addLast(sound)
    }

    /** Sounds asked for since the last call, oldest first. */
    fun takeSounds(): List<SoundEffect> = sounds.toList().also { sounds.clear() }

    /** Starts [request]'s effect; a burst starts at [at], the world position of the object that asked. */
    fun show(
        request: ScreenRequest,
        at: Pair<Double, Double>?,
    ) {
        when (val effect = request.effect) {
            is ScreenEffect.Shake -> {
                shakeStrength = effect.strength
                shakeTotal = ticks(effect.seconds)
                shakeLeft = shakeTotal
            }

            is ScreenEffect.Flash -> {
                flashColor = effect.color
                flashTotal = ticks(effect.seconds)
                flashLeft = flashTotal
            }

            is ScreenEffect.Burst -> {
                val (x, y) = at ?: return
                val count = effect.count.toInt()
                repeat(count) { i ->
                    // Evenly around a circle, with a little wobble that repeats for the same moment of the same game.
                    val angle = 2 * PI * (i + 0.5 * wobble(i)) / count
                    val speed = BURST_SPEED * (0.7 + 0.3 * wobble(i + count))
                    if (pieces.size < MAX_PIECES) {
                        pieces += Particle(x, y, cos(angle) * speed, sin(angle) * speed - BURST_LIFT, effect.color, BURST_TICKS)
                    }
                }
            }

            is ScreenEffect.Blink -> {
                blinks[request.entity] = ticks(effect.seconds)
            }
        }
    }

    /** Moves everything on by one tick. */
    fun advance() {
        tick++
        if (shakeLeft > 0) shakeLeft--
        if (flashLeft > 0) flashLeft--
        blinks.entries.removeAll { it.setValue(it.value - 1) <= 1 }
        if (pieces.isNotEmpty()) {
            val moved =
                pieces.mapNotNull {
                    if (it.life <= 1) {
                        null
                    } else {
                        it.copy(
                            x = it.x + it.vx / TICKS,
                            y = it.y + it.vy / TICKS,
                            vy = it.vy + GRAVITY / TICKS,
                            life = it.life - 1,
                        )
                    }
                }
            pieces.clear()
            pieces += moved
        }
    }

    /** Forgets the shake, flash, bursts and blinks, for example when the game goes to another scene. */
    fun clearVisuals() {
        shakeLeft = 0
        flashLeft = 0
        blinks.clear()
        pieces.clear()
    }

    /** How far the camera is moved by a shake this moment, in world units. */
    fun cameraOffset(): Pair<Double, Double> {
        if (shakeLeft <= 0 || shakeTotal <= 0) return 0.0 to 0.0
        val reach = shakeStrength / 10.0 * shakeLeft / shakeTotal
        return reach * wobble(tick.toInt()) to reach * wobble(tick.toInt() + 7)
    }

    /** The flash colour and how strongly it covers the screen (0 to 1), or `null` when nothing flashes. */
    fun flash(): Pair<Long, Float>? =
        if (flashLeft > 0 && flashTotal > 0) flashColor to (FLASH_ALPHA * flashLeft / flashTotal).toFloat() else null

    /** Objects that are in the off part of their blink this moment. */
    fun hidden(world: World): Set<EntityHandle> {
        val off = (tick / BLINK_TICKS) % 2 == 1L
        if (!off) return emptySet()
        return (blinks.keys + blinking(world)).toSet()
    }

    /** A value from -1 to 1 that depends only on [seed], for shakes and bursts. */
    private fun wobble(seed: Int): Double {
        var x = (seed.toLong() + tick * 31) * 0x9E3779B97F4A7C15uL.toLong()
        x = x xor (x ushr 29)
        x *= 0xBF58476D1CE4E5B9uL.toLong()
        x = x xor (x ushr 32)
        return ((x ushr 11).toDouble() / (1L shl 53).toDouble()) * 2 - 1
    }

    private fun ticks(seconds: Double) = (seconds * TICKS).toInt().coerceAtLeast(1)

    private companion object {
        const val TICKS = 60.0
        const val MAX_QUEUED = 8
        const val MAX_PIECES = 400
        const val BURST_SPEED = 5.0
        const val BURST_LIFT = 2.0
        const val BURST_TICKS = 36
        const val GRAVITY = 18.0
        const val FLASH_ALPHA = 0.7
        const val BLINK_TICKS = 4L
    }
}
