package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.SceneWorld
import dev.spawnkit.editing.buildSceneWorld
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** Requests of objects that ask and remove themselves in the same moment still reach the player (#134). */
class RequestWatchTest {
    private val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val scene =
        editor.project.scenes
            .first()
            .id
    private val coinSound = SoundEffect(SoundPreset.Coin)
    private val hitSound = SoundEffect(SoundPreset.Hit)

    private fun add(
        tag: String,
        template: Boolean = false,
        vararg rules: Rule,
    ) {
        val components =
            listOfNotNull(
                ComponentDoc("graphics:transform", mapOf("x" to 0.0, "y" to 0.0)),
                ComponentDoc("graphics:shape", mapOf("width" to 1.0, "height" to 1.0)),
                ComponentDoc("gameplay:tag", mapOf("tag" to tag)),
                if (template) ComponentDoc("gameplay:template") else null,
            )
        val id =
            assertIs<OperationResult.Applied>(
                editor.apply(EditOperation.AddObject(scene, tag, components = components)),
            ).createdIds.single()
        editor.apply(EditOperation.SetRules(scene, id, RuleBlocks.compile(rules.toList())))
    }

    private fun play(): SceneWorld = buildSceneWorld(engine.runtime, engine.playProject(editor.project), scene, engine.programs)

    private fun soundAndGo(
        sound: SoundEffect,
        `when`: Condition = Condition.GameStarts,
    ) = Rule(`when`, actions = listOf(Action.PlaySound(sound), Action.RemoveSelf))

    @Test
    fun anObjectThatPlaysASoundAndGoesIsHeardWhenTheWorldIsWatched() {
        add("coin", rules = arrayOf(soundAndGo(coinSound)))
        val played = play()
        val watch = RequestWatch()
        engine.takeRequests(played.world, watch)

        played.world.step()

        assertTrue(engine.gameplay.tagged(played.world, "coin").isEmpty(), "the coin removed itself")
        assertEquals(listOf(coinSound), engine.takeRequests(played.world, watch).sounds)
        assertTrue(engine.takeRequests(played.world, watch).sounds.isEmpty(), "each request is delivered once")
    }

    @Test
    fun aCopyThatPlaysASoundAndGoesInItsFirstMomentIsHeard() {
        add("gun", rules = arrayOf(Rule(Condition.GameStarts, actions = listOf(Action.Spawn("bullet", SpawnPlace.Self)))))
        add("bullet", template = true, rules = arrayOf(soundAndGo(hitSound, Condition.Always)))
        val played = play()
        val watch = RequestWatch()
        engine.takeRequests(played.world, watch)
        val heard = mutableListOf<SoundEffect>()

        repeat(3) {
            played.world.step()
            engine.handleRequests(played.world, editor.project, scene, sound = { heard += it }, watch = watch)
        }

        assertEquals(listOf(hitSound), heard)
        assertTrue(engine.gameplay.tagged(played.world, "bullet").isEmpty(), "the bullet removed itself")
    }

    @Test
    fun twoWorldsOfOneEngineKeepTheirOwnWatches() {
        add("coin", rules = arrayOf(soundAndGo(coinSound)))
        val first = play()
        val second = play()
        val firstWatch = RequestWatch()
        val secondWatch = RequestWatch()
        engine.takeRequests(first.world, firstWatch)
        engine.takeRequests(second.world, secondWatch)

        first.world.step()
        second.world.step()
        // Asking about the second world in between must not make the first forget its coin (the builder's Play and
        // the assistant's rule trace share one engine).
        val secondSounds = engine.takeRequests(second.world, secondWatch).sounds

        assertEquals(listOf(coinSound), engine.takeRequests(first.world, firstWatch).sounds)
        assertEquals(listOf(coinSound), secondSounds)
    }
}
