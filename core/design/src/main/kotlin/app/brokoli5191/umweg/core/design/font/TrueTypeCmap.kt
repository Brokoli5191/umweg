package app.brokoli5191.umweg.core.design.font

import java.io.File
import java.nio.ByteBuffer

/** Reads the Unicode code points a TrueType font maps to a real glyph, and which glyph (cmap formats 4 and 12). */
internal object TrueTypeCmap {
    fun read(file: File): Set<Int> = glyphs(file).keys

    /** The code points of the font in [bytes] (a font resource's contents). */
    fun read(bytes: ByteArray): Set<Int> = glyphs(bytes).keys

    /** Each mapped code point with its glyph's index. */
    fun glyphs(file: File): Map<Int, Int> = glyphs(file.readBytes())

    fun glyphs(bytes: ByteArray): Map<Int, Int> {
        val buf = ByteBuffer.wrap(bytes)
        val cmap = tableOffset(buf, "cmap")
        val result = sortedMapOf<Int, Int>()
        for (i in 0 until buf.u16(cmap + 2)) {
            val record = cmap + 4 + 8 * i
            val platform = buf.u16(record)
            val encoding = buf.u16(record + 2)
            val isUnicode = platform == 0 || (platform == 3 && (encoding == 1 || encoding == 10))
            if (!isUnicode) continue
            val subtable = cmap + buf.getInt(record + 4)
            when (buf.u16(subtable)) {
                4 -> readFormat4(buf, subtable, result)
                12 -> readFormat12(buf, subtable, result)
            }
        }
        return result
    }

    private fun tableOffset(buf: ByteBuffer, tag: String): Int {
        for (i in 0 until buf.u16(4)) {
            val record = 12 + 16 * i
            val name = String(ByteArray(4) { buf.get(record + it) }, Charsets.US_ASCII)
            if (name == tag) return buf.getInt(record + 8)
        }
        error("font has no $tag table")
    }

    private fun readFormat4(buf: ByteBuffer, table: Int, into: MutableMap<Int, Int>) {
        val segCountX2 = buf.u16(table + 6)
        val ends = table + 14
        val starts = ends + segCountX2 + 2
        val deltas = starts + segCountX2
        val rangeOffsets = deltas + segCountX2
        for (seg in 0 until segCountX2 / 2) {
            val end = buf.u16(ends + 2 * seg)
            val start = buf.u16(starts + 2 * seg)
            val delta = buf.u16(deltas + 2 * seg)
            val rangeOffsetPos = rangeOffsets + 2 * seg
            val rangeOffset = buf.u16(rangeOffsetPos)
            for (c in start..end) {
                if (c == 0xFFFF) continue
                val glyph = if (rangeOffset == 0) {
                    (c + delta) and 0xFFFF
                } else {
                    val g = buf.u16(rangeOffsetPos + rangeOffset + 2 * (c - start))
                    if (g == 0) 0 else (g + delta) and 0xFFFF
                }
                if (glyph != 0) into[c] = glyph
            }
        }
    }

    private fun readFormat12(buf: ByteBuffer, table: Int, into: MutableMap<Int, Int>) {
        val groups = buf.getInt(table + 12)
        for (i in 0 until groups) {
            val group = table + 16 + 12 * i
            val start = buf.getInt(group)
            val end = buf.getInt(group + 4)
            val startGlyph = buf.getInt(group + 8)
            for (c in start..end) if (startGlyph + (c - start) != 0) into[c] = startGlyph + (c - start)
        }
    }

    private fun ByteBuffer.u16(offset: Int): Int = getShort(offset).toInt() and 0xFFFF
}
