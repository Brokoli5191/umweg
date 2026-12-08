package app.brokoli5191.umweg.feature.settings

import android.accessibilityservice.AccessibilityServiceInfo
import android.view.View
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.DeviceConfigurationOverride
import androidx.compose.ui.test.LayoutDirection
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.design.R as DesignR
import app.brokoli5191.umweg.core.design.stop.label
import app.brokoli5191.umweg.core.design.text.unbreakable
import app.brokoli5191.umweg.core.design.theme.UmwegTheme
import app.brokoli5191.umweg.core.wander.poi.Category
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The order in which TalkBack reads the pages of the settings, as it asks for it (see
 * WalkReadingOrderTest in feature/navigate): row by row from the top, each row from the start
 * edge, so the same in either direction: the back button before the title, the choices of a
 * row from the first. The window is tall enough for each page to show whole.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h2000dp")
class SettingsReadingOrderTest {
    @get:Rule
    val compose = createComposeRule()

    private var direction by mutableStateOf(LayoutDirection.Ltr)
    private lateinit var view: View

    private val context get() = RuntimeEnvironment.getApplication()

    private val actions = object : SettingsActions {
        override fun onAppearanceChange(appearance: Appearance) = Unit
        override fun onLanguageChange(tag: String?) = Unit
        override fun onIconChange(icon: LauncherIcon) = Unit
        override fun onCategoryShownChange(category: Category, shown: Boolean) = Unit
    }

    private val city = CityPacks.parsePack(
        """
        {
          "id": "brightwater",
          "names": { "en": "Brightwater" },
          "languages": ["en"],
          "area": { "type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]] },
          "timezone": "UTC",
          "sources": [
            {
              "id": "trees", "type": "geojson-url", "url": "https://example.org/trees", "license": "CC BY 4.0",
              "names": { "en": "Brightwater street trees" },
              "fields": { "category": { "value": "tree" } }
            }
          ],
          "attribution": [{ "text": "Data: Brightwater open data", "license": "CC BY 4.0" }]
        }
        """.trimIndent(),
    )

    private val state = SettingsUiState(
        loaded = true,
        appearance = Appearance.Light,
        languages = listOf("en", "de"),
        language = null,
        icons = LauncherIcon.entries,
        icon = LauncherIcon.HandDrawn,
        cities = listOf(city),
        version = "1.2.0",
        repoUrl = "https://example.org/umweg",
    )

    private val notice = LicenseNotice(
        id = "MIT",
        name = "MIT License",
        url = "https://opensource.org/licenses/MIT",
        parts = listOf("Brightwater Maps"),
        texts = listOf(NoticeText("Permission is hereby granted.")),
    )

    /** A screen reader on, as TalkBack turns it on: Compose orders the nodes for it only then. */
    @Before
    fun screenReaderOn() {
        val manager = context.getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setTouchExplorationEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
    }

    private fun show(page: @Composable () -> Unit) {
        compose.setContent {
            // Made anew in each direction, as a phone does when its language changes.
            key(direction) {
                DeviceConfigurationOverride(DeviceConfigurationOverride.LayoutDirection(direction)) {
                    view = LocalView.current
                    UmwegTheme { page() }
                }
            }
        }
        compose.waitForIdle()
    }

    /** What TalkBack reads, in its order: the node each one says comes next, from the first. */
    private fun readingOrder(): List<String> {
        val provider = view.accessibilityNodeProvider
        val any = SemanticsMatcher("any node") { true }
        val nodes = compose.onAllNodes(any, useUnmergedTree = true).fetchSemanticsNodes().associateBy { it.id }
        // What a node that speaks for its children says is in the merged tree.
        val merged = compose.onAllNodes(any).fetchSemanticsNodes().associateBy { it.id }
        val next = nodes.keys.mapNotNull { id ->
            val after = provider.createAccessibilityNodeInfo(id)?.extras?.getInt(TRAVERSAL_BEFORE, NONE) ?: NONE
            if (after == NONE) null else id to after
        }.toMap()
        val first = next.keys.filter { it !in next.values }
        assertEquals("one node is read first, of ${next.size + 1} in order", 1, first.size)
        val order = mutableListOf(first.single())
        while (true) {
            val after = next[order.last()] ?: break
            if (after in order) break
            order += after
        }
        return order.map { id -> (merged[id] ?: nodes[id])?.let(::name) ?: "node $id" }
    }

