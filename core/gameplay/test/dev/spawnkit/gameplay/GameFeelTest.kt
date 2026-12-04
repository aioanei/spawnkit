package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Bundle A (#134): sounds, screen effects, and health with damage, healing and a hearts display. */
class GameFeelTest : PlayHarness() {
    private fun health(vararg values: Pair<String, Any>) = ComponentDoc("gameplay:health", mapOf(*values))

    @Test
    fun soundAndEffectBlocksRoundTripAndDescribeThemselves() {
        val sound = Action.PlaySound(SoundEffect(SoundPreset.Coin, pitch = 2))
        val blocks =
            listOf(
                sound,
                Action.ShowEffect(ScreenEffect.Shake(4, 0.3)),
                Action.ShowEffect(ScreenEffect.Flash(0xFFFFFFFF, 0.2)),
                Action.ShowEffect(ScreenEffect.Burst(0xFFFFC107, 12)),
                Action.ShowEffect(ScreenEffect.Blink(1.0)),
                Action.TakeDamage(Target.Tagged("player"), 1),
                Action.Heal(Target.Self, 2),
            )
        val rule = Rule(Condition.HealthIs(Target.Self, Comparison.Equal, 0), actions = blocks)

        assertEquals(listOf(RuleItem.Blocks(rule)), RuleBlocks.decompile(RuleBlocks.compile(listOf(rule))))
        assertEquals(
            listOf(
                "Play the Coin sound, 2 higher",
                "Shake the camera (strength 4) for 0.3 seconds",
                "Flash the screen for 0.2 seconds",
                "Burst 12 pieces from this object",
                "Blink this object for 1 second",
                "Take 1 heart from player",
                "Give 2 hearts back to this object",
            ),
            blocks.map { RuleBlocks.describe(it) },
        )
        assertEquals("This object's hearts = 0", RuleBlocks.describe(rule.condition))
        assertEquals(
            "Play the Laser sound, 3 lower, 150% long, crunch 40, variation 7",
            RuleBlocks.describe(SoundEffect(SoundPreset.Laser, -3, 150, 40, 7)),
        )
    }

    @Test
    fun effectsOutsideTheBlockLimitsAreNotDecoded() {
        assertNull(ScreenEffect.decode("""{"effect":"burst","color":0,"count":2000000000}"""))
        assertNull(ScreenEffect.decode("""{"effect":"shake","strength":500,"seconds":1.0}"""))
        assertNull(ScreenEffect.decode("""{"effect":"flash","color":0,"seconds":1000000.0}"""))
        assertEquals(ScreenEffect.Burst(0, 50), ScreenEffect.decode(ScreenEffect.encode(ScreenEffect.Burst(0, 50))))
    }

    @Test
    fun soundsAndEffectsReachThePlayerWithoutChangingTheGame() {
        add(
            "Coin",
            0.0,
            0.0,
            rules =
                listOf(
                    Rule(
                        Condition.GameStarts,
                        actions =
                            listOf(
                                Action.PlaySound(SoundEffect(SoundPreset.Coin)),
                                Action.ShowEffect(ScreenEffect.Burst(0xFFFFC107, 8)),
                            ),
                    ),
                ),
        )
        val played = play()
        val before = played.world.entityCount
        played.tick()

        val requests = engine.takeRequests(played.world)
        assertEquals(listOf(SoundEffect(SoundPreset.Coin)), requests.sounds)
        assertEquals(ScreenEffect.Burst(0xFFFFC107, 8), requests.screen.single().effect)
        assertEquals(played.the("coin"), requests.screen.single().entity, "the burst starts at the object that asked")
        assertEquals(before, played.world.entityCount)
        assertTrue(engine.takeRequests(played.world).sounds.isEmpty(), "each request is delivered once")
    }

    @Test
    fun damageTakesHeartsOncePerSafeTimeAndHealingStopsAtTheMost() {
        add("Player", 0.0, 0.0, extra = listOf(health("max" to 3L, "current" to 3L, "safeSeconds" to 0.5, "knockback" to 0.0)))
        add(
            "Spikes",
            0.0,
            0.0,
            rules = listOf(Rule(Condition.Touching("player"), actions = listOf(Action.TakeDamage(Target.Tagged("player"), 1)))),
        )
        val played = play()

        fun hearts() = played.world.get(played.the("player"), engine.gameplay.health)!!

        played.tick()
        assertEquals(2L, hearts().current, "the first touch takes a heart")
        assertTrue(hearts().safe)
        played.tick(29)
        assertEquals(2L, hearts().current, "the player is safe for half a second while still touching")
        played.tick(2)
        assertEquals(1L, hearts().current, "after the safe time, touching hurts again")
        played.tick(31)
        assertEquals(0L, hearts().current)
        played.tick(31)
        assertEquals(0L, hearts().current, "hearts never go below 0")
    }

    @Test
    fun healingNeverPassesTheMostHearts() {
        add(
            "Player",
            0.0,
            0.0,
            extra = listOf(health("max" to 3L, "current" to 1L)),
            rules = listOf(Rule(Condition.Always, actions = listOf(Action.Heal(Target.Self, 1)))),
        )
        val played = play()
        played.tick()
        assertEquals(2L, played.world.get(played.the("player"), engine.gameplay.health)!!.current)
        played.tick(5)
        assertEquals(3L, played.world.get(played.the("player"), engine.gameplay.health)!!.current)
    }

    @Test
    fun hurtingAnObjectWithoutHealthDoesNothingAndKeepsTheRuleRunning() {
        add("Player", 0.0, 0.0)
        add(
            "Spikes",
            0.0,
            0.0,
            extra = listOf(ComponentDoc("gameplay:number")),
            rules =
                listOf(
                    Rule(
                        Condition.Always,
                        actions = listOf(Action.TakeDamage(Target.Tagged("player"), 1), Action.ChangeNumber(Target.Self, 1)),
                    ),
                ),
        )
        val played = play()
        played.tick(3)
        val spikes = played.the("spikes")
        assertNull(played.world.get(spikes, engine.programs.behavior)?.fault)
        assertEquals(3L, played.world.get(spikes, engine.gameplay.number)!!.value)
    }

    @Test
    fun aHitKnocksABodyUpAndBack() {
        ground()
        add(
            "Player",
            0.0,
            4.0,
            extra = listOf(body(), motion(0.0), health("knockback" to 8.0)),
            rules = listOf(Rule(Condition.GameStarts, actions = listOf(Action.SetSpeed(Direction.Right, 4.0)))),
        )
        add(
            "Bat",
            0.0,
            4.0,
            rules = listOf(Rule(Condition.EverySeconds(1), actions = listOf(Action.TakeDamage(Target.Tagged("player"), 1)))),
        )
        val played = play()
        played.tick(59)
        assertTrue(played.body("player").vx > 0.0)
        played.tick()
        val hit = played.body("player")
        assertTrue(hit.vx < 0.0, "pushed back against the way it was going, was ${hit.vx}")
        assertTrue(hit.vy < 0.0, "popped up, was ${hit.vy}")
    }

    @Test
    fun aHitSeenFromAboveKnocksBackWithoutSlidingUp() {
        add(
            "Player",
            0.0,
            0.0,
            extra = listOf(body("gravity" to 0.0), motion(0.0), health("knockback" to 8.0)),
            rules = listOf(Rule(Condition.Always, actions = listOf(Action.SetSpeed(Direction.Right, 4.0)))),
        )
        add(
            "Bat",
            0.0,
            0.0,
            rules = listOf(Rule(Condition.EverySeconds(1), actions = listOf(Action.TakeDamage(Target.Tagged("player"), 1)))),
        )
        val played = play()
        played.tick(60)
        val hit = played.body("player")
        assertTrue(hit.vx < 0.0, "pushed back against the way it was going, was ${hit.vx}")
        assertEquals(0.0, hit.vy, "no pop up without gravity")
    }

    @Test
    fun theHeartsDisplayIsAsWideAsTheHeartsLeft() {
        add("Player", 0.0, 0.0, extra = listOf(health("max" to 5L, "current" to 3L, "knockback" to 0.0)))
        add(
            "Hearts",
            0.0,
            -4.0,
            extra =
                listOf(
                    ComponentDoc("graphics:sprite", mapOf("width" to 1.0, "height" to 1.0, "repeat" to true)),
                    ComponentDoc("gameplay:hearts", mapOf("tag" to "player", "heartWidth" to 0.5)),
                ),
        )
        add(
            "Lava",
            0.0,
            0.0,
            rules = listOf(Rule(Condition.EverySeconds(2), actions = listOf(Action.TakeDamage(Target.Tagged("player"), 1)))),
        )
        val played = play()

        fun sprite() = played.world.get(played.the("hearts"), engine.graphics.sprite)!!

        played.tick()
        assertEquals(1.5, sprite().width)
        played.tick(119)
        assertEquals(1.0, sprite().width)
        played.tick(240)
        assertFalse(sprite().visible, "with no hearts left, nothing is shown")
    }

    @Test
    fun theSoundAndEffectLimitsAreExplained() {
        val sound = RuleBlockCatalog.action(dev.spawnkit.editing.Picked("PlaySound", mapOf("pitch" to 20L)))
        assertTrue((sound as BlockResult.Invalid).message.startsWith("Pitch:"), sound.message)
        val shake = RuleBlockCatalog.action(dev.spawnkit.editing.Picked("ShakeCamera", mapOf("strength" to 11L)))
        assertTrue((shake as BlockResult.Invalid).message.startsWith("Strength:"), shake.message)
        assertNull(SoundEffect.decode("Coin|0|100"))
        assertNull(ScreenEffect.decode("{\"effect\":\"spin\"}"))
    }
}
