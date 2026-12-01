package dev.spawnkit.editing

/**
 * Writes PNG files from pixels in common code, so generated pixel art can become ordinary project images (C20). The
 * output is deterministic: equal pixels give equal bytes and an equal SHA-256. It is not compressed (stored deflate
 * blocks), which suits the small images of the pixel kit.
 */
public object PixelPng {
    private const val MAX_STORED_BLOCK = 65_535
    private const val MAX_PALETTE = 256

    /**
     * The PNG file for [argb], [width] × [height] pixels in rows from the top, each pixel as `0xAARRGGBB`. Images with
     * at most 256 distinct colours are indexed (palette in order of first use), others are 8-bit RGBA. Throws
     * [IllegalArgumentException] when a side is below 1 or [argb] does not hold exactly [width] × [height] pixels.
     */
    public fun encode(
        width: Int,
        height: Int,
        argb: IntArray,
    ): ByteArray {
        require(width >= 1 && height >= 1) { "An image needs at least one pixel; got $width × $height" }
        require(argb.size.toLong() == width.toLong() * height) {
            "Expected ${width.toLong() * height} pixels for $width × $height but got ${argb.size}"
        }
        val palette = LinkedHashMap<Int, Int>()
        for (pixel in argb) {
            if (pixel !in palette) {
                if (palette.size == MAX_PALETTE) {
                    palette.clear()
                    break
                }
                palette[pixel] = palette.size
            }
        }
        val indexed = palette.isNotEmpty()
        val bytesPerPixel = if (indexed) 1 else 4
        val raw = ByteArray(height * (1 + width * bytesPerPixel))
        var at = 0
        for (y in 0 until height) {
            raw[at++] = 0
            for (x in 0 until width) {
                val pixel = argb[y * width + x]
                if (indexed) {
                    raw[at++] = palette.getValue(pixel).toByte()
                } else {
                    raw[at++] = (pixel ushr 16).toByte()
                    raw[at++] = (pixel ushr 8).toByte()
                    raw[at++] = pixel.toByte()
                    raw[at++] = (pixel ushr 24).toByte()
                }
            }
        }
        val out = ArrayList<Byte>()
        for (b in byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10)) out += b
        chunk(out, "IHDR", int(width) + int(height) + byteArrayOf(8, if (indexed) 3 else 6, 0, 0, 0))
        if (indexed) {
            val entries = palette.keys.toList()
            chunk(out, "PLTE", ByteArray(entries.size * 3) { (entries[it / 3] ushr (16 - 8 * (it % 3))).toByte() })
            chunk(out, "tRNS", ByteArray(entries.size) { (entries[it] ushr 24).toByte() })
        }
        chunk(out, "IDAT", zlibStored(raw))
        chunk(out, "IEND", ByteArray(0))
        return out.toByteArray()
    }

    /** CRC-32 (the PNG and zip polynomial) of [bytes]. */
    internal fun crc32(bytes: ByteArray): Long = crc32(bytes, 0, bytes.size)

    private fun crc32(
        bytes: ByteArray,
        from: Int,
        to: Int,
        start: Int = -1,
    ): Long {
        var crc = start
        for (i in from until to) crc = CRC_TABLE[(crc xor bytes[i].toInt()) and 0xFF] xor (crc ushr 8)
        return crc.inv().toLong() and 0xFFFFFFFFL
    }

    private fun chunk(
        out: MutableList<Byte>,
        type: String,
        data: ByteArray,
    ) {
        val body = type.encodeToByteArray() + data
        for (b in int(data.size)) out += b
        for (b in body) out += b
        for (b in int(crc32(body).toInt())) out += b
    }

    private fun zlibStored(raw: ByteArray): ByteArray {
        val out = ArrayList<Byte>(raw.size + raw.size / MAX_STORED_BLOCK * 5 + 11)
        out += 0x78
        out += 0x01
        var at = 0
        do {
            val size = minOf(MAX_STORED_BLOCK, raw.size - at)
            out += if (at + size == raw.size) 1 else 0
            out += size.toByte()
            out += (size ushr 8).toByte()
            out += size.inv().toByte()
            out += (size.inv() ushr 8).toByte()
            for (i in at until at + size) out += raw[i]
            at += size
        } while (at < raw.size)
        for (b in int(adler32(raw))) out += b
        return out.toByteArray()
    }

    private fun adler32(bytes: ByteArray): Int {
        var a = 1
        var b = 0
        for (byte in bytes) {
            a = (a + (byte.toInt() and 0xFF)) % 65_521
            b = (b + a) % 65_521
        }
        return (b shl 16) or a
    }

    private fun int(value: Int): ByteArray =
        byteArrayOf((value ushr 24).toByte(), (value ushr 16).toByte(), (value ushr 8).toByte(), value.toByte())

    private val CRC_TABLE =
        IntArray(256) { n ->
            var c = n
            repeat(8) { c = if (c and 1 != 0) (c ushr 1) xor 0xEDB88320.toInt() else c ushr 1 }
            c
        }
}
