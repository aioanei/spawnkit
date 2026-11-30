package dev.spawnkit.gameplay

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.graphics.ViewMode
import dev.spawnkit.graphics.renderList
import kotlin.test.Test
import kotlin.test.assertEquals

class ViewsGameplayTest : PlayHarness() {
    @Test
    fun changingViewsDoesNotChangeTheSimulatedRun() {
        add("Hero", 0.0, 0.0, extra = listOf(body("gravity" to 0.0), ComponentDoc("gameplay:controls", mapOf("style" to "eight"))))
        add("Crate", 1.0, 0.0, extra = listOf(ComponentDoc("gameplay:solid", mapOf("pushable" to true))))
        add("Camera", 0.0, 0.0, extra = listOf(ComponentDoc("graphics:camera")))
        val hashes =
            listOf("flat", "depth", "isometric").map { mode ->
                val play = play().hold(StandardActions.RIGHT)
                val entity = play.the("camera")
                val camera = checkNotNull(play.world.get(entity, engine.graphics.camera))
                play.world.set(entity, engine.graphics.camera, camera.copy(view = mode))
                repeat(90) {
                    play.tick()
                    assertEquals(
                        ViewMode.entries.single { it.name.lowercase() == mode },
                        engine.graphics
                            .renderList(play.world)
                            .camera
                            ?.mode,
                    )
                }
                play.world.set(entity, engine.graphics.camera, camera)
                play.world.stateHash()
            }

        assertEquals(1, hashes.distinct().size)
    }
}
