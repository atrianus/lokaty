package pl.piggo.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import pl.piggo.app.data.AppPrefs
import pl.piggo.app.data.Repository
import pl.piggo.app.data.toSettings
import pl.piggo.app.data.toLeg
import pl.piggo.app.ui.date
import pl.piggo.app.ui.money
import pl.lokaty.engine.Maturity
import pl.lokaty.engine.MaturityReminder
import pl.lokaty.engine.ReminderStage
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
        // Świeże oferty (jeśli jest sieć); przy błędzie zostają dane zapisane wcześniej.
        val snapshot = repo.refreshSnapshot().snapshot
        remindAboutMaturity(repo, prefs, snapshot)
        repo.archiveIfExpired(java.time.LocalDate.now())
        val decision = repo.decision() ?: return Result.success()
        val stored = repo.settings().toSettings()
        // Opcja „tylko pojedyncza lokata": do powiadomień szukamy strategii z jednej lokaty (plan i ekran główny zostają bez zmian).
        val settings = if (prefs.multiLegNotify) stored else stored.copy(limits = stored.limits.copy(maxLegs = 1))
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

    /** Przypomnienie o lokatach, które kończą się niedługo albo właśnie się skończyły (jedno zbiorcze powiadomienie na dobę). */
    private suspend fun remindAboutMaturity(repo: Repository, prefs: pl.piggo.app.data.UserPrefs, snapshot: pl.lokaty.engine.Snapshot) {
        if (!prefs.maturityReminders) return
        val store = AppPrefs(applicationContext)
        val legs = repo.lockedLegs().map { it.toLeg() }
        val due = Maturity.reminders(legs, java.time.LocalDate.now(), prefs.maturityDaysBefore, store.sentReminders())
        if (due.isEmpty()) return
        fun label(r: MaturityReminder): String {
            val offer = snapshot.offers.firstOrNull { it.id == r.leg.offerId }
            val bank = offer?.let { o -> snapshot.banks.firstOrNull { it.id == o.bankId }?.name } ?: "lokata"
            val kiedy = when {
                r.daysLeft > 1L -> "za ${r.daysLeft} dni"
                r.daysLeft == 1L -> "jutro"
                r.daysLeft == 0L -> "dziś"
                else -> date(r.leg.availableDate)
            }
            return "$bank: $kiedy (wypłata ${money(r.leg.payout)})"
        }
        val ending = due.filter { it.stage == ReminderStage.SOON }
        val over = due.filter { it.stage == ReminderStage.DUE }
        val title = if (over.isNotEmpty()) "Lokata się skończyła: czas założyć kolejną" else "Lokata kończy się wkrótce"
        val body = buildString {
            if (over.isNotEmpty()) append("Do wykorzystania: ").append(over.joinToString("; ") { label(it) }).append(". ")
            if (ending.isNotEmpty()) append("Kończą się: ").append(ending.joinToString("; ") { label(it) }).append(". ")
            append("Otwórz Piggo, żeby zobaczyć najlepszą strategię na nowe środki.")
        }
        // Zapamiętujemy tylko wysłane powiadomienie: bez zgody systemowej spróbujemy ponownie następnego dnia.
        if (Notifier.post(applicationContext, title, body, id = Notifier.ID_MATURITY)) store.markReminderSent(due.map { it.key })
    }
}
