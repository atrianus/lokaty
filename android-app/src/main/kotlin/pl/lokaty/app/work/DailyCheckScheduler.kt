package pl.lokaty.app.work

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object DailyCheckScheduler {
    /**
     * Raz na dobę, tylko z dostępem do sieci (żeby pobrać świeże oferty); opcjonalnie tylko przez Wi‑Fi (sieć nieodpłatna).
     * UPDATE zmienia warunki istniejącego zadania bez zerowania jego terminu.
     */
    fun schedule(context: Context, wifiOnly: Boolean) {
        val network = if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED
        val request = PeriodicWorkRequestBuilder<DailyCheckWorker>(1, TimeUnit.DAYS)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(network).build())
            .build()
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("daily-check", ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}
