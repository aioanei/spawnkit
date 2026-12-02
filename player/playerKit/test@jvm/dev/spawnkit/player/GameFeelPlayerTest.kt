package dev.spawnkit.player

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.Rule
import dev.spawnkit.gameplay.RuleBlocks
import dev.spawnkit.gameplay.ScreenEffect
import dev.spawnkit.gameplay.SoundEffect
import dev.spawnkit.gameplay.SoundPreset
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.gameplay.Target
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bundle A (#134) in players: the synthesizer, and sounds and screen effects reaching a play session. */
class GameFeelPlayerTest {
    private val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val scene =
        editor.project.scenes
            .first()
            .id

    private fun add(
        name: String,
        x: Double,
        rules: List<Rule> = emptyList(),
        extra: List<ComponentDoc> = emptyList(),
    ): String {
        val id =
            (
                editor.apply(
                    EditOperation.AddObject(
                        scene,
                        name,
                        components =
                            listOf(
                                ComponentDoc("graphics:transform", mapOf("x" to x, "y" to 0.0)),
                                ComponentDoc("graphics:shape", mapOf("width" to 1.0, "height" to 1.0)),
                                ComponentDoc("gameplay:tag", mapOf("tag" to name.lowercase())),
                            ) + extra,
                    ),
                ) as OperationResult.Applied
            ).createdIds.single()
        if (rules.isNotEmpty()) editor.apply(EditOperation.SetRules(scene, id, RuleBlocks.compile(rules)))
        return id
    }

    private fun PlaySession.tick(times: Int = 1) =
        repeat(times) {
            scene.world.submitInput(nextInput())
            scene.world.step()
            afterTick()
        }

    @Test
    fun everyPresetMakesAShortAudibleSoundThatRepeatsExactly() {
        for (preset in SoundPreset.entries) {
            val samples = SoundSynth.render(SoundEffect(preset))
            assertTrue(samples.size in 200..(SoundSynth.SAMPLE_RATE * SoundSynth.MAX_SECONDS).toInt(), "$preset: ${samples.size}")
            assertTrue(samples.maxOf { abs(it.toInt()) } > 5_000, "$preset is audible")
            assertContentEquals(samples, SoundSynth.render(SoundEffect(preset)), "$preset repeats")
        }
    }

    @Test
    fun settingsChangeTheSound() {
        val coin = SoundSynth.render(SoundEffect(SoundPreset.Coin))
        val longer = SoundSynth.render(SoundEffect(SoundPreset.Coin, length = 200))
        assertEquals(coin.size * 2.0, longer.size.toDouble(), 2.0)
        assertFalse(coin.contentEquals(SoundSynth.render(SoundEffect(SoundPreset.Coin, variation = 3))), "a variation differs")
        assertFalse(coin.contentEquals(SoundSynth.render(SoundEffect(SoundPreset.Coin, crunch = 80))), "crunch changes it")

        // A higher pitch crosses zero more often.
        fun crossings(samples: ShortArray) = samples.toList().zipWithNext().count { (a, b) -> (a < 0) != (b < 0) }
        val low = crossings(SoundSynth.render(SoundEffect(SoundPreset.Laser, pitch = -12)))
        val high = crossings(SoundSynth.render(SoundEffect(SoundPreset.Laser, pitch = 12)))
        assertTrue(high > low * 3, "an octave up each way: $low and $high")
    }

    @Test
    fun aWavFileHasAStandardHeader() {
        val wav = wavFile(shortArrayOf(1, -1, 300))
        assertEquals("RIFF", wav.copyOfRange(0, 4).decodeToString())
        assertEquals("WAVE", wav.copyOfRange(8, 12).decodeToString())
        assertEquals(44 + 6, wav.size)
        assertEquals(300, (wav[48].toInt() and 0xFF) or (wav[49].toInt() shl 8))
    }

    @Test
    fun soundsAndABurstReachTheSessionEvenFromACollectedCoin() {
        add(
            "Coin",
            3.0,
            listOf(
                Rule(
                    Condition.GameStarts,
                    actions =
                        listOf(
                            Action.PlaySound(SoundEffect(SoundPreset.Coin)),
                            Action.ShowEffect(ScreenEffect.Burst(0xFFFFC107, 10)),
                            Action.RemoveSelf,
                        ),
                ),
            ),
        )
        val session = engine.playSession(editor.project, scene)
        session.tick()

        assertEquals(listOf(SoundEffect(SoundPreset.Coin)), session.effects.takeSounds())
        assertEquals(emptyList(), session.effects.takeSounds())
        val pieces = session.effects.particles
        assertEquals(10, pieces.size)
        assertTrue(pieces.all { abs(it.x - 3.0) < 0.2 }, "the pieces start where the coin was")
        session.tick(60)
        assertTrue(session.effects.particles.isEmpty(), "the pieces fade out")
    }

    @Test
    fun shakeAndFlashFadeAndAHitPlayerBlinks() {
        add(
            "Player",
            0.0,
            extra = listOf(ComponentDoc("gameplay:health", mapOf("knockback" to 0.0))),
        )
        add(
            "Spikes",
            0.0,
            listOf(
                Rule(
                    Condition.GameStarts,
                    actions =
                        listOf(
                            Action.TakeDamage(Target.Tagged("player"), 1),
                            Action.ShowEffect(ScreenEffect.Shake(10, 0.5)),
                            Action.ShowEffect(ScreenEffect.Flash(0xFFFFFFFF, 0.5)),
                        ),
                ),
            ),
        )
        val session = engine.playSession(editor.project, scene)
        session.tick()
        val (dx, dy) = session.effects.cameraOffset()
        assertTrue(abs(dx) + abs(dy) > 0.0)
        assertNotNull(session.effects.flash())
        val player = engine.gameplay.tagged(session.scene.world, "player").single()
        val blinked =
            (1..8).count {
                session.tick()
                player in session.effects.hidden(session.scene.world)
            }
        assertEquals(4, blinked, "a hit player is hidden half the time while safe")
        session.tick(60)
        assertEquals(0.0 to 0.0, session.effects.cameraOffset())
        assertNull(session.effects.flash())
        assertTrue(session.effects.hidden(session.scene.world).isEmpty())
    }
}
