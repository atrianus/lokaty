package pl.lokaty.app

import android.app.Application
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import pl.lokaty.app.work.DailyCheckWorker
import java.util.concurrent.TimeUnit

class LokatyApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Raz na dobę, tylko z dostępem do sieci (żeby pobrać świeże oferty). UPDATE zmienia warunki istniejącego zadania
        // (po aktualizacji aplikacji) bez zerowania jego terminu.
        val request = PeriodicWorkRequestBuilder<DailyCheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("daily-check", ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
