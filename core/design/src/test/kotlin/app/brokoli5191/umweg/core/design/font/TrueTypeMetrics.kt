package app.brokoli5191.umweg.core.design.font

import java.io.File
import java.nio.ByteBuffer

/**
 * The vertical metrics of a TrueType font, in font units: its line box (the `hhea` table), the
 * same in the `OS/2` table, which Android uses when the font sets USE_TYPO_METRICS, and the box
 * around all of its glyphs (the `head` table).
 */
internal data class TrueTypeMetrics(
    val unitsPerEm: Int,
    val ascender: Int,
    val descender: Int,
    val lineGap: Int,
    val yMin: Int,
    val yMax: Int,
    val typoAscender: Int,
    val typoDescender: Int,
    val typoLineGap: Int,
    /** The font's `OS/2` fsSelection bit 7: Android takes its line box from the typo values. */
    val usesTypoMetrics: Boolean,
) {
    /** The line box in em, from the `OS/2` typo values Android uses. */
    val typoLineBox: Float get() = (typoAscender - typoDescender + typoLineGap) / unitsPerEm.toFloat()

    /** The glyphs' span in em. */
    val glyphSpan: Float get() = (yMax - yMin) / unitsPerEm.toFloat()

    companion object {
        fun read(file: File): TrueTypeMetrics {
            val buf = ByteBuffer.wrap(file.readBytes())
            val head = tableOffset(buf, "head")
            val hhea = tableOffset(buf, "hhea")
            val os2 = tableOffset(buf, "OS/2")
            return TrueTypeMetrics(
                unitsPerEm = buf.getShort(head + 18).toInt() and 0xFFFF,
                ascender = buf.getShort(hhea + 4).toInt(),
                descender = buf.getShort(hhea + 6).toInt(),
                lineGap = buf.getShort(hhea + 8).toInt(),
                yMin = buf.getShort(head + 38).toInt(),
                yMax = buf.getShort(head + 42).toInt(),
                typoAscender = buf.getShort(os2 + 68).toInt(),
                typoDescender = buf.getShort(os2 + 70).toInt(),
                typoLineGap = buf.getShort(os2 + 72).toInt(),
                usesTypoMetrics = (buf.getShort(os2 + 62).toInt() and (1 shl 7)) != 0,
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
