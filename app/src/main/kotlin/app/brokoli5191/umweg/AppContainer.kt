package app.brokoli5191.umweg

import android.content.Context
import app.brokoli5191.umweg.core.data.net.UserAgentInterceptor
import app.brokoli5191.umweg.core.data.net.userAgent
import okhttp3.OkHttpClient
import app.brokoli5191.umweg.core.design.R as DesignR

/** Manual dependency injection: one instance per process, owned by [UmwegApplication]. */
class AppContainer(context: Context) {
    val userAgent: String = userAgent(
        appName = context.getString(DesignR.string.app_name),
        version = BuildConfig.VERSION_NAME,
        repoUrl = BuildConfig.REPO_URL,
    )

    /** Shared by every network client, including MapLibre's tile requests. */
    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(UserAgentInterceptor(userAgent))
        .build()
}
