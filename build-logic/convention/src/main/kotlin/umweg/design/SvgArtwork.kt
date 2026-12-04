package umweg.design

import java.io.StringReader
import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import org.xml.sax.InputSource

/** A rule of docs/ASSETS.md that an SVG breaks. */
class SvgArtworkException(message: String) : RuntimeException(message)

/** One filled path. */
data class SvgPath(val data: String, val evenOdd: Boolean)

/** A delivered, single-color, fill-only SVG (docs/ASSETS.md, "General spec"). */
data class SvgArtwork(
    val width: Float,
    val height: Float,
    val viewBoxMinX: Float,
    val viewBoxMinY: Float,
    val viewBoxWidth: Float,
    val viewBoxHeight: Float,
    val paths: List<SvgPath>,
    /** The one fill color, as `#RRGGBB`. */
    val color: String,
)

/**
 * Reads the subset of SVG the artwork uses: `<svg>`, `<g>` and filled `<path>` elements.
 * Strokes, more than one color, transparency, transforms, gradients, embedded bitmaps and
 * text are rejected with a [SvgArtworkException] that says what to fix.
 */
object SvgArtworkReader {
    private val IGNORED_ELEMENTS = setOf("title", "desc", "metadata")
    private val UNSUPPORTED_ATTRIBUTES = setOf(
        "transform", "style", "opacity", "fill-opacity", "clip-path", "mask", "filter",
    )

    fun read(xml: String): SvgArtwork {
        val root = parse(xml)
        if (root.tagName != "svg") throw SvgArtworkException("root element is <${root.tagName}>, not <svg>")
        val viewBox = root.getAttribute("viewBox").trim().split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
        if (viewBox.size != 4) throw SvgArtworkException("needs a viewBox with four numbers")
        val width = root.length("width") ?: viewBox[2]
        val height = root.length("height") ?: viewBox[3]

        val paths = mutableListOf<SvgPath>()
        val colors = sortedSetOf<String>()
        collect(root, inheritedFill = null, paths = paths, colors = colors)
        if (paths.isEmpty()) throw SvgArtworkException("contains no filled path")
        if (colors.size > 1) {
            throw SvgArtworkException("uses ${colors.size} colors (${colors.joinToString()}); one color only")
        }
        return SvgArtwork(width, height, viewBox[0], viewBox[1], viewBox[2], viewBox[3], paths, colors.single())
    }

    private fun collect(element: Element, inheritedFill: String?, paths: MutableList<SvgPath>, colors: MutableSet<String>) {
        checkAttributes(element)
        val fill = element.getAttribute("fill").takeIf { it.isNotEmpty() } ?: inheritedFill
        when (element.tagName) {
            "svg", "g" -> Unit
            "path" -> {
                val data = element.getAttribute("d").trim()
                if (data.isEmpty()) throw SvgArtworkException("has a <path> without d")
                val color = normalizeColor(fill ?: "#000")
                    ?: throw SvgArtworkException("has a path filled with \"$fill\"; use a plain color")
                colors += color
                paths += SvgPath(data.replace(Regex("\\s+"), " "), element.getAttribute("fill-rule") == "evenodd")
            }
            else -> throw SvgArtworkException("uses <${element.tagName}>; only filled <path> elements are allowed")
        }
        val children = element.childNodes
        for (i in 0 until children.length) {
            val child = children.item(i) as? Element ?: continue
            if (child.tagName in IGNORED_ELEMENTS || ':' in child.tagName) continue
            collect(child, fill, paths, colors)
        }
    }

    private fun checkAttributes(element: Element) {
        val attributes = element.attributes
        for (i in 0 until attributes.length) {
            val name = attributes.item(i).nodeName
            val value = attributes.item(i).nodeValue.trim()
            when {
                name == "stroke" && value != "none" -> throw SvgArtworkException("uses strokes; convert them to filled outlines")
                name.startsWith("stroke-") -> throw SvgArtworkException("uses strokes ($name); convert them to filled outlines")
                name in UNSUPPORTED_ATTRIBUTES -> throw SvgArtworkException("uses $name on <${element.tagName}>, which the import does not support")
            }
        }
    }

    /** `#RGB`, `#RRGGBB`, black or white as `#RRGGBB`; null for none, gradients and others. */
    private fun normalizeColor(value: String): String? {
        val v = value.trim().lowercase()
        return when {
            v == "black" -> "#000000"
            v == "white" -> "#FFFFFF"
            Regex("#[0-9a-f]{6}").matches(v) -> v.uppercase()
            Regex("#[0-9a-f]{3}").matches(v) -> "#" + v.drop(1).map { "$it$it" }.joinToString("").uppercase()
            else -> null
        }
    }

    private fun Element.length(name: String): Float? =
        getAttribute(name).removeSuffix("px").trim().toFloatOrNull()

    private fun parse(xml: String): Element {
        val factory = DocumentBuilderFactory.newInstance()
        factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true)
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        return try {
            factory.newDocumentBuilder().parse(InputSource(StringReader(xml))).documentElement
        } catch (e: Exception) {
            throw SvgArtworkException("is not well-formed XML: ${e.message}")
        }
    }
}

/** Writes an [SvgArtwork] as an Android VectorDrawable. */
object VectorDrawableWriter {
    /**
     * @param fillColor `#AARRGGBB` for every path. Glyphs are black and tinted at runtime;
     *   launcher layers keep their own color.
     * @param autoMirrored flip in right-to-left layouts (back/forward chevrons only).
     */
    fun write(art: SvgArtwork, fillColor: String, autoMirrored: Boolean, source: String): String = buildString {
        appendLine("""<?xml version="1.0" encoding="utf-8"?>""")
        appendLine("<!-- Generated from $source by the design asset import (build-logic). Do not edit. -->")
        appendLine("""<vector xmlns:android="http://schemas.android.com/apk/res/android"""")
        appendLine("""    android:width="${art.width.fmt()}dp"""")
        appendLine("""    android:height="${art.height.fmt()}dp"""")
        appendLine("""    android:viewportWidth="${art.viewBoxWidth.fmt()}"""")
        appendLine("""    android:viewportHeight="${art.viewBoxHeight.fmt()}"""")
        appendLine("""    android:autoMirrored="$autoMirrored">""")
        val shifted = art.viewBoxMinX != 0f || art.viewBoxMinY != 0f
        val indent = if (shifted) "        " else "    "
        if (shifted) {
            appendLine("""    <group android:translateX="${(-art.viewBoxMinX).fmt()}" android:translateY="${(-art.viewBoxMinY).fmt()}">""")
        }
        for (path in art.paths) {
            append(indent).append("""<path android:fillColor="$fillColor"""")
            if (path.evenOdd) append(""" android:fillType="evenOdd"""")
            appendLine(""" android:pathData="${path.data}" />""")
        }
        if (shifted) appendLine("    </group>")
        appendLine("</vector>")
    }

    private fun Float.fmt(): String = if (this == toInt().toFloat()) toInt().toString() else toString()
}