    /** What a node says first: its description or its first text. */
    private fun name(node: SemanticsNode): String =
        (node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() + node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text })
            .firstOrNull() ?: "node ${node.id}"

    /** In both directions TalkBack reads the page in the [expected] order. */
    private fun assertReadInOrder(expected: List<String>, page: @Composable () -> Unit) {
        show(page)
        val seen = LayoutDirection.entries.associateWith { direction ->
            this.direction = direction
            compose.waitForIdle()
            readingOrder()
        }
        assertEquals("what TalkBack reads, by direction", LayoutDirection.entries.associateWith { expected }, seen)
    }

    private fun string(id: Int, vararg args: Any) = context.getString(id, *args)

    private fun strings(vararg ids: Int) = ids.map { string(it) }

    /** What the test pack's credits say: its name as a title, its data set and its own line, each with its license. */
    private val cityCredits = listOf("brightwater", "Brightwater street trees", "CC BY 4.0".unbreakable(), "Data: Brightwater open data", "CC BY 4.0".unbreakable())

    @Test
    fun theSettingsAreReadInOrder() = assertReadInOrder(
        strings(R.string.settings_back, R.string.settings_title) +
            strings(R.string.settings_appearance, R.string.settings_appearance_light, R.string.settings_appearance_dark, R.string.settings_appearance_grey) +
            strings(R.string.settings_language, R.string.settings_language_system) + listOf("Deutsch", "English") +
            strings(R.string.settings_icon, R.string.settings_icon_hand_drawn, R.string.settings_icon_material, R.string.settings_icon_note) +
            strings(R.string.settings_categories) + SwitchableCategories.map { category -> string(category.label).replaceFirstChar { it.titlecase() } } +
            strings(R.string.settings_more, R.string.settings_cities_link, R.string.settings_attribution_link),
    ) {
        SettingsScreen(state, actions, onOpen = {}, onBack = {})
    }

    @Test
    fun theCitiesAreReadInOrder() = assertReadInOrder(
        strings(R.string.settings_back, R.string.settings_cities) + cityCredits,
    ) {
        CitiesScreen(state, onBack = {})
    }

    @Test
    fun theAttributionIsReadInOrder() = assertReadInOrder(
        strings(R.string.settings_back, R.string.settings_attribution, R.string.credits_map_and_routes) +
            strings(DesignR.string.source_openstreetmap, R.string.credits_openfreemap, R.string.credits_photon, R.string.credits_fossgis, R.string.credits_fix_the_map) +
            strings(R.string.credits_wikimedia, DesignR.string.source_wikipedia, R.string.credits_commons, R.string.credits_wikidata) +
            cityCredits +
            strings(R.string.credits_umweg, R.string.credits_code, R.string.credits_artwork, R.string.credits_font, R.string.settings_licenses_link) +
            string(R.string.settings_version, state.version),
    ) {
        AttributionScreen(state, onLicenses = {}, onBack = {})
    }

    @Test
    fun theLicensesAreReadInOrder() = assertReadInOrder(
        strings(R.string.settings_back, R.string.settings_licenses) + notice.name,
    ) {
        LicensesScreen(listOf(notice), onOpen = {}, onBack = {})
    }

    @Test
    fun aLicenseIsReadInOrder() = assertReadInOrder(
        listOf(string(R.string.settings_back), "mit license", string(R.string.licenses_parts_title)) + notice.parts +
            string(R.string.licenses_text_title) + "Permission is hereby granted.",
    ) {
        LicenseScreen(notice, onBack = {})
    }

    private companion object {
        /** Where Compose puts, for tests, the node read after this one. */
        const val TRAVERSAL_BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
        const val NONE = -1
    }
}
