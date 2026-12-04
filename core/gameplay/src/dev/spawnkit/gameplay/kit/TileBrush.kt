package dev.spawnkit.gameplay.kit

import dev.spawnkit.editing.ComponentDoc
import dev.spawnkit.editing.EditOperation
import dev.spawnkit.editing.ObjectDoc
import dev.spawnkit.editing.OperationRequest
import dev.spawnkit.editing.OperationSpec
import dev.spawnkit.editing.Parameter
import dev.spawnkit.editing.ParameterType
import dev.spawnkit.editing.Project
import dev.spawnkit.editing.ProjectImages
import dev.spawnkit.editing.SceneDoc
import dev.spawnkit.editing.sceneParameter
import dev.spawnkit.runtime.AuthoringInfo
import dev.spawnkit.runtime.ValueKind
import kotlin.math.abs
import kotlin.math.floor

/** A row of grid cells for the tile brush (#135): cells [fromX] to [toX] (both included) of row [y]. */
public data class TileRun(
    /** First cell across. */
    public val fromX: Long,
    /** Last cell across. */
    public val toX: Long,
    /** The row; row j covers y from j to j + 1. */
    public val y: Long,
) {
    init {
        require(fromX <= toX) { "The first cell must not be after the last" }
        require(toX - fromX < MAX_RUN) { "Paint at most $MAX_RUN cells at a time" }
    }

    private companion object {
        const val MAX_RUN = 1_000L
    }
}

/**
 * The tile brush's grid (#135): which cells a stroke covers, which are already painted, and erasing. Painting itself is
 * [PixelKit.paint], because a painted run is a kit piece.
 */
public object TileBrush {
    /** The grid cell holding world point ([x], [y]). */
    public fun cell(
        x: Double,
        y: Double,
    ): Pair<Long, Long> = floor(x).toLong() to floor(y).toLong()

    /** [cells] grouped into runs: one per row and unbroken stretch, left to right, top to bottom. */
    public fun runs(cells: Collection<Pair<Long, Long>>): List<TileRun> =
        cells
            .toSet()
            .groupBy { it.second }
            .entries
            .sortedBy { it.key }
            .flatMap { (row, inRow) ->
                val columns = inRow.map { it.first }.sorted()
                val out = mutableListOf<TileRun>()
                var start = columns.first()
                var last = start
                for (column in columns.drop(1)) {
                    if (column != last + 1) {
                        out += TileRun(start, last, row)
                        start = column
                    }
                    last = column
                }
                out += TileRun(start, last, row)
                out
            }

    /** The cells of [run]. */
    public fun split(run: TileRun): List<Pair<Long, Long>> = (run.fromX..run.toX).map { it to run.y }

    /** Cells whose centre is already covered by a top-level object showing [sheet] in [scene]. */
    internal fun covered(
        project: Project,
        scene: SceneDoc,
        sheet: PixelSheet,
        height: Double,
    ): Set<Pair<Long, Long>> {
        val image = project.images.firstOrNull { it.hash == ProjectImages.check(sheet.png()).hash }?.id ?: return emptySet()
        return scene.objects
            .filter { it.parent == null && it.component(SPRITE)?.values?.get("asset") == image }
            .flatMap { cellsUnder(box(it) ?: return@flatMap emptyList(), height) }
            .toSet()
    }

    /**
     * Removes painted tiles under [runs] of scene [sceneId] as one undo step: every top-level object of repeating kit tiles
     * (the pictures of pieces the brush paints) whose box overlaps an erased cell. A one-row run of tiles on the grid
     * loses only the erased cells and is split around them, keeping its rules; anything else goes whole. Other repeating
     * pictures, such as the hearts display or an imported background, stay. Throws [IllegalArgumentException] when
     * nothing is there.
     */
    public fun erase(
        project: Project,
        sceneId: String,
        runs: List<TileRun>,
    ): EditOperation {
        val scene = requireNotNull(project.scene(sceneId)) { "That scene no longer exists" }
        val erased = runs.flatMap(::split).toSet()
        var next = project.nextId
        val operations = mutableListOf<EditOperation>()
        val tiles = tileImages(project)
        for (tile in scene.objects) {
            val sprite = tile.component(SPRITE)?.values ?: continue
            if (tile.parent != null || sprite["repeat"] != true || sprite["asset"] !in tiles) continue
            val box = box(tile) ?: continue
            // Overlap, not the cell's centre: a plank is half a cell high, at the top of its row.
            val hit = erased.filter { (column, row) -> box.overlaps(column, row) }
            if (hit.isEmpty()) continue
            operations += EditOperation.RemoveObject(sceneId, tile.id, "Erase tiles")
            val row = box.row() ?: continue
            val gone = hit.map { it.first }.toSet()
            val kept = (box.left.toLongExact()..<box.right.toLongExact()).filter { it !in gone }
            for (piece in runs(kept.map { it to row })) {
                val width = (piece.toX - piece.fromX + 1).toDouble()
                val copy = "obj-${next++}"
                val components =
                    tile.components.map { component ->
                        when (component.componentId) {
                            TRANSFORM -> component.copy(values = component.values + ("x" to piece.fromX + width / 2))
                            SPRITE -> component.copy(values = component.values + ("width" to width / box.scaleX))
                            else -> component
                        }
                    }
                operations += EditOperation.AddObject(sceneId, tile.name, null, components, label = "Erase tiles")
                if (tile.rules.isNotEmpty()) operations += EditOperation.SetRules(sceneId, copy, tile.rules, "Erase tiles")
            }
        }
        require(operations.isNotEmpty()) { "There are no tiles to erase there" }
        return EditOperation.Batch(operations, "Erase tiles")
    }

