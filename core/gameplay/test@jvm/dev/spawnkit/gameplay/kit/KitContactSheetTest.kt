package dev.spawnkit.gameplay.kit

import dev.spawnkit.editing.PixelPng
import java.io.ByteArrayInputStream
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Writes `build/kit/contact-sheet.png`, every kit sheet at 4× in [KitArt.all] order, for reviewing the art by eye
 * (and for `docs/media/kit-contact-sheet.png`).
 */
class KitContactSheetTest {
    @Test
    fun writesTheContactSheet() {
        val placed = mutableListOf<Triple<PixelSheet, Int, Int>>()
        var x = GAP
        var y = GAP
        var shelf = 0
        var width = 0
        for (sheet in KitArt.all) {
            val w = sheet.columns * sheet.cellWidth * SCALE
            val h = sheet.rows * sheet.cellHeight * SCALE
            if (x > GAP && x + w + GAP > MAX_WIDTH) {
                x = GAP
                y += shelf + GAP
                shelf = 0
            }
            placed += Triple(sheet, x, y)
            x += w + GAP
            width = maxOf(width, x)
            shelf = maxOf(shelf, h)
        }
        val height = y + shelf + GAP
        val image = IntArray(width * height) { BACKGROUND }
        for ((sheet, left, top) in placed) {
            val pixels = sheet.pixels()
            val sheetWidth = sheet.columns * sheet.cellWidth
            val sheetHeight = sheet.rows * sheet.cellHeight
            for (sy in 0 until sheetHeight) {
                for (sx in 0 until sheetWidth) {
                    val color =
                        pixels[sy * sheetWidth + sx].takeIf { it != 0 }
                            ?: if ((sx / sheet.cellWidth + sy / sheet.cellHeight) % 2 == 0) CELL else CELL_ALT
                    for (dy in 0 until SCALE) {
                        for (dx in 0 until SCALE) image[(top + sy * SCALE + dy) * width + left + sx * SCALE + dx] = color
                    }
                }
            }
        }
        val png = PixelPng.encode(width, height, image)
        val file = File("build/kit/contact-sheet.png")
        file.parentFile.mkdirs()
        file.writeBytes(png)

        val decoded = ImageIO.read(ByteArrayInputStream(file.readBytes()))
        assertEquals(width, decoded.width)
        assertEquals(height, decoded.height)
        val (first, left, top) = placed.first()
        assertEquals(first.pixels().first().takeIf { it != 0 } ?: CELL, decoded.getRGB(left, top))
    }

    private companion object {
        const val SCALE = 4
        const val GAP = 16
        const val MAX_WIDTH = 1100
        const val BACKGROUND = 0xFFFFFFFF.toInt()
        const val CELL = 0xFFE4E7EE.toInt()
        const val CELL_ALT = 0xFFD5DAE4.toInt()
    }
}
