package app.brokoli5191.umweg.feature.settings

import app.brokoli5191.umweg.core.city.CityPacks
import app.brokoli5191.umweg.core.data.settings.Appearance
import app.brokoli5191.umweg.core.data.settings.SettingsStore
import app.brokoli5191.umweg.core.data.settings.UserSettings
import app.brokoli5191.umweg.core.wander.poi.Category
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private var store: SettingsStore = FakeSettingsStore()
    private val locales = FakeLocales()
    private val icons = FakeIcons()
    private var licenseReads = 0
    private val fake: FakeSettingsStore get() = store as FakeSettingsStore

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()

    /** The view model, collected as the screen does. */
    private fun TestScope.settings(): SettingsViewModel {
        val vm = SettingsViewModel(
            store = store,
            locales = locales,
            icons = icons,
            languages = listOf("en", "de"),
            cities = { listOf(city) },
            licenses = {
                licenseReads++
                listOf(license)
            },
            version = "0.1.0",
            repoUrl = "https://example.org/umweg",
        )
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.state.collect {} }
        runCurrent()
        return vm
    }

    @Test
    fun thePagesShowWhatIsStoredAndWhatAndroidKeeps() = runTest(dispatcher) {
        fake.state.value = UserSettings(Appearance.Dark, setOf(Category.Park))
        locales.selected = "de"
        icons.selected = LauncherIcon.Material

        val state = settings().state.value
        assertEquals(Appearance.Dark, state.appearance)
        assertEquals(setOf(Category.Park), state.hidden)
        assertEquals("de", state.language)
        assertEquals(listOf("en", "de"), state.languages)
        assertEquals(LauncherIcon.Material, state.icon)
        assertEquals(LauncherIcon.entries, state.icons)
        assertEquals(listOf("brightwater"), state.cities.map { it.id })
        assertEquals("0.1.0", state.version)
        assertEquals("https://example.org/umweg", state.repoUrl)
    }

    @Test
    fun aFailedWriteIsLoggedNotThrownAndTheScreenKeepsTheStoredValue() = runTest(dispatcher) {
        val vm = settings()
        fake.failing = true
        vm.onAppearanceChange(Appearance.Grey)
        vm.onCategoryShownChange(Category.Park, shown = false)
        runCurrent()
        // Nothing crashed, and the screen still shows what is stored.
        assertEquals(Appearance.Light, vm.state.value.appearance)
        assertEquals(emptySet<Category>(), vm.state.value.hidden)

        fake.failing = false
        vm.onAppearanceChange(Appearance.Grey)
        runCurrent()
        assertEquals(Appearance.Grey, vm.state.value.appearance)
    }

    @Test
    fun theStoredSettingsAreNotShownAsDefaultsBeforeTheyArrive() = runTest(dispatcher) {
        val arriving = MutableSharedFlow<UserSettings>()
        store = object : SettingsStore {
            override val settings = arriving
            override suspend fun settleAppearance(systemDark: Boolean) = Appearance.Light
            override suspend fun setAppearance(appearance: Appearance) = Unit
            override suspend fun setCategoryShown(category: Category, shown: Boolean) = Unit
        }
        val vm = settings()
        // Neither "light" circled nor every category on: that would be a guess, soon corrected.
        assertEquals(false, vm.state.value.loaded)

        arriving.emit(UserSettings(Appearance.Dark, setOf(Category.Park)))
        runCurrent()
        assertEquals(true, vm.state.value.loaded)
        assertEquals(Appearance.Dark, vm.state.value.appearance)
        assertEquals(setOf(Category.Park), vm.state.value.hidden)
    }

    @Test
    fun anAppearanceChosenIsStored() = runTest(dispatcher) {
        val vm = settings()
        vm.onAppearanceChange(Appearance.Light)
        runCurrent()
        assertEquals(Appearance.Light, fake.state.value.appearance)
        assertEquals(Appearance.Light, vm.state.value.appearance)
    }

    @Test
    fun aCategorySwitchedOffIsHiddenUntilSwitchedOnAgain() = runTest(dispatcher) {
        val vm = settings()
        vm.onCategoryShownChange(Category.Fountain, shown = false)
        vm.onCategoryShownChange(Category.Art, shown = false)
        runCurrent()
        assertEquals(setOf(Category.Fountain, Category.Art), vm.state.value.hidden)

        vm.onCategoryShownChange(Category.Fountain, shown = true)
        runCurrent()
        assertEquals(setOf(Category.Art), vm.state.value.hidden)
    }

    @Test
    fun aLanguageChosenBecomesThePerAppLanguage() = runTest(dispatcher) {
        val vm = settings()
        vm.onLanguageChange("de")
        // The one already chosen changes nothing, so the screens are not made again.
        vm.onLanguageChange("de")
        runCurrent()
        assertEquals(listOf<String?>("de"), locales.selections)
        assertEquals("de", vm.state.value.language)

        vm.onLanguageChange(null)
        runCurrent()
        assertEquals(listOf("de", null), locales.selections)
        assertEquals(null, vm.state.value.language)
    }

    @Test
    fun anIconChosenSwitchesTheLauncherEntry() = runTest(dispatcher) {
        val vm = settings()
        vm.onIconChange(LauncherIcon.HandDrawn)
        assertEquals(emptyList<LauncherIcon>(), icons.selections)

        vm.onIconChange(LauncherIcon.Material)
        runCurrent()
        assertEquals(listOf(LauncherIcon.Material), icons.selections)
        assertEquals(LauncherIcon.Material, vm.state.value.icon)
    }

    @Test
    fun aLanguageSetInAndroidsSettingsShowsWhenThePagesComeBack() = runTest(dispatcher) {
        val vm = settings()
        assertEquals(null, vm.state.value.language)
        locales.selected = "de"
        vm.onShown()
        runCurrent()
        assertEquals("de", vm.state.value.language)
    }

    @Test
    fun theLicensesAreReadOnceWhenTheirPageFirstOpens() = runTest(dispatcher) {
        val vm = settings()
        assertEquals(null, vm.state.value.licenses)
        assertEquals(0, licenseReads)

        vm.onLicensesShown()
        runCurrent()
        assertEquals(listOf(license), vm.state.value.licenses)

        vm.onLicensesShown()
        runCurrent()
        assertEquals(1, licenseReads)
    }

    private companion object {
        val license = LicenseNotice(
            id = "MIT",
            name = "MIT License",
            url = "https://opensource.org/license/mit",
            parts = listOf("Brightwater Maps"),
            texts = listOf(NoticeText("Copyright (c) 2026 Brightwater contributors")),
        )

        val city = CityPacks.parsePack(
            """{"id": "brightwater", "names": {"en": "Brightwater"}, "languages": ["en"], "area": {"type": "Polygon", "coordinates": [[[0, 0], [1, 0], [1, 1], [0, 1], [0, 0]]]}, "timezone": "UTC"}""",
        )
    }
}

private class FakeSettingsStore : SettingsStore {
    val state = MutableStateFlow(UserSettings())
    override val settings = state

    override suspend fun settleAppearance(systemDark: Boolean) = state.value.appearance

    /** The disk is full: every write fails the way DataStore's do. */
    var failing = false

    override suspend fun setAppearance(appearance: Appearance) {
        if (failing) throw java.io.IOException("No space left on device")
        state.update { it.copy(appearance = appearance) }
    }

    override suspend fun setCategoryShown(category: Category, shown: Boolean) {
        if (failing) throw java.io.IOException("No space left on device")
        state.update {
            it.copy(hiddenCategories = if (shown) it.hiddenCategories - category else it.hiddenCategories + category)
        }
    }
}

private class FakeLocales : AppLocales {
    override var selected: String? = null
    val selections = mutableListOf<String?>()

    override fun select(tag: String?) {
        selections += tag
        selected = tag
    }
}

private class FakeIcons : LauncherIcons {
    override val variants = LauncherIcon.entries
    override var selected = LauncherIcon.HandDrawn
    val selections = mutableListOf<LauncherIcon>()

    override fun select(icon: LauncherIcon) {
        selections += icon
        selected = icon
    }
}
