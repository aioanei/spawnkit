package dev.spawnkit.gameplay.kit

import dev.spawnkit.editing.ProjectImages
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

/** The SpawnKit pixel kit (C20): sheets drawn as text, their PNGs and the row conventions animations rely on. */
class PixelSheetTest {
    @Test
    fun everySheetIsWellFormed() {
        for (sheet in KitArt.all) {
            assertEquals(sheet.columns * sheet.rows, sheet.cells.size, sheet.id)
            sheet.cells.forEachIndexed { index, cell ->
                assertEquals(sheet.cellHeight, cell.size, "${sheet.id} cell $index")
                cell.forEachIndexed { y, line ->
                    assertEquals(sheet.cellWidth, line.length, "${sheet.id} cell $index line $y")
                    for (char in line) assertTrue(char == '.' || char in sheet.palette, "${sheet.id} cell $index uses '$char'")
                }
            }
            assertTrue(KitPalette.colors.values.containsAll(sheet.palette.values), "${sheet.id} stays in SpawnKit 16")
        }
    }

    @Test
    fun sheetIdsAreUnique() {
        val ids = KitArt.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(KIT_IDS, ids)
        for (id in ids) assertEquals(id, KitArt.sheet(id).id)
        assertFailsWith<IllegalArgumentException> { KitArt.sheet("unicorn") }
    }

    @Test
    fun everySheetIsAValidSmallPng() {
        var total = 0
        for (sheet in KitArt.all) {
            val png = sheet.png()
            val info = ProjectImages.check(png)
            assertEquals(sheet.columns * sheet.cellWidth, info.width, sheet.id)
            assertEquals(sheet.rows * sheet.cellHeight, info.height, sheet.id)
            assertTrue(png.size <= 8 * 1024, "${sheet.id} is ${png.size} bytes")
            total += png.size
        }
        assertTrue(total <= 160 * 1024, "the kit is $total bytes")
    }

    @Test
    fun characterSheetsFollowTheRowConventions() {
        for (id in listOf("hero-side", "hero-top", "villager-top")) {
            val sheet = KitArt.sheet(id)
            assertEquals(4, sheet.rows, id)
            assertEquals(4, sheet.columns, id)
        }
        assertEquals(listOf(0, 1, 2, 3), listOf(SheetRows.SIDE_IDLE, SheetRows.SIDE_WALK, SheetRows.SIDE_JUMP, SheetRows.SIDE_FALL))
        assertEquals(listOf(0, 1, 2, 3), listOf(SheetRows.TOP_DOWN, SheetRows.TOP_LEFT, SheetRows.TOP_RIGHT, SheetRows.TOP_UP))
    }

    @Test
    fun recoloringChangesOnlyTheSwappedColours() {
        val hero = KitArt.sheet("hero-top")
        val swap = mapOf('u' to 0xFF8B4FC9, 'r' to 0xFF3FA34D)
        val villager = hero.recolored("blue-hero", "Blue hero", swap)
        assertEquals("blue-hero", villager.id)
        assertEquals("Blue hero", villager.name)
        assertEquals(hero.cells, villager.cells)
        val before = hero.pixels()
        val after = villager.pixels()
        val chars = hero.charsInPixelOrder()
        var swapped = 0
        for (i in before.indices) {
            val expected = swap[chars[i]]?.toInt() ?: before[i]
            assertEquals(expected, after[i], "pixel $i ('${chars[i]}')")
            if (chars[i] in swap) swapped++
        }
        assertTrue(swapped > 0)
        assertNotEquals(hero.pixels().toList(), KitArt.sheet("villager-top").pixels().toList())
    }

    @Test
    fun pixelsAreLaidOutRowMajorWithTransparentDots() {
        val sheet =
            PixelSheet(
                "t",
                "T",
                2,
                1,
                2,
                mapOf('a' to 0xFF000001, 'b' to 0xFF000002),
                listOf(listOf("a."), listOf(".b"), listOf("ba"), listOf("ab")),
            )
        assertEquals(2, sheet.rows)
        assertContentEquals(
            intArrayOf(
                0xFF000001.toInt(),
                0,
                0,
                0xFF000002.toInt(),
                0xFF000002.toInt(),
                0xFF000001.toInt(),
                0xFF000001.toInt(),
                0xFF000002.toInt(),
            ),
            sheet.pixels(),
        )
        assertContentEquals(sheet.png(), sheet.png())
    }

    @Test
    fun animatedCellsDiffer() {
        val loops =
            listOf("coin" to 0, "slime" to 0, "hero-side" to SheetRows.SIDE_WALK, "hero-side" to SheetRows.SIDE_IDLE) +
                listOf(SheetRows.TOP_DOWN, SheetRows.TOP_LEFT, SheetRows.TOP_RIGHT, SheetRows.TOP_UP).map { "hero-top" to it }
        for ((id, row) in loops) {
            val sheet = KitArt.sheet(id)
            val frames = sheet.cells.subList(row * sheet.columns, (row + 1) * sheet.columns)
            for (i in frames.indices) {
                val next = frames[(i + 1) % frames.size]
                assertNotEquals(frames[i], next, "$id row $row frames $i and ${(i + 1) % frames.size} are the same")
            }
        }
    }

    private fun PixelSheet.charsInPixelOrder(): CharArray {
        val width = columns * cellWidth
        val out = CharArray(width * rows * cellHeight)
        cells.forEachIndexed { index, cell ->
            cell.forEachIndexed { y, line ->
                line.forEachIndexed { x, char -> out[(index / columns * cellHeight + y) * width + index % columns * cellWidth + x] = char }
            }
        }
        return out
    }

    private companion object {
        val KIT_IDS =
            listOf(
                "hero-side",
                "hero-top",
                "villager-top",
                "slime",
                "bat",
                "ghost",
                "coin",
                "gem",
                "heart",
                "key",
                "star",
                "chest",
                "flag",
                "door",
                "hourglass",
                "note",
                "grass-ground",
                "dirt",
                "brick",
                "plank",
                "ladder",
                "spikes",
                "water",
                "crate",
                "cloud",
                "hills",
                "grass-floor",
                "path",
                "stone-floor",
                "wall",
                "tree",
                "rock",
                "bush",
                "flowers",
                "fence",
                "house",
                "stars",
            )
    }
}
