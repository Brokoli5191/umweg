package app.brokoli5191.umweg

import android.app.Application
import app.brokoli5191.umweg.core.design.map.MapSetup

class UmwegApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        MapSetup.init(this, container.httpClient)
    }
}
