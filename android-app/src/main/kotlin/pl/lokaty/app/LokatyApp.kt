package pl.lokaty.app

import android.app.Application
import pl.lokaty.app.data.AppPrefs
import pl.lokaty.app.work.DailyCheckScheduler

class LokatyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DailyCheckScheduler.schedule(this, AppPrefs(this).load().wifiOnly)
    }
}
