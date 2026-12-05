package app.brokoli5191.umweg.core.data.net

import okhttp3.Interceptor
import okhttp3.OkHttp
import okhttp3.Response

/**
 * The User-Agent every request carries: `<App>/<version> (<repository URL>) okhttp/<version>`,
 * e.g. `Umweg/1.0.0 (https://github.com/owner/repo) okhttp/5.5.1`. The API policies ask for an
 * identifying agent with a contact; Wikimedia counts an agent as identified only with a full
 * URL or an e-mail address in it (docs/DATA_SOURCES.md).
 */
fun userAgent(appName: String, version: String, repoUrl: String): String =
    "$appName/$version (${repoUrl.trimEnd('/')}) okhttp/${OkHttp.VERSION}"

/** Sets [userAgent] on every request, replacing any agent a library set. */
class UserAgentInterceptor(private val userAgent: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("User-Agent", userAgent).build())
}
