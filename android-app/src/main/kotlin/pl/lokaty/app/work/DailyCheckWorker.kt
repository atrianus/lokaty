package pl.lokaty.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import pl.lokaty.app.data.AppPrefs
import pl.lokaty.app.data.Repository
import pl.lokaty.app.data.toSettings
import pl.lokaty.app.ui.money
import pl.lokaty.engine.Freshness

/**
 * Codzienna kontrola w tle: najlepsza strategia z bieżących ofert (bez ofert wykluczonych ręcznie) kontra zatwierdzona decyzja.
 * Dane zostają na telefonie. Powiadomienie: raz na strategię, kolejne dopiero po wzroście przewagi o następny próg.
 */
class DailyCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = Repository(applicationContext)
        // Wyłączone w Opcjach: nie pobieramy ofert w tle i nie wysyłamy powiadomień (dane odświeżą się po otwarciu aplikacji).
        if (!AppPrefs(applicationContext).load().notificationsEnabled) return Result.success()
        val decision = repo.decision() ?: return Result.success()
        val settings = repo.settings().toSettings()
        // Świeże oferty (jeśli jest sieć); przy błędzie zostają dane zapisane wcześniej.
        val snapshot = repo.refreshSnapshot().snapshot
        val base = repo.base(settings, repo.lockedLegs(), java.time.LocalDate.now())
        val check = repo.check(snapshot, decision, settings, base, repo.rejected(), repo.excludedIds())
        val comparison = check.comparison
        val best = check.best
        if (check.notify && comparison != null && best != null) {
            // Przed powiadomieniem: oferty, których stawki dawno nie potwierdzono, dostają prośbę o sprawdzenie w banku.
            val stale = Freshness.staleOffers(snapshot.offers, best.legs.map { it.offerId }, java.time.LocalDate.now())
            val staleNote = if (stale.isEmpty()) "" else " Stawki części ofert nie były potwierdzane od ponad ${Freshness.STALE_DAYS} dni, sprawdź je w banku."
            val posted = Notifier.post(
                applicationContext,
                "Jest lepsza strategia: ${money(comparison.difference)} więcej",
                "Wartość na końcu: ${money(best.finalValue)} wobec ${money(java.math.BigDecimal(decision.finalValue))} w Twojej strategii. " +
                    "Otwórz aplikację, żeby zobaczyć propozycję.$staleNote",
            )
            // Zapamiętujemy tylko wysłane powiadomienie: bez zgody systemowej spróbujemy ponownie następnego dnia.
            if (posted) {
                repo.saveDecision(
                    decision.copy(
                        lastNotifiedDifference = comparison.difference.toPlainString(),
                        lastNotifiedFingerprint = best.fingerprint,
                    ),
                )
            }
        }
        return Result.success()
    }
}
