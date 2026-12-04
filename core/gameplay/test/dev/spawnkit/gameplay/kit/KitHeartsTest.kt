package dev.spawnkit.gameplay.kit

import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.buildSceneWorld
import dev.spawnkit.gameplay.Action
import dev.spawnkit.gameplay.Condition
import dev.spawnkit.gameplay.RuleBlocks
import dev.spawnkit.gameplay.RuleItem
import dev.spawnkit.gameplay.ScreenEffect
import dev.spawnkit.gameplay.SoundEffect
import dev.spawnkit.gameplay.SoundPreset
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.gameplay.Target
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The kit with game feel (#134): sounds and sparkles on pieces, and the Hearts piece. */
class KitHeartsTest {
    private val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val scene =
        editor.project.scenes
            .first()
            .id

    private fun put(
        piece: String,
        x: Double = 0.0,
        y: Double = 0.0,
    ) = assertIs<OperationResult.Applied>(
        editor.apply(
            engine.operations.build(
                "add_kit_piece",
                mapOf("scene" to scene, "piece" to piece, "x" to x, "y" to y),
                editor.catalogContext(),
            ),
        ),
    )

    private fun named(name: String): ObjectDoc =
        editor.project
            .scene(scene)!!
            .objects
            .single { it.name == name }

    private fun actions(name: String): List<Action> =
        RuleBlocks.decompile(named(name).rules).flatMap { (it as RuleItem.Blocks).rule.actions }

    @Test
    fun aCoinPlaysItsSoundAndSparklesAsItGoes() {
        put("coin")
        val actions = actions("Coin")
        assertTrue(Action.PlaySound(SoundEffect(SoundPreset.Coin)) in actions)
        assertTrue(actions.any { it is Action.ShowEffect && it.effect is ScreenEffect.Burst })
        assertEquals(Action.RemoveSelf, actions.last())
    }

    @Test
    fun withoutHeartsSpikesStillStartTheSceneOverWithAHitSound() {
        put("hero-side")
        put("spikes", 0.0, 2.0)
        assertEquals(listOf(Action.PlaySound(SoundEffect(SoundPreset.Hit)), Action.GoToScene(scene)), actions("Spikes"))
    }

    @Test
    fun heartsGiveThePlayerHealthAndTurnHazardsIntoHits() {
        put("hero-side")
        put("spikes", 3.0, 2.0)
        put("slime", -3.0, 0.0)
        put("hearts")

        assertNotNull(named("Side-view hero").component("gameplay:health"))
        assertNotNull(named("Hearts").component("gameplay:hearts"))
        assertEquals(named("Camera").id, named("Hearts").parent, "the hearts stay on screen with the camera")
        assertEquals(listOf(Action.TakeDamage(Target.Tagged("player"), 1)), actions("Spikes"))
        assertEquals(listOf(Action.TakeDamage(Target.Tagged("player"), 1)), actions("Slime"))
        val hero = RuleBlocks.decompile(named("Side-view hero").rules).map { (it as RuleItem.Blocks).rule.condition }
        assertTrue(Condition.WasHurt in hero && hero.any { it is Condition.HealthIs }, "$hero")

        // Pieces added afterwards hurt too, and a heart heals.
        put("water", 6.0, 2.0)
        assertEquals(listOf(Action.TakeDamage(Target.Tagged("player"), 1)), actions("Water"))
        put("heart", 1.0, -2.0)
        assertEquals(Action.Heal(Target.Tagged("player"), 1), actions("Heart").first())
    }

    @Test
    fun oneUndoTakesTheHeartsBack() {
        put("hero-side")
        put("spikes", 3.0, 2.0)
        put("hearts")
        editor.undo()
        assertNull(named("Side-view hero").component("gameplay:health"))
        assertEquals(listOf(Action.PlaySound(SoundEffect(SoundPreset.Hit)), Action.GoToScene(scene)), actions("Spikes"))
    }

    @Test
    fun aHeroAddedAfterTheHeartsGetsThem() {
        put("hearts")
        put("hero-top")
        assertNotNull(named("Top-down hero").component("gameplay:health"))
    }

    @Test
    fun hazardsAndHeartsPlacedBeforeTheHeroSwitchWhenTheHeroArrives() {
        put("spikes", 3.0, 2.0)
        put("heart", 1.0, -2.0)
        put("hearts")
        assertEquals(listOf(Action.PlaySound(SoundEffect(SoundPreset.Hit)), Action.GoToScene(scene)), actions("Spikes"), "no player yet")

        put("hero-side")

        assertEquals(listOf(Action.TakeDamage(Target.Tagged("player"), 1)), actions("Spikes"))
        assertEquals(Action.Heal(Target.Tagged("player"), 1), actions("Heart").first())
        assertTrue(actions("Heart").none { it is Action.ChangeNumber || it is Action.ShowNumber }, "${actions("Heart")}")
        assertTrue(
            editor.project
                .scene(scene)!!
                .objects
                .none { it.name == "Lives" },
            "the Lives label goes with nothing using it",
        )
    }

    @Test
    fun heartPickupsPlacedBeforeTheHeartsGiveAHeartBack() {
        put("hero-side")
        put("heart", 1.0, -2.0)
        assertNotNull(
            editor.project
                .scene(scene)!!
                .objects
                .firstOrNull { it.name == "Lives" },
            "a heart first adds to Lives",
        )

        put("hearts")

        assertEquals(Action.Heal(Target.Tagged("player"), 1), actions("Heart").first())
        assertTrue(
            editor.project
                .scene(scene)!!
                .objects
                .none { it.name == "Lives" },
        )
    }

    @Test
    fun spikesTakeAHeartAtATimeAndTheLastOneStartsTheSceneOver() {
        put("hero-side", 0.0, 0.0)
        put("grass-ground", 0.0, 1.0)
        put("spikes", 0.0, 0.0)
        put("hearts")
        val play = buildSceneWorld(engine.runtime, engine.playProject(editor.project), scene, engine.programs)
        val hero = engine.gameplay.tagged(play.world, "player").single()
        val display = play.entity(named("Hearts").id)!!
        var restarted: String? = null
        var hits = 0
        repeat(600) {
            play.world.step()
            val requests = engine.takeRequests(play.world)
            hits += requests.sounds.count { it.preset == SoundPreset.Hit }
            restarted = restarted ?: requests.scene
            if (restarted != null) return@repeat
        }
        assertEquals(scene, restarted, "with no hearts left the scene starts over")
        assertEquals(0L, play.world.get(hero, engine.gameplay.health)!!.current)
        assertEquals(3, hits, "one hit sound per heart, not one per moment of touching")
        assertTrue(!play.world.get(display, engine.graphics.sprite)!!.visible)
    }
}
