package app.brokoli5191.umweg.core.data.net

import okhttp3.Interceptor
import okhttp3.Response

/**
 * The User-Agent every request carries, `<App>/<version> (<repo host>/<owner>/<repo>)`,
 * e.g. `Umweg/0.1.0 (github.com/owner/repo)`. The API policies ask for an identifying,
 * contactable agent (docs/DATA_SOURCES.md).
 */
fun userAgent(appName: String, version: String, repoUrl: String): String {
    val repo = repoUrl.substringAfter("://").trimEnd('/')
    return "$appName/$version ($repo)"
}

/** Sets [userAgent] on every request, replacing any agent a library set. */
class UserAgentInterceptor(private val userAgent: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
}
