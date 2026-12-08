package app.brokoli5191.umweg.core.design.font

import java.io.File
import java.nio.ByteBuffer

/**
 * How far above and below the baseline each glyph's ink reaches, in font units (the glyph's
 * bounding box in the `glyf` table), by code point. A glyph with no outline (a space) is left out.
 */
internal object TrueTypeGlyphBounds {
    /** @property top the highest point (positive above the baseline); @property bottom the lowest (negative below it). */
    data class Bounds(val bottom: Int, val top: Int)

    fun read(file: File): Map<Int, Bounds> {
        val buf = ByteBuffer.wrap(file.readBytes())
        val head = tableOffset(buf, "head")
        val long = buf.getShort(head + 50).toInt() != 0
        val loca = tableOffset(buf, "loca")
        val glyf = tableOffset(buf, "glyf")
        fun start(glyph: Int) = if (long) buf.getInt(loca + 4 * glyph) else (buf.getShort(loca + 2 * glyph).toInt() and 0xFFFF) * 2
        val result = sortedMapOf<Int, Bounds>()
        for ((codePoint, glyph) in TrueTypeCmap.glyphs(file)) {
            if (start(glyph + 1) == start(glyph)) continue
            val at = glyf + start(glyph)
            result[codePoint] = Bounds(bottom = buf.getShort(at + 4).toInt(), top = buf.getShort(at + 8).toInt())
        }
        return result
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
