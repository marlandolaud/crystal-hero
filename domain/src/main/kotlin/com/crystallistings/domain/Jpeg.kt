package com.crystallistings.domain

/** A JPEG a PDF can draw as it is: its own bytes, with the size and colour channels its header gives. */
class Jpeg private constructor(val bytes: ByteArray, val width: Int, val height: Int, val components: Int, val bits: Int) {
    companion object {
        /** [bytes] as a JPEG; null if they aren't one a PDF can draw, or end before its header says how big it is. */
        fun of(bytes: ByteArray): Jpeg? {
            fun at(i: Int) = bytes[i].toInt() and 0xFF
            fun short(i: Int) = (at(i) shl 8) or at(i + 1)
            if (bytes.size < 4 || at(0) != 0xFF || at(1) != 0xD8) return null
            var pos = 2
            while (pos + 3 < bytes.size) {
                if (at(pos) != 0xFF) return null
                val marker = at(pos + 1)
                when {
                    // Fill bytes before a marker.
                    marker == 0xFF -> pos += 1
                    // Markers with nothing after them.
                    marker == 0x01 || marker in 0xD0..0xD7 -> pos += 2
                    // A frame header (SOF0 to SOF15, but for DHT, JPG and DAC, which share the range).
                    marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC -> {
                        if (pos + 9 >= bytes.size) return null
                        val height = short(pos + 5)
                        val width = short(pos + 7)
                        val components = at(pos + 9)
                        // A PDF draws JPEGs of 8 bits a channel, grey or RGB, as they are. CMYK ones are left out:
                        // they are often stored inverted, so the app converts them, as it does other images.
                        if (width == 0 || height == 0 || components !in setOf(1, 3) || at(pos + 4) != 8) return null
                        return Jpeg(bytes, width, height, components, at(pos + 4))
                    }
                    // The image data, or its end, before any frame header: not a JPEG we can place.
                    marker == 0xDA || marker == 0xD9 -> return null
                    else -> pos += 2 + short(pos + 2)
                }
            }
            return null
        }
    }
}
