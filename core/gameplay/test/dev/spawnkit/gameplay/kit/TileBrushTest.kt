package dev.spawnkit.gameplay.kit

import dev.spawnkit.editing.Editor
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.editing.OperationResult
import dev.spawnkit.editing.buildSceneWorld
import dev.spawnkit.gameplay.StandardEngine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The tile brush (#135): painting runs of tiles, merging rows, skipping painted cells and erasing with splits. */
class TileBrushTest {
    private val engine = StandardEngine()
    private val editor = Editor(engine.runtime, programs = engine.programs)
    private val scene =
        editor.project.scenes
            .first()
            .id

    private fun paint(
        piece: String,
        vararg cells: Pair<Long, Long>,
    ) = assertIs<OperationResult.Applied>(
        editor.apply(PixelKit.paint(editor.catalogContext().project, scene, piece, TileBrush.runs(cells.toList()))),
    )

    private fun erase(vararg cells: Pair<Long, Long>) =
        assertIs<OperationResult.Applied>(
            editor.apply(TileBrush.erase(editor.catalogContext().project, scene, TileBrush.runs(cells.toList()))),
        )

    private fun objects(): List<ObjectDoc> = editor.project.scene(scene)!!.objects

    private fun ObjectDoc.number(
        component: String,
        key: String,
    ) = (component(component)!!.values[key] as Number).toDouble()

    private fun row(vararg columns: Long) = columns.map { it to 0L }.toTypedArray()

    @Test
    fun cellsGroupIntoRowsAndRuns() {
        val runs = TileBrush.runs(listOf(0L to 0L, 1L to 0L, 2L to 0L, 5L to 0L, 0L to 1L, 1L to 0L))
        assertEquals(listOf(TileRun(0, 2, 0), TileRun(5, 5, 0), TileRun(0, 0, 1)), runs)
        assertEquals(-1L to -2L, TileBrush.cell(-0.5, -1.2))
    }

    @Test
    fun aStrokeBecomesOneTiledObjectPerRunInOneUndoStep() {
        paint("brick", *row(-2, -1, 0, 1, 2), 0L to 1L)
        val bricks = objects().filter { it.name.startsWith("Brick") }
        assertEquals(2, bricks.size)
        val wide = bricks.first()
        assertEquals(5.0, wide.number("graphics:sprite", "width"))
        assertEquals(0.5, wide.number("graphics:transform", "x"), "centred on the run: cells -2 to 2 cover x from -2 to 3")
        assertEquals(0.5, wide.number("graphics:transform", "y"))
        assertEquals(true, wide.component("graphics:sprite")!!.values["repeat"])
        assertTrue(wide.component("gameplay:solid") != null, "painted brick is as solid as a placed one")
        assertEquals(listOf("Brick", "Brick 2"), bricks.map { it.name })
        editor.undo()
        assertTrue(objects().none { it.name.startsWith("Brick") })
    }

    @Test
    fun paintingOverPaintedCellsOnlyFillsTheGaps() {
        paint("dirt", *row(0, 1))
        paint("dirt", *row(0, 1, 2, 3))
        val dirt = objects().filter { it.name.startsWith("Dirt") }
        assertEquals(listOf(2.0, 2.0), dirt.map { it.number("graphics:sprite", "width") })
        assertEquals(3.0, dirt.last().number("graphics:transform", "x"))
        assertFailsWith<IllegalArgumentException> { PixelKit.paint(editor.project, scene, "dirt", listOf(TileRun(0, 3, 0))) }
    }

    @Test
    fun spikesPaintedInARowKeepTheirRules() {
        paint("spikes", *row(0, 1, 2))
        assertTrue(objects().single { it.name.startsWith("Spikes") }.rules.isNotEmpty())
    }

    @Test
    fun onlyTilesCanBePainted() {
        val problem = assertFailsWith<IllegalArgumentException> { PixelKit.paint(editor.project, scene, "coin", listOf(TileRun(0, 0, 0))) }
        assertTrue("cannot be painted" in problem.message.orEmpty())
        assertTrue(PixelKit.pieces.filter { it.paintable }.all { it.category == KitCategory.Tiles })
        assertTrue(PixelKit.piece("brick")!!.paintable && PixelKit.piece("water")!!.paintable)
        assertTrue(!PixelKit.piece("crate")!!.paintable, "a crate is one pushable box, not tiles")
    }

    @Test
    fun erasingTheMiddleSplitsARowAndKeepsItsRules() {
        paint("water", *row(0, 1, 2, 3, 4))
        erase(2L to 0L)
        val water = objects().filter { it.name.startsWith("Water") }
        assertEquals(listOf(2.0, 2.0), water.map { it.number("graphics:sprite", "width") })
        assertEquals(listOf(1.0, 4.0), water.map { it.number("graphics:transform", "x") })
        assertTrue(water.all { it.rules.isNotEmpty() }, "both halves still start the scene over")
        editor.undo()
        assertEquals(5.0, objects().single { it.name.startsWith("Water") }.number("graphics:sprite", "width"))
        erase(*row(0, 1, 2, 3, 4))
        assertTrue(objects().none { it.name.startsWith("Water") })
    }

    @Test
    fun halfHighPlanksCanBeErased() {
        paint("plank", *row(0, 1, 2))
        erase(1L to 0L)
        assertEquals(listOf(1.0, 1.0), objects().filter { it.name.startsWith("Plank") }.map { it.number("graphics:sprite", "width") })
    }

    @Test
    fun erasingLeavesTheHeartsDisplayAlone() {
        val placed =
            engine.operations.build(
                "add_kit_piece",
                mapOf("scene" to scene, "piece" to "hearts", "x" to 0.0, "y" to 0.0),
                editor.catalogContext(),
            )
        assertIs<OperationResult.Applied>(editor.apply(placed))
        paint("brick", *row(0, 1))
        erase(*row(-1, 0, 1, 2))
        assertTrue(objects().any { it.name == "Hearts" }, "the hearts are not tiles")
        assertTrue(objects().none { it.name.startsWith("Brick") })
    }

    @Test
    fun erasingEmptyCellsIsExplained() {
        val problem = assertFailsWith<IllegalArgumentException> { TileBrush.erase(editor.project, scene, listOf(TileRun(0, 3, 0))) }
        assertEquals("There are no tiles to erase there", problem.message)
    }

    @Test
    fun aPaintedFloorHoldsAHero() {
        paint("grass-ground", *row(-3, -2, -1, 0, 1, 2, 3).map { it.first to 2L }.toTypedArray())
        editor.apply(PixelKit.place(editor.catalogContext().project, scene, "hero-side", 0.5, 0.0))
        val play = buildSceneWorld(engine.runtime, engine.playProject(editor.project), scene, engine.programs)
        repeat(120) { play.world.step() }
        val hero = engine.gameplay.tagged(play.world, "player").single()
        assertEquals(1.5, play.world.get(hero, engine.graphics.transform)!!.y, 1e-6)
    }
}
