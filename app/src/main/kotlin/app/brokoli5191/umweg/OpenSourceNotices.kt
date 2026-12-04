package app.brokoli5191.umweg

import android.content.res.Resources
import app.brokoli5191.umweg.feature.settings.LicenseNotice
import app.brokoli5191.umweg.feature.settings.NoticeKind
import app.brokoli5191.umweg.feature.settings.NoticeText
import com.mikepenz.aboutlibraries.Libs
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * The open-source licenses page: the licenses of the libraries in the APK and of the font, as
 * AboutLibraries collected them while building (app/build.gradle.kts), then the notices of the
 * open-source code inside Google Play services (build-logic, PlayServicesNoticesConventionPlugin).
 */
internal object OpenSourceNotices {
    suspend fun read(resources: Resources): List<LicenseNotice> = withContext(Dispatchers.IO) {
        notices(
            libraries = resources.openRawResource(R.raw.aboutlibraries).use { it.readBytes().decodeToString() },
            playServices = resources.openRawResource(R.raw.play_services_notices).use { it.readBytes().decodeToString() },
        )
    }

    /** Each license with the parts under it, by name; then the open-source parts of Play services. */
    fun notices(libraries: String, playServices: String): List<LicenseNotice> {
        val libs = Libs.Builder().withJson(libraries).build()
        val licenses = libs.licenses.mapNotNull { license ->
            val parts = libs.libraries.filter { license in it.licenses }.map { it.name }.sortedNames()
            if (parts.isEmpty()) return@mapNotNull null
            LicenseNotice(
                id = license.spdxId ?: license.hash,
                name = license.name,
                url = license.url?.takeIf { it.isNotBlank() },
                parts = parts,
                texts = license.licenseContent?.trim()?.takeIf { it.isNotEmpty() }?.let { listOf(NoticeText(it)) }.orEmpty(),
            )
        }
        return licenses.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }) + listOfNotNull(playServicesNotice(playServices))
    }

    /** `{"notices": [{"parts": [...], "text": "..."}]}`: each text once, with the parts it is for. */
    private fun playServicesNotice(json: String): LicenseNotice? {
        val notices = JSONObject(json).getJSONArray("notices")
        val texts = (0 until notices.length()).map { index ->
            val notice = notices.getJSONObject(index)
            NoticeText(notice.getString("text"), parts = notice.getJSONArray("parts").strings())
        }
        if (texts.isEmpty()) return null
        return LicenseNotice(
            id = PLAY_SERVICES_PARTS,
            name = "",
            url = null,
            parts = texts.flatMap { it.parts }.sortedNames(),
            texts = texts,
            kind = NoticeKind.PlayServicesParts,
        )
    }

    private fun JSONArray.strings(): List<String> = (0 until length()).map(::getString)

    /** Some libraries come twice, as AndroidX and as JetBrains artifacts, under one name. */
    private fun List<String>.sortedNames(): List<String> = distinct().sortedWith(String.CASE_INSENSITIVE_ORDER)

    private const val PLAY_SERVICES_PARTS = "play-services-parts"
}
