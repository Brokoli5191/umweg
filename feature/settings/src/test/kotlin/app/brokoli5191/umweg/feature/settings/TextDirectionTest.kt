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
import androidx.compose.ui.unit.LayoutDirection
import app.brokoli5191.umweg.core.design.theme.Palette
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import org.junit.Assert.assertEquals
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

    @Test
    fun rightToLeftALicenseTextKeepsToItsOwnStart() {
        val paragraph = "Permission is hereby granted, free of charge, to any person obtaining a copy of this software and " +
            "associated documentation files, to deal in the Software without restriction, subject to the following conditions."
        show { LicenseScreen(LicenseNotice("sniffer", "Brightwater Sniffer", null, emptyList(), listOf(NoticeText(paragraph))), onBack = {}) }
        val drawn = bothWays { compose.marks(bounds("Permission is hereby granted")) }
        for ((direction, marks) in drawn) {
            assertEquals("$direction: the license text takes more than one line", true, marks.lines.size > 1)
            assertEquals("$direction: the edge the license text's lines keep to", "left", marks.flushEdge())
        }
    }
}
