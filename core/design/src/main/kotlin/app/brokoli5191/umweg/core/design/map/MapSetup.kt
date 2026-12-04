package app.brokoli5191.umweg.core.design.map

import android.content.Context
import okhttp3.Call
import org.maplibre.android.MapLibre
import org.maplibre.android.module.http.HttpRequestUtil

/** One-time MapLibre setup. Call from `Application.onCreate`. */
object MapSetup {
    /**
     * Initializes MapLibre and routes its tile, style and glyph requests through
     * [httpClient], which sets the app's User-Agent.
     */
    fun init(context: Context, httpClient: Call.Factory) {
        MapLibre.getInstance(context.applicationContext)
        HttpRequestUtil.setOkHttpClient(httpClient)
    }
}
