package dev.spawnkit.editing

import dev.spawnkit.graphics.Graphics2D
import dev.spawnkit.graphics.Shape2D
import dev.spawnkit.graphics.Transform2D
import dev.spawnkit.graphics.renderList
import dev.spawnkit.runtime.RuntimeBuilder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditorTest {
    private class Fixture {
        val builder = RuntimeBuilder()
        val graphics = Graphics2D(builder)
        val runtime = builder.build()
        val editor = Editor(runtime)
        val scene: String get() =
            editor.project.scenes
                .first()
                .id

        fun add(
            name: String,
            x: Double = 0.0,
            parent: String? = null,
        ): String {
            val result =
                editor.apply(
                    EditOperation.AddObject(
                        scene,
                        name,
                        parent,
                        listOf(ComponentDoc("graphics:transform", mapOf("x" to x)), ComponentDoc("graphics:shape")),
                    ),
                )
            return assertIs<OperationResult.Applied>(result).createdIds.single()
        }
    }

    @Test
    fun operationsEditTheProjectAndUndoRedoRestoreExactStates() {
        val fixture = Fixture()
        val editor = fixture.editor
        val empty = editor.project
        val hero = fixture.add("Hero", x = 2.0)
        val afterAdd = editor.project
        assertIs<OperationResult.Applied>(
            editor.apply(EditOperation.SetProperty(fixture.scene, hero, "graphics:shape", "color", 0xFF2196F3)),
        )
        assertIs<OperationResult.Applied>(editor.apply(EditOperation.RenameObject(fixture.scene, hero, "Player")))
        assertEquals(
            "Player",
            editor.project
                .scene(fixture.scene)
                ?.find(hero)
                ?.name,
        )
        assertEquals("Rename to Player", editor.undoLabel)
        assertTrue(editor.undo())
        assertTrue(editor.undo())
        assertEquals(afterAdd, editor.project)
        assertTrue(editor.undo())
        assertEquals(empty, editor.project)
        assertFalse(editor.undo())
        assertTrue(editor.redo())
        assertEquals(afterAdd, editor.project)
        fixture.add("Other")
        assertFalse(editor.redo(), "A new edit clears redo")
    }

    @Test
    fun invalidOperationsAreRejectedWithoutChanges() {
        val fixture = Fixture()
        val editor = fixture.editor
        val hero = fixture.add("Hero")
        val child = fixture.add("Hat", parent = hero)
        val before = editor.project
        val revision = editor.revision
        val rejected =
            listOf(
                EditOperation.SetProperty(fixture.scene, hero, "graphics:shape", "color", 0x1FFFFFFFFL),
                EditOperation.SetProperty(fixture.scene, hero, "graphics:shape", "form", "triangle"),
                EditOperation.SetProperty(fixture.scene, hero, "graphics:shape", "nope", 1L),
                EditOperation.SetProperty(fixture.scene, hero, "graphics:camera", "zoom", 2.0),
                EditOperation.AddComponent(fixture.scene, hero, "graphics:shape"),
                EditOperation.AddComponent(fixture.scene, hero, "unknown:thing"),
                EditOperation.ReparentObject(fixture.scene, hero, child),
                EditOperation.RenameObject(fixture.scene, hero, "  "),
                EditOperation.RemoveObject(fixture.scene, "obj-999"),
                EditOperation.MoveObjectToScene(fixture.scene, hero, fixture.scene),
                EditOperation.MoveObjectToScene(fixture.scene, hero, "scene-999"),
                EditOperation.MoveObjectToScene("scene-999", hero, fixture.scene),
                EditOperation.AddObject("scene-999", "Ghost"),
                EditOperation.AddObject(
                    fixture.scene,
                    "Twins",
                    components = listOf(ComponentDoc("graphics:shape"), ComponentDoc("graphics:shape")),
                ),
            )
        for (operation in rejected) assertIs<OperationResult.Rejected>(editor.apply(operation), operation.toString())
        assertEquals(before, editor.project)
        assertEquals(revision, editor.revision)
        assertTrue(editor.validate("graphics:shape", "color", 0x1FFFFFFFFL)?.startsWith("Color") == true)
        assertNull(editor.validate("graphics:transform", "x", 1.0))
    }

    @Test
    fun batchesAreAtomicAndUndoAsOneStep() {
        val fixture = Fixture()
        val editor = fixture.editor
        val hero = fixture.add("Hero")
        val before = editor.project
        val bad =
            EditOperation.Batch(
                listOf(
                    EditOperation.SetProperty(fixture.scene, hero, "graphics:transform", "x", 5.0),
                    EditOperation.SetProperty(fixture.scene, hero, "graphics:transform", "y", Double.NaN),
                ),
                "Move Hero",
            )
        assertIs<OperationResult.Rejected>(editor.apply(bad))
        assertEquals(before, editor.project)
        val move =
            EditOperation.Batch(
                listOf(
                    EditOperation.SetProperty(fixture.scene, hero, "graphics:transform", "x", 5.0),
                    EditOperation.SetProperty(fixture.scene, hero, "graphics:transform", "y", 3),
                ),
                "Move Hero",
            )
        assertIs<OperationResult.Applied>(editor.apply(move))
        assertEquals(
            mapOf("x" to 5.0, "y" to 3.0),
            editor.project
                .scene(fixture.scene)
                ?.find(hero)
                ?.component("graphics:transform")
                ?.values,
        )
        assertEquals("Move Hero", editor.undoLabel)
        editor.undo()
        assertEquals(before, editor.project)
    }

    @Test
    fun duplicateCopiesSubtreesWithFreshIdsAndRemoveDeletesSubtrees() {
        val fixture = Fixture()
        val editor = fixture.editor
        val hero = fixture.add("Hero", x = 1.0)
        val hat = fixture.add("Hat", parent = hero)
        val result = assertIs<OperationResult.Applied>(editor.apply(EditOperation.DuplicateObject(fixture.scene, hero)))
        val (copy, copiedHat) = result.createdIds
        val scene = checkNotNull(editor.project.scene(fixture.scene))
        assertEquals("Hero copy", scene.find(copy)?.name)
        assertEquals(copy, scene.find(copiedHat)?.parent)
        assertEquals(listOf(hero, copy, copiedHat, hat), scene.objects.map { it.id }, "Copies are placed right after the original")
        assertEquals(
            scene.objects.size,
            scene.objects
                .map { it.id }
                .toSet()
                .size,
        )
        editor.apply(EditOperation.RemoveObject(fixture.scene, hero))
        assertEquals(
            listOf(copy, copiedHat),
            editor.project
                .scene(fixture.scene)
                ?.objects
                ?.map { it.id },
        )
    }

    @Test
    fun movingBetweenScenesKeepsIdsAndAuthoredValuesAndUndoesAsOneStep() {
        val fixture = Fixture()
        val editor = fixture.editor
        val group = fixture.add("Group", x = 20.0)
        val hero = fixture.add("Hero", x = 2.0, parent = group)
        val hat = fixture.add("Hat", x = 0.5, parent = hero)
        val cape = fixture.add("Cape", parent = hero)
        val destination = assertIs<OperationResult.Applied>(editor.apply(EditOperation.AddScene("Bonus"))).createdIds.single()
        val wall = assertIs<OperationResult.Applied>(editor.apply(EditOperation.AddObject(destination, "Wall"))).createdIds.single()
        val before = editor.project
        val source = checkNotNull(before.scene(fixture.scene))

        val result = editor.apply(EditOperation.MoveObjectToScene(source.id, hero, destination))

        assertTrue(assertIs<OperationResult.Applied>(result).createdIds.isEmpty())
        val after = editor.project
        val moved = checkNotNull(after.scene(destination))
        assertEquals(listOf(group), after.scene(source.id)?.objects?.map { it.id })
        assertEquals(listOf(wall, hero, hat, cape), moved.objects.map { it.id })
        assertEquals(source.find(hero)?.copy(parent = null), moved.find(hero))
        assertEquals(source.find(hat), moved.find(hat))
        assertEquals(source.find(cape), moved.find(cape))
        assertEquals(before.nextId, after.nextId)
        assertTrue(editor.undo())
        assertEquals(before, editor.project)
        assertTrue(editor.redo())
        assertEquals(after, editor.project)
    }

    @Test
    fun builtWorldsMirrorTheSceneAndMapEntitiesBackToObjects() {
        val fixture = Fixture()
        val editor = fixture.editor
        val hero = fixture.add("Hero", x = 2.0)
        val hat = fixture.add("Hat", x = 0.5, parent = hero)
        editor.apply(EditOperation.SetProperty(fixture.scene, hero, "graphics:shape", "width", 2.0))
        val built = editor.buildWorld()
        val heroEntity = checkNotNull(built.entity(hero))
        assertEquals(Transform2D(x = 2.0), built.world.get(heroEntity, fixture.graphics.transform))
        assertEquals(Shape2D(width = 2.0), built.world.get(heroEntity, fixture.graphics.shape))
        assertEquals(listOf(built.entity(hat)), built.world.children(heroEntity))
        // Editor selection: hit test in the built world, then map back to the authored object.
        val frame = fixture.graphics.renderList(built.world)
        assertEquals(hat, frame.hitTest(2.5, 0.0)?.let(built::objectId))
        assertEquals(hero, frame.hitTest(1.2, 0.0)?.let(built::objectId))
        assertNull(frame.hitTest(10.0, 10.0))
    }

    @Test
    fun playWorldsAreIsolatedFromLaterEdits() {
        val fixture = Fixture()
        val editor = fixture.editor
        val hero = fixture.add("Hero", x = 1.0)
        val play = editor.buildWorld()
        editor.apply(EditOperation.SetProperty(fixture.scene, hero, "graphics:transform", "x", 9.0))
        editor.apply(EditOperation.RemoveObject(fixture.scene, hero))
        val playHero = checkNotNull(play.entity(hero))
        assertEquals(1.0, play.world.get(playHero, fixture.graphics.transform)?.x)
        play.world.step()
        assertTrue(play.world.isAlive(playHero))
        assertTrue(editor.buildWorld().world.entityCount == 0)
    }

    @Test
    fun scenesCanBeAddedAndListenersSeeEveryChange() {
        val fixture = Fixture()
        val editor = fixture.editor
        val seen = mutableListOf<Long>()
        val stop = editor.onChange { seen += editor.revision }
        val created = assertIs<OperationResult.Applied>(editor.apply(EditOperation.AddScene("Level 2"))).createdIds.single()
        editor.apply(EditOperation.RenameScene(created, "Boss level"))
        editor.undo()
        stop()
        editor.redo()
        assertEquals(listOf(1L, 2L, 3L), seen)
        assertEquals(listOf("Main scene", "Boss level"), editor.project.scenes.map { it.name })
        assertTrue(
            editor.project.scenes
                .map { it.id }
                .toSet()
                .size == 2,
        )
    }

    @Test
    fun theCatalogContextCountsIdsRetiredByUndo() {
        val fixture = Fixture()
        val editor = fixture.editor
        fixture.add("First")
        editor.undo()
        val predicted = "obj-${editor.catalogContext().project.nextId}"
        assertEquals(predicted, fixture.add("Second"), "catalog operations can predict the IDs of what they add")
    }

    @Test
    fun idsAreNeverReusedAfterUndoOrWithAStaleCounter() {
        val fixture = Fixture()
        val editor = fixture.editor
        val first = fixture.add("First")
        editor.undo()
        val second = fixture.add("Second")
        assertTrue(first != second, "An undone ID is not handed out again")
        val stale =
            Project(
                "Imported",
                listOf(SceneDoc("scene-1", "Main", listOf(ObjectDoc("obj-7", "Old")))),
                nextId = 1,
            )
        val imported = Editor(fixture.runtime, stale)
        val added = assertIs<OperationResult.Applied>(imported.apply(EditOperation.AddObject("scene-1", "New"))).createdIds.single()
        assertEquals("obj-8", added)
        val scene = assertIs<OperationResult.Applied>(imported.apply(EditOperation.AddScene("Two"))).createdIds.single()
        assertTrue(scene != "scene-1")
    }

    @Test
    fun loadingAProjectMintsIdsFromThatProjectAlone() {
        // A fresh blank project gets the same IDs in any editor, so a recorded session replays the same (C13b).
        val used = Fixture()
        repeat(5) { used.add("Box") }
        used.editor.undo()
        used.editor.load(Project.blank())
        val fresh = Fixture()

        assertNull(used.editor.undoLabel)
        assertEquals(fresh.add("Box"), used.add("Box"))
    }

    @Test
    fun brokenProjectsAreRejectedOnLoadAndPositionsAreValidated() {
        val fixture = Fixture()
        val broken =
            Project(
                "Broken",
                listOf(
                    SceneDoc(
                        "scene-1",
                        "Main",
                        listOf(ObjectDoc("obj-1", "A", parent = "obj-2"), ObjectDoc("obj-2", "B", parent = "obj-1")),
                    ),
                ),
            )
        assertTrue(broken.problems().isNotEmpty())
        kotlin.test.assertFailsWith<IllegalArgumentException> { fixture.editor.load(broken) }
        kotlin.test.assertFailsWith<IllegalArgumentException> { Editor(fixture.runtime, Project("Empty", emptyList())) }
        val a = fixture.add("A")
        val b = fixture.add("B")
        assertIs<OperationResult.Rejected>(fixture.editor.apply(EditOperation.AddObject(fixture.scene, "Bad", index = -5)))
        val front =
            assertIs<OperationResult.Applied>(
                fixture.editor.apply(EditOperation.AddObject(fixture.scene, "Front", index = 0)),
            ).createdIds.single()
        assertEquals(
            listOf(front, a, b),
            fixture.editor.project
                .scene(fixture.scene)
                ?.objects
                ?.map { it.id },
        )
        assertIs<OperationResult.Applied>(fixture.editor.apply(EditOperation.ReparentObject(fixture.scene, a, b)))
        assertEquals(
            b,
            fixture.editor.project
                .scene(fixture.scene)
                ?.find(a)
                ?.parent,
        )
        val revision = fixture.editor.revision
        fixture.editor.apply(EditOperation.SetProperty(fixture.scene, b, "graphics:transform", "x", 1.0))
        fixture.editor.apply(EditOperation.SetProperty(fixture.scene, b, "graphics:transform", "x", 1.0))
        assertEquals(revision + 1, fixture.editor.revision, "Re-setting the same value creates no extra undo step")
        assertIs<OperationResult.Applied>(
            fixture.editor.apply(EditOperation.SetProperty(fixture.scene, b, "graphics:shape", "color", 0x112233)),
        )
    }
}
