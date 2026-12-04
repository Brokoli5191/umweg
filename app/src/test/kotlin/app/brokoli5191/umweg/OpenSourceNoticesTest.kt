package app.brokoli5191.umweg

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.brokoli5191.umweg.feature.settings.LicenseNotice
import app.brokoli5191.umweg.feature.settings.NoticeKind
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The open-source licenses page, read from what this build collected. A license that asks for
 * its notices to ship has only the notices of the libraries known to be under it: a new library
 * under it fails here until its notice is added to app/aboutlibraries/licenses/.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class OpenSourceNoticesTest {
    private val notices: List<LicenseNotice> by lazy {
        runBlocking { OpenSourceNotices.read(ApplicationProvider.getApplicationContext<Application>().resources) }
    }

    private fun notice(id: String) = notices.single { it.id == id }

    @Test
    fun everyLicenseCanBeReadInTheAppOrOnline() {
        for (notice in notices) {
            assertTrue("${notice.id} covers nothing", notice.parts.isNotEmpty())
            assertTrue("${notice.id} has neither text nor link", notice.texts.isNotEmpty() || notice.url != null)
        }
    }

    @Test
    fun theBsdLicensesCoverTheLibrariesWhoseNoticesTheyShip() {
        val bsd2 = notice("BSD-2-Clause")
        assertEquals(listOf("MapLibre Android (OpenGL ES)", "MapLibre Android Gestures Library"), bsd2.parts)
        val maplibre = bsd2.texts.single().text
        assertTrue("MapLibre Native's notice", "Copyright (c) 2021 MapLibre contributors" in maplibre)
        assertTrue("the notices of the code MapLibre Native is built on", "earcut.hpp" in maplibre)
        assertTrue("the gestures library's notice", "Almer Thie" in maplibre)

        val bsd3 = notice("BSD-3-Clause")
        assertEquals(listOf("Preferences External Protobuf"), bsd3.parts)
        assertTrue("Protocol Buffers' notice", "Copyright 2008 Google Inc." in bsd3.texts.single().text)
    }

    @Test
    fun theAndroidSdkLicenseCoversOnlyPlayServices() {
        val sdk = notice("ASDKL")
        assertTrue(sdk.parts.toString(), sdk.parts.all { it.startsWith("play-services-") })
        assertEquals("https://developer.android.com/studio/terms", sdk.url)
    }

    @Test
    fun theFontShipsWithItsLicense() {
        val font = notice("OFL-1.1")
        assertEquals(listOf("Umweg Hand"), font.parts)
        assertEquals(repoRoot.resolve("licenses/UmwegHand-OFL.txt").readText().trim(), font.texts.single().text)
    }

    @Test
    fun theOpenSourcePartsOfPlayServicesComeLastWithTheirNotices() {
        val playServices = notices.last()
        assertEquals(NoticeKind.PlayServicesParts, playServices.kind)
        assertEquals(1, notices.count { it.kind == NoticeKind.PlayServicesParts })
        for (text in playServices.texts) {
            assertTrue("a text for no part", text.parts.isNotEmpty())
            assertTrue("an empty text for ${text.parts}", text.text.isNotBlank())
        }
        assertEquals(playServices.texts.flatMap { it.parts }.toSet(), playServices.parts.toSet())
        assertTrue("Animal Sniffer's MIT notice", "Kohsuke Kawaguchi" in playServices.texts.single { "Animal Sniffer" in it.parts }.text)
    }

    @Test
    fun theLicensesAreSortedByNameAndTheirPartsListedOnce() {
        val licenses = notices.filter { it.kind == NoticeKind.License }
        assertEquals(licenses.map { it.name }.sortedWith(String.CASE_INSENSITIVE_ORDER), licenses.map { it.name })
        for (notice in notices) assertEquals(notice.id, notice.parts.distinct(), notice.parts)
    }
}
