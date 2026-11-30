package dev.spawnkit.editing

import java.io.ByteArrayInputStream
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals

/** [PixelPng] output read back by the platform's PNG decoder. */
class PixelPngDecodeTest {
    private fun assertDecodesTo(
        width: Int,
        height: Int,
        argb: IntArray,
    ) {
        val image = ImageIO.read(ByteArrayInputStream(PixelPng.encode(width, height, argb)))
        assertEquals(width, image.width)
        assertEquals(height, image.height)
        for (y in 0 until height) for (x in 0 until width) assertEquals(argb[y * width + x], image.getRGB(x, y), "pixel $x,$y")
    }

    @Test
    fun decodesAnIndexedImageWithTransparentOpaqueAndHalfTransparentPixels() =
        assertDecodesTo(
            4,
            2,
            intArrayOf(
                0,
                0xFFD63C3C.toInt(),
                0x80102030.toInt(),
                0xFF000000.toInt(),
                0xFFFFFFFF.toInt(),
                0,
                0x80102030.toInt(),
                0x01020304,
            ),
        )

    @Test
    fun decodesAnImageWithMoreThan256Colours() =
        assertDecodesTo(20, 20, IntArray(400) { ((if (it % 7 == 0) 0x80 else 0xFF) shl 24) or (it * 12345 and 0xFFFFFF) })

    @Test
    fun decodesAnImageLargerThanOneStoredBlock() =
        assertDecodesTo(300, 300, IntArray(90000) { (0xFF shl 24) or (it * 2654435 and 0xFFFFFF) })
}
