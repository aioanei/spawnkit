package dev.spawnkit.ai

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.SceneDoc
import dev.spawnkit.editing.StagedChanges
import dev.spawnkit.gameplay.StandardEngine
import dev.spawnkit.presets.GamePresets
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * check_game names what a phone held upright would not show (C13c). A live whole game put its rocket and portal at
 * x = ±6.5, off a phone's screen; the presets keep everything within about ±4.5.
 */
class PhoneLayoutCheckTest {
    private val engine = StandardEngine()

    private fun toolbox(project: Project): AgentToolbox {
        val editor = Editor(engine.runtime, programs = engine.programs)
        editor.load(project)
        return AgentToolbox(engine, StagedChanges(editor), project.scenes.first().id)
    }

    private fun check(project: Project): String =
        toolbox(project).call(AgentToolbox.CHECK, Json.parseToJsonElement("""{"scene":"all"}""").jsonObject).text

    private fun placed(
        id: String,
        name: String,
        x: Double,
        y: Double,
        vararg extra: ComponentDoc,
        parent: String? = null,
    ) = ObjectDoc(
        id,
        name,
        parent,
        listOf(ComponentDoc("graphics:transform", mapOf("x" to x, "y" to y)), ComponentDoc("graphics:shape")) + extra,
    )

    private fun level(vararg objects: ObjectDoc) = Project("Space", listOf(SceneDoc("scene-1", "Level 1", objects.toList())), nextId = 50)

    /**
     * Only check_game's phone lines: its full report also searches every level for a way to finish (#9), which
     * `PresetReachabilityTest` covers, and on Kotlin/JS and Wasm that search passes the runner's limit for one test.
     */
    @Test
    fun everyPresetFitsAPhone() {
        for (preset in GamePresets.all) {
            val project = preset.project()
            val toolbox = toolbox(project)
            for (scene in project.scenes) {
                val lines = toolbox.phoneLayout(scene)
                assertEquals("", lines, "${preset.name} / ${scene.name}: $lines")
            }
        }
    }

    @Test
    fun checkGameReportsThePhoneLines() {
        val project = level(placed("obj-1", "Rocket", -6.5, 0.0))
        val lines = toolbox(project).phoneLayout(project.scenes.single())
        assertTrue(lines.isNotEmpty() && lines in check(project), check(project))
    }

    @Test
    fun textTooWideForAPhoneIsNamed() {
        fun text(
            id: String,
            name: String,
            line: String,
            size: Double,
        ) = ObjectDoc(
            id,
            name,
            components =
                listOf(
                    ComponentDoc("graphics:transform", mapOf("x" to 0.0, "y" to 0.0)),
                    ComponentDoc("graphics:text", mapOf("text" to line, "size" to size)),
                ),
        )
        val report =
            check(
                level(
                    text("obj-1", "Headline", "Welcome to the jungle!", 1.2),
                    text("obj-2", "Hint", "Tap to jump", 0.6),
                ),
            )
        assertTrue("Too wide for a phone: Headline (about 10.6 units)." in report, report)
        assertTrue("split it across separate Text objects" in report, report)
        assertFalse("Hint (" in report, report)
    }

    @Test
    fun objectsOutsideAPhoneAreNamedWithWhereTheyAre() {
        val report =
            check(
                level(
                    placed("obj-1", "Background", 0.0, 0.0),
                    placed("obj-2", "Rocket", -6.5, 0.0),
                    placed("obj-3", "Portal", 6.5, 3.0),
                    placed("obj-4", "Star", 3.5, -1.0),
                ),
            )
        assertTrue("Off screen on a phone: Rocket (at -6.5, 0), Portal (at 6.5, 3)." in report, report)
        assertFalse("Star (" in report || "Background (" in report, report)
    }

    @Test
    fun templatesHiddenSpawnersChildrenAndCamerasAreConsidered() {
        val template = ComponentDoc("gameplay:template")
        val spawner = ObjectDoc("obj-5", "Spawner", components = listOf(ComponentDoc("graphics:transform", mapOf("x" to 0.0, "y" to -6.0))))
        val report =
            check(
                level(
                    placed("obj-1", "Asteroid", 0.0, -6.0, template),
                    spawner,
                    placed("obj-2", "Ship", 3.0, 0.0),
                    placed("obj-3", "Wing", 2.0, 0.0, parent = "obj-2"),
                ),
            )
        assertTrue("Off screen on a phone: Wing (at 5, 0)." in report, "a child is placed from its parent: $report")

        val followed =
            check(
                level(
                    placed("obj-1", "Camera", 0.0, 0.0, ComponentDoc("graphics:camera")),
                    placed("obj-2", "Flag", 24.0, 0.0),
                ),
            )
        assertFalse("Off screen" in followed, "a scene with a camera decides what is shown: $followed")
    }
}
