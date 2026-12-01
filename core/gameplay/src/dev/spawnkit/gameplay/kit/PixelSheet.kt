package dev.spawnkit.gameplay.kit

import dev.spawnkit.editing.PixelPng

/**
 * Pixel art written as text (C20): a grid of [columns] × [rows] equal cells, each [cellWidth] × [cellHeight] pixels.
 * Every pixel is one character that [palette] maps to an `0xAARRGGBB` colour; `.` is always transparent. The image is
 * laid out row-major, as `Sprite2D` sheets expect: cell `i` is at column `i % columns`, row `i / columns`.
 */
public class PixelSheet(
    /** Stable id, such as `hero-side`. */
    public val id: String,
    /** Name shown to creators. */
    public val name: String,
    /** Width of one cell in pixels. */
    public val cellWidth: Int,
    /** Height of one cell in pixels. */
    public val cellHeight: Int,
    /** Cells per row of the sheet. */
    public val columns: Int,
    /** Colour of each character, as `0xAARRGGBB`; `.` is transparent whatever this says. */
    public val palette: Map<Char, Long>,
    /** The cells row-major, each [cellHeight] lines of [cellWidth] characters. */
    public val cells: List<List<String>>,
) {
    init {
        require(cellWidth >= 1 && cellHeight >= 1) { "Sheet $id needs cells of at least 1 × 1 pixels" }
        require(columns >= 1 && cells.isNotEmpty() && cells.size % columns == 0) {
            "Sheet $id has ${cells.size} cells, which do not fill rows of $columns"
        }
    }

    /** Rows of cells in the sheet. */
    public val rows: Int = cells.size / columns

    private val png: ByteArray by lazy { PixelPng.encode(columns * cellWidth, rows * cellHeight, pixels()) }

    /**
     * The whole sheet as `0xAARRGGBB` pixels, ([columns] · [cellWidth]) × ([rows] · [cellHeight]), in rows from the
     * top. Throws [IllegalArgumentException] for a cell of the wrong size or a character missing from [palette].
     */
    public fun pixels(): IntArray {
        val width = columns * cellWidth
        val out = IntArray(width * rows * cellHeight)
        cells.forEachIndexed { index, cell ->
            require(cell.size == cellHeight) { "Cell $index of sheet $id has ${cell.size} lines instead of $cellHeight" }
            val left = index % columns * cellWidth
            val top = index / columns * cellHeight
            cell.forEachIndexed { y, line ->
                require(line.length == cellWidth) { "Line $y of cell $index of sheet $id is not $cellWidth pixels wide" }
                line.forEachIndexed { x, char ->
                    out[(top + y) * width + left + x] = colorOf(char, index)
                }
            }
        }
        return out
    }

    /** The sheet as a PNG file, encoded once by [PixelPng]. */
    public fun png(): ByteArray = png.copyOf()

    /** A copy with its own [id] and [name] in which each character of [swap] gets its new colour. */
    public fun recolored(
        id: String,
        name: String,
        swap: Map<Char, Long>,
    ): PixelSheet = PixelSheet(id, name, cellWidth, cellHeight, columns, palette + swap, cells)

    private fun colorOf(
        char: Char,
        cell: Int,
    ): Int {
        if (char == TRANSPARENT) return 0
        val color = requireNotNull(palette[char]) { "Sheet $id uses '$char' in cell $cell, which is not in its palette" }
        return color.toInt()
    }

    private companion object {
        const val TRANSPARENT = '.'
    }
}

/**
 * "SpawnKit 16", the palette every kit sheet shares: sixteen colours original to the kit. `k` is the outline colour.
 */
public object KitPalette {
    /** Each palette character and its `0xAARRGGBB` colour. */
    public val colors: Map<Char, Long> =
        mapOf(
            'k' to 0xFF1B1B2F,
            'w' to 0xFFFFF8E7,
            'r' to 0xFFD63C3C,
            'o' to 0xFFF28C28,
            'y' to 0xFFFFD447,
            'l' to 0xFF9BE15D,
            'g' to 0xFF3FA34D,
            'f' to 0xFF22693A,
            'u' to 0xFF2F6FDB,
            'c' to 0xFF6EC6FF,
            'm' to 0xFF8B4FC9,
            'n' to 0xFF8A5A3B,
            'N' to 0xFF5B3A29,
            'e' to 0xFFF2B48C,
            's' to 0xFFA8B3C2,
            'S' to 0xFF5F6B7A,
        )
}

/** Which row of a character sheet holds which animation, the convention the kit's characters follow. */
public object SheetRows {
    /** Side view: standing and breathing. */
    public const val SIDE_IDLE: Int = 0

    /** Side view: walking to the right. */
    public const val SIDE_WALK: Int = 1

    /** Side view: going up in a jump. */
    public const val SIDE_JUMP: Int = 2

    /** Side view: falling. */
    public const val SIDE_FALL: Int = 3

    /** Top-down: facing the viewer (moving down); frame 0 is standing. */
    public const val TOP_DOWN: Int = 0

    /** Top-down: facing left; frame 0 is standing. */
    public const val TOP_LEFT: Int = 1

    /** Top-down: facing right; frame 0 is standing. */
    public const val TOP_RIGHT: Int = 2

    /** Top-down: facing away (moving up); frame 0 is standing. */
    public const val TOP_UP: Int = 3
}

/**
 * Builds a kit sheet from [blocks], one per row of cells. Each block holds [cellHeight] non-blank lines; each line
 * holds the matching line of every cell in that row, separated by spaces, so frames sit side by side as they play.
 */
internal fun kitSheet(
    id: String,
    name: String,
    cellWidth: Int,
    cellHeight: Int,
    vararg blocks: String,
): PixelSheet {
    val cells = mutableListOf<List<String>>()
    var columns = 0
    for (block in blocks) {
        val lines =
            block
                .lines()
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .map { it.split(' ').filter(String::isNotEmpty) }
        require(lines.size == cellHeight) { "A row of sheet $id has ${lines.size} lines instead of $cellHeight" }
        val count = lines.first().size
        require(lines.all { it.size == count }) { "A row of sheet $id has lines with different numbers of cells" }
        if (columns == 0) columns = count
        require(count == columns) { "Every row of sheet $id needs $columns cells" }
        for (column in 0 until count) cells += lines.map { it[column] }
    }
    return PixelSheet(id, name, cellWidth, cellHeight, columns, KitPalette.colors, cells)
}
