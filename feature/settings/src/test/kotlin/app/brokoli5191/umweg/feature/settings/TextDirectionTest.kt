package app.brokoli5191.umweg.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.LayoutDirection
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Right to left, English on the settings' pages runs left to right, read from the pictures drawn.
 * Up to 1.1.0 it was laid out right to left: "FOSSGIS e.V.", only as wide as it measured as one
 * run with the hand font's kerning, broke as "FOSSGIS" / ".e.V", and a license text kept to the
 * right, its full stops at the left.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class TextDirectionTest {
    @get:Rule
    val compose = createComposeRule()

    private var direction by mutableStateOf(LayoutDirection.Ltr)

    private val density get() = RuntimeEnvironment.getApplication().resources.displayMetrics.density

    private fun show(content: @Composable () -> Unit) {
        compose.setContent {
            key(direction) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    UmwegTheme(Palette.Light) { Column(Modifier.fillMaxSize().background(UmwegTheme.colors.paper)) { content() } }
                }
            }
        }
        compose.waitForIdle()
    }

    private fun <T> bothWays(read: () -> T): Map<LayoutDirection, T> =
        LayoutDirection.entries.associateWith {
            direction = it
            compose.waitForIdle()
            read()
        }

    private fun bounds(text: String): Rect = compose.onNodeWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot

    @Test
    fun rightToLeftFossgisStaysOnOneLine() {
        show { CreditLine(MapCredits.single { it.name == R.string.credits_fossgis }.resolve()) }
        val name = "FOSSGIS e.V."
        val drawn = bothWays { compose.marks(bounds(name)).lines.size to bounds(name).height / density }
        assertEquals("\"$name\": lines and height in dp right to left, as left to right", drawn.getValue(LayoutDirection.Ltr), drawn.getValue(LayoutDirection.Rtl))
        assertEquals("\"$name\" right to left: lines", 1, drawn.getValue(LayoutDirection.Rtl).first)
    }

    /**
     * A license text keeps to the start of its own direction, in a paragraph of several lines and
     * in one of a single line alike, in either layout: a line's box is only as wide as its text,
     * and would stand at the layout's start if the text did not fill the page's width.
     */
    @Test
    fun aLicenseTextKeepsToItsOwnStart() {
        val english = "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and " +
            "associated documentation files, to deal in the Software without restriction, subject to the following conditions."
        val englishLine = "Copyright (c) 2026 Brightwater contributors"
        // No license is in Hebrew yet; a plaque's words (OpenStreetMap node 9233234967, © OpenStreetMap contributors, ODbL) stand in for one.
        val hebrewLine = "כאן עמד בית כנסת."
        val hebrew = "כאן עמד בית כנסת שנבנה בשנת 1900 נהרס כליל הבדולה, מיז בחשון תרצ\"ט. כאן עמד בית כנסת שנבנה בשנת 1900."
        class Script(val name: String, val long: String, val line: String, val start: String)
        val scripts = listOf(Script("English", english, englishLine, "left"), Script("Hebrew", hebrew, hebrewLine, "right"))
        val text = listOf(englishLine, english, hebrewLine, hebrew).joinToString("\n\n")
        show { LicenseScreen(LicenseNotice("sniffer", "Brightwater Sniffer", null, emptyList(), listOf(NoticeText(text))), onBack = {}) }
        // Each paragraph's rows across the whole window, so that its marks are counted from the window's left edge.
        fun rows(paragraph: String): TextMarks {
            val node = compose.onNodeWithText(paragraph, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            return compose.marks(Rect(0f, node.top, compose.onRoot().fetchSemanticsNode().boundsInRoot.right, node.bottom))
        }
        val drawn = bothWays { scripts.associateWith { rows(it.long) to rows(it.line) } }
        val astray = mutableListOf<String>()
        for ((direction, byScript) in drawn) {
            for ((script, both) in byScript) {
                val (long, line) = both
                val name = "${script.name}, $direction"
                assertTrue("$name: the paragraph takes more than one line", long.lines.size > 1)
                assertEquals("$name: the edge the paragraph's lines keep to", script.start, long.flushEdge())
                assertEquals("$name: the line takes one line", 1, line.lines.size)
                val extent = line.extent(line.lines.single())
                // Only a line well short of the paragraph's lines shows which edge it keeps to.
                val lineWidth = extent.last - extent.first + 1
                val widest = long.lines.maxOf { long.extent(it).let { e -> e.last - e.first + 1 } }
                assertTrue("$name: the line, $lineWidth px, is well short of the paragraph's widest line, $widest px", widest - lineWidth > 100)
                val (edge, paragraphEdge) = if (script.start == "left") {
                    extent.first to long.lines.minOf { long.extent(it).first }
                } else {
                    extent.last to long.lines.maxOf { long.extent(it).last }
                }
                if (abs(edge - paragraphEdge) > 3) {
                    astray += "$name: the line's ${script.start} end at $edge px, the paragraph's lines' ${script.start} edge at $paragraphEdge px from the window's left"
                }
            }
        }
        assertEquals("lines that do not keep to the edge of their script's paragraph", emptyList<String>(), astray)
    }
}
