package dz.bacprep.app

import android.app.Application

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Prefs.init(this)
        Repository.init(this)
    }
}
