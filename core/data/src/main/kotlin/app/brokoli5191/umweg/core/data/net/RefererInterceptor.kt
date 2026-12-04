package app.brokoli5191.umweg.core.data.net

import okhttp3.Interceptor
import okhttp3.Response

/**
 * Sends the project page as `Referer`. The FOSSGIS servers ask apps for one where technically
 * possible (docs/DATA_SOURCES.md); it names the app, nothing about the user.
 */
class RefererInterceptor(private val referer: String) : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response =
        chain.proceed(chain.request().newBuilder().header("Referer", referer).build())
}
