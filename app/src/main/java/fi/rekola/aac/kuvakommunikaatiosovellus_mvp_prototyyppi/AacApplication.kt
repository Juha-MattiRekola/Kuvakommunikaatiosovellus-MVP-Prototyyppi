package fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi

import android.app.Application
import fi.rekola.aac.kuvakommunikaatiosovellus_mvp_prototyyppi.di.AppContainer

class AacApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
