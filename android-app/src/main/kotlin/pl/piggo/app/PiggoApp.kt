package pl.piggo.app

import android.app.Application
import pl.piggo.app.data.AppPrefs
import pl.piggo.app.work.DailyCheckScheduler

class PiggoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        DailyCheckScheduler.schedule(this, AppPrefs(this).load().wifiOnly)
    }
}
