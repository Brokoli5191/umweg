package app.brokoli5191.umweg.core.design.font

import java.io.File
import java.nio.ByteBuffer

/**
 * The vertical metrics of a TrueType font, in font units: its line box (the `hhea` table) and
 * the box around all of its glyphs (the `head` table).
 */
internal data class TrueTypeMetrics(
    val unitsPerEm: Int,
    val ascender: Int,
    val descender: Int,
    val lineGap: Int,
    val yMin: Int,
    val yMax: Int,
) {
    companion object {
        fun read(file: File): TrueTypeMetrics {
            val buf = ByteBuffer.wrap(file.readBytes())
            val head = tableOffset(buf, "head")
            val hhea = tableOffset(buf, "hhea")
            return TrueTypeMetrics(
                unitsPerEm = buf.getShort(head + 18).toInt() and 0xFFFF,
                ascender = buf.getShort(hhea + 4).toInt(),
                descender = buf.getShort(hhea + 6).toInt(),
                lineGap = buf.getShort(hhea + 8).toInt(),
                yMin = buf.getShort(head + 38).toInt(),
                yMax = buf.getShort(head + 42).toInt(),
            )
        }

        private fun tableOffset(buf: ByteBuffer, tag: String): Int {
            for (i in 0 until (buf.getShort(4).toInt() and 0xFFFF)) {
                val record = 12 + 16 * i
                val name = String(ByteArray(4) { buf.get(record + it) }, Charsets.US_ASCII)
                if (name == tag) return buf.getInt(record + 8)
            }
            error("font has no $tag table")
        }
    }
}
