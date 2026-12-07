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

    private fun check(project: Project): String {
        val editor = Editor(engine.runtime, programs = engine.programs)
        editor.load(project)
        val toolbox = AgentToolbox(engine, StagedChanges(editor), project.scenes.first().id)
        return toolbox.call(AgentToolbox.CHECK, Json.parseToJsonElement("""{"scene":"all"}""").jsonObject).text
    }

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
     * The presets in groups, one test each: check_game also searches every level for a way to finish (#9), and on
     * Kotlin/JS the whole catalogue would pass the test runner's time limit for one test.
     */
    private val groups =
        mapOf(
            "starters" to listOf("coin-dash", "tap-targets", "maze-run", "aura-farmer", "npc-dodge", "forest-quest"),
            "complete" to listOf("pixel-peaks", "toaster-tycoon", "sky-hopper", "star-defender"),
            "haunted-manor" to listOf("haunted-manor"),
            "gem-mine" to listOf("gem-mine"),
            "village-errands" to listOf("village-errands"),
            "slime-stampede" to listOf("slime-stampede"),
        )

    private fun fitsAPhone(group: String) {
        for (id in groups.getValue(group)) {
            val preset = GamePresets.all.single { it.id == id }
            val report = check(preset.project())
            assertFalse("Off screen" in report || "Too wide" in report, "${preset.name}: $report")
        }
    }

    @Test
    fun everyPresetIsInAGroup() {
        assertEquals(GamePresets.all.map { it.id }.sorted(), groups.values.flatten().sorted())
    }

    @Test
    fun theStarterPresetsFitAPhone() = fitsAPhone("starters")

    @Test
    fun theFirstCompleteGamesFitAPhone() = fitsAPhone("complete")

    @Test
    fun hauntedManorFitsAPhone() = fitsAPhone("haunted-manor")

    @Test
    fun gemMineFitsAPhone() = fitsAPhone("gem-mine")

    @Test
    fun villageErrandsFitsAPhone() = fitsAPhone("village-errands")

    @Test
    fun slimeStampedeFitsAPhone() = fitsAPhone("slime-stampede")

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
