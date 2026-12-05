package app.brokoli5191.umweg

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.w3c.dom.Element
import javax.xml.parsers.DocumentBuilderFactory

/** The launcher aliases in AndroidManifest.xml match [AppIcon] (docs/SPEC.md, section 2). */
class AppIconManifestTest {
    private val application: Element = DocumentBuilderFactory.newInstance()
        .apply { isNamespaceAware = true }
        .newDocumentBuilder()
        .parse(repoRoot.resolve("app/src/main/AndroidManifest.xml"))
        .documentElement
        .children("application")
        .single()

    private val aliases = application.children("activity-alias").associateBy { it.android("name") }

    @Test
    fun everyIconHasAnAlias() {
        assertEquals(AppIcon.entries.map { it.alias }.toSet(), aliases.keys)
        for (icon in AppIcon.entries) {
            val alias = aliases.getValue(icon.alias)
            assertEquals(".MainActivity", alias.android("targetActivity"))
            assertEquals("true", alias.android("exported"))
            assertTrue("${icon.alias} has no icon", alias.android("icon").startsWith("@mipmap/"))
            assertTrue("${icon.alias} is no launcher entry", alias.isLauncher())
        }
    }

    @Test
    fun exactlyTheDefaultIconIsEnabled() {
        for (icon in AppIcon.entries) {
            val enabled = aliases.getValue(icon.alias).android("enabled").ifEmpty { "true" }
            assertEquals(icon.alias, icon.enabledByDefault.toString(), enabled)
        }
        assertEquals(1, AppIcon.entries.count { it.enabledByDefault })
    }

    @Test
    fun onlyTheAliasesAreLauncherEntries() {
        val activities = application.children("activity")
        assertTrue(activities.none { it.isLauncher() })
    }

    @Test
    fun mainActivityResizesForTheKeyboardSoItReceivesImeInsets() {
        val main = application.children("activity").single { it.android("name") == ".MainActivity" }
        assertEquals("adjustResize", main.android("windowSoftInputMode"))
    }

    private fun Element.children(tag: String): List<Element> {
        val nodes = childNodes
        return (0 until nodes.length).map(nodes::item).filterIsInstance<Element>().filter { it.tagName == tag }
    }

    private fun Element.android(attribute: String): String = getAttributeNS(ANDROID, attribute)

    private fun Element.isLauncher(): Boolean = children("intent-filter").any { filter ->
        filter.children("action").any { it.android("name") == "android.intent.action.MAIN" } &&
            filter.children("category").any { it.android("name") == "android.intent.category.LAUNCHER" }
    }

    private companion object {
        const val ANDROID = "http://schemas.android.com/apk/res/android"
    }
}
