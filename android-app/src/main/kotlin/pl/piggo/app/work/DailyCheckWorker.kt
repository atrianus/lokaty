package pl.piggo.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import pl.piggo.app.data.AppPrefs
import pl.piggo.app.data.Repository
import pl.piggo.app.data.toSettings
import pl.piggo.app.ui.money
import pl.lokaty.engine.Freshness

/**
 * Codzienna kontrola w tle: najlepsza strategia z bieżących ofert (bez ofert wykluczonych ręcznie) kontra zatwierdzona decyzja.
 * Dane zostają na telefonie. Powiadomienie: raz na strategię, kolejne dopiero po wzroście przewagi o następny próg.
 */
class DailyCheckWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val repo = Repository(applicationContext)
        // Wyłączone w Opcjach: nie pobieramy ofert w tle i nie wysyłamy powiadomień (dane odświeżą się po otwarciu aplikacji).
        val prefs = AppPrefs(applicationContext).load()
        if (!prefs.notificationsEnabled) return Result.success()
        val decision = repo.decision() ?: return Result.success()
        val stored = repo.settings().toSettings()
        // Opcja „tylko pojedyncza lokata": do powiadomień szukamy strategii z jednej lokaty (plan i ekran główny zostają bez zmian).
        val settings = if (prefs.multiLegNotify) stored else stored.copy(limits = stored.limits.copy(maxLegs = 1))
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