    /** The game's images that show a piece the brush paints. */
    private fun tileImages(project: Project): Set<String> {
        val hashes = PixelKit.pieces.filter { it.paintable }.mapTo(mutableSetOf()) { ProjectImages.check(it.sheet.png()).hash }
        return project.images.filter { it.hash in hashes }.mapTo(mutableSetOf()) { it.id }
    }

    /** The `erase_tiles` entry. */
    internal val eraseSpec: OperationSpec by lazy {
        OperationSpec(
            "erase_tiles",
            AuthoringInfo(
                "Erase tiles",
                "Erases painted tiles in a row of grid cells: walls, floors, ground and other repeating tiles. A row of " +
                    "tiles keeps the cells that were not erased.",
                "Objects",
            ),
            listOf(sceneParameter()) + runParameters(),
            listOf("Erase the bricks from cell 0 to 2 on row 1"),
        ) {
            try {
                erase(project, text("scene"), listOf(run(this)))
            } catch (problem: IllegalArgumentException) {
                reject(problem.message ?: "Those tiles cannot be erased")
            }
        }
    }

    /** The parameters of one run. */
    internal fun runParameters(): List<Parameter> =
        listOf(
            cellParameter("from_x", "First cell", "Cell across where the row starts; cell x covers x to x + 1."),
            cellParameter("to_x", "Last cell", "Cell across where the row ends, included."),
            cellParameter("y", "Row", "Row of cells; row y covers y to y + 1, and larger is lower."),
        )

    /** The run a catalog call describes. */
    internal fun run(call: OperationRequest): TileRun =
        TileRun(call.value("from_x") as Long, call.value("to_x") as Long, call.value("y") as Long)

    private fun cellParameter(
        id: String,
        name: String,
        help: String,
    ) = Parameter(id, name, help, ParameterType.Value(ValueKind.WholeNumber(-MAX_CELL, MAX_CELL)))

    /** An object's axis-aligned box from its transform and sprite, or `null` when it is turned or has no sprite. */
    private fun box(obj: ObjectDoc): Box? {
        val sprite = obj.component(SPRITE)?.values ?: return null
        val at = obj.component(TRANSFORM)?.values.orEmpty()

        fun number(
            values: Map<String, Any?>,
            key: String,
            default: Double,
        ) = (values[key] as? Number)?.toDouble() ?: default
        if (number(at, "rotation", 0.0) != 0.0) return null
        val scaleX = number(at, "scaleX", 1.0)
        val scaleY = number(at, "scaleY", 1.0)
        val width = number(sprite, "width", 1.0) * abs(scaleX)
        val height = number(sprite, "height", 1.0) * abs(scaleY)
        val x = number(at, "x", 0.0)
        val y = number(at, "y", 0.0)
        return Box(x - width / 2, y - height / 2, x + width / 2, y + height / 2, abs(scaleX))
    }

    private fun cellsUnder(
        box: Box,
        height: Double,
    ): List<Pair<Long, Long>> {
        val out = mutableListOf<Pair<Long, Long>>()
        for (row in floor(box.top).toLong()..floor(box.bottom).toLong()) {
            for (column in floor(box.left).toLong()..floor(box.right).toLong()) {
                if (box.contains(column + 0.5, row + height / 2)) out += column to row
            }
        }
        return out
    }

    private data class Box(
        val left: Double,
        val top: Double,
        val right: Double,
        val bottom: Double,
        val scaleX: Double,
    ) {
        fun contains(
            x: Double,
            y: Double,
        ) = x > left && x < right && y > top && y < bottom

        /** Whether it overlaps the inside of grid cell ([column], [row]). */
        fun overlaps(
            column: Long,
            row: Long,
        ) = left < column + 1 - EPSILON && right > column + EPSILON && top < row + 1 - EPSILON && bottom > row + EPSILON

        /** The row it lies in when it is a run of whole cells one row high on the grid, else `null`. */
        fun row(): Long? {
            val row = floor(top).toLong()
            val onGrid = whole(left) && whole(right) && bottom - row <= 1.0 + EPSILON
            return if (onGrid) row else null
        }

        private fun whole(value: Double) = abs(value - kotlin.math.round(value)) < EPSILON
    }

    private fun Double.toLongExact(): Long = kotlin.math.round(this).toLong()

    private const val SPRITE = "graphics:sprite"
    private const val TRANSFORM = "graphics:transform"
    private const val MAX_CELL = 100_000L
    private const val EPSILON = 1e-6
}
