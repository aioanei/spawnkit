package dev.spawnkit.editing

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

/** The deterministic PNG writer behind generated pixel art (C20). */
class PixelPngTest {
    @Test
    fun encodesAPngThatProjectImagesAccepts() {
        val png = PixelPng.encode(3, 2, IntArray(6) { if (it % 2 == 0) 0xFFD63C3C.toInt() else 0 })
        val info = ProjectImages.check(png)
        assertEquals(3, info.width)
        assertEquals(2, info.height)
    }

    @Test
    fun samePixelsGiveTheSameBytes() =
        assertContentEquals(PixelPng.encode(2, 2, IntArray(4) { -1 }), PixelPng.encode(2, 2, IntArray(4) { -1 }))

    @Test
    fun crc32MatchesTheStandardCheckValue() = assertEquals(0xCBF43926L, PixelPng.crc32("123456789".encodeToByteArray()))

    @Test
    fun rejectsAWrongPixelCount() {
        assertFailsWith<IllegalArgumentException> { PixelPng.encode(2, 2, IntArray(3)) }
    }
}
