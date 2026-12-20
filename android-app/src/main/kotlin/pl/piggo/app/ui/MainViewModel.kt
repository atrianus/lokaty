package pl.piggo.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.piggo.app.data.AppPrefs
import pl.piggo.app.data.DecisionEntity
import pl.piggo.app.data.HistoryEntity
import pl.piggo.app.data.LockedEntity
import pl.piggo.app.data.PlanJson
import pl.piggo.app.data.PlanLeg
import pl.piggo.app.data.lockKey
import pl.piggo.app.data.planFrom
import pl.lokaty.engine.PlanLifecycle
import pl.piggo.app.data.RejectedEntity
import pl.piggo.app.data.Repository
import pl.piggo.app.data.SettingsEntity
import pl.piggo.app.data.ThemeMode
import pl.piggo.app.data.UserPrefs
import pl.piggo.app.data.SnapshotSource
import pl.piggo.app.data.toSettings
import pl.piggo.app.work.DailyCheckScheduler
import pl.piggo.app.work.Notifier
import pl.lokaty.engine.BreakOption
import pl.lokaty.engine.LockedLeg
import pl.lokaty.engine.OptimizerResult
import pl.lokaty.engine.Snapshot
import pl.lokaty.engine.Strategy
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

data class UiState(
    val loading: Boolean = true,
    val settings: SettingsEntity = SettingsEntity(),
    val snapshot: Snapshot? = null,
    val source: SnapshotSource = SnapshotSource.SAMPLE,
    val snapshotNote: String? = null,
    val result: OptimizerResult? = null,
    val decision: DecisionEntity? = null,
    /** Trwające (jeszcze niezakończone) zawarte lokaty. */
    val locked: List<LockedLeg> = emptyList(),
    val breakOptions: List<BreakOption> = emptyList(),
    val holdValue: BigDecimal? = null,
    val advice: String? = null,
    val adviceIsBetter: Boolean = false,
    val settingsError: String? = null,
    /** Identyfikatory ofert wykluczonych ręcznie przez użytkownika. */
    val excluded: Set<String> = emptySet(),
    /** Jednorazowa informacja (np. wynik importu). */
    val notice: String? = null,
    /** Opcje samej aplikacji (wprowadzenie, powiadomienia, sieć, motyw). */
    val prefs: UserPrefs = UserPrefs(),
    /** Lokaty wybranej strategii ze szczegółami (panel „Strategia”); puste, gdy brak strategii albo zapis z dawnej wersji. */
    val plan: List<PlanLeg> = emptyList(),
    /** Klucze (oferta|start) lokat już zaznaczonych jako zawarte. */
    val lockedKeys: Set<String> = emptySet(),
    val history: List<HistoryEntity> = emptyList(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repository(app)
    private val appPrefs = AppPrefs(app)
    private val _state = MutableStateFlow(UiState(prefs = appPrefs.load()))
    val state: StateFlow<UiState> = _state

    /** Kolejne przeliczenia nie nakładają się: wolniejsze (z siecią) nie nadpisze nowszego wyniku starym stanem. */
    private val computeLock = Mutex()

    init {
        viewModelScope.launch {
            compute(fetch = false)
            compute(fetch = true)
        }
    }

    /** Przycisk „Sprawdź strategię teraz”: pobiera świeże oferty (jeśli jest sieć) i liczy strategie. */
    fun refresh() {
        viewModelScope.launch { compute(fetch = true) }
    }

    fun dismissNotice() {
        _state.update { it.copy(notice = null) }
    }

    private suspend fun compute(fetch: Boolean): Unit = computeLock.withLock {
        _state.update { it.copy(loading = true) }
        val next = withContext(Dispatchers.Default) {
            val settingsEntity = repo.settings()
            val settings = settingsEntity.toSettings()
            val loaded = if (fetch) repo.refreshSnapshot() else repo.loadSnapshot()
            val snapshot = loaded.snapshot
            val rejected = repo.rejected()
            val excluded = repo.excludedIds()
            val today = LocalDate.now()
            // Strategia zakończona ponad 30 dni temu przechodzi do historii (panel zostaje czysty).
            repo.archiveIfExpired(today)
            val decision = repo.decision()
            val base = repo.base(settings, repo.lockedLegs(), today)
            val result = repo.plan(snapshot, settings, base, rejected, excluded)
            var advice: String? = null
            var better = false
            if (decision != null) {
                val cmp = repo.check(snapshot, decision, settings, base, rejected, excluded).comparison
                when {
                    cmp == null -> advice = "Zatwierdzona strategia jest nadal najlepsza."
                    cmp.notify -> { advice = "Jest lepsza strategia: ${signedMoney(cmp.difference)} (powyżej progu powiadomienia)."; better = true }
                    cmp.belowThreshold -> { advice = "Jest nieco lepsza strategia: ${signedMoney(cmp.difference)} (poniżej progu powiadomienia)."; better = true }
                    else -> advice = "Zatwierdzona strategia jest nadal najlepsza."
                }
            }
            val horizonEnd = decision?.let { LocalDate.parse(it.horizonEnd) } ?: base.start.plusMonths(settings.horizonMonths.toLong())
            val hold = decision?.let { BigDecimal(it.finalValue) } ?: result.inHorizon.firstOrNull()?.finalValue
            val breaks = if (hold != null && base.locked.isNotEmpty()) repo.breakOptions(snapshot, base, hold, horizonEnd, settings, excluded) else emptyList()
            UiState(
                loading = false, settings = settingsEntity, snapshot = snapshot, source = loaded.source,
                snapshotNote = loaded.note, result = result, decision = decision, locked = base.locked,
                breakOptions = breaks, holdValue = hold, advice = advice, adviceIsBetter = better, excluded = excluded,
                plan = decision?.let { PlanJson.decode(it.planJson) } ?: emptyList(),
                lockedKeys = repo.lockedLegs().map { lockKey(it.offerId, it.start) }.toSet(),
                history = repo.history(),
            )
        }
        // Informacje jednorazowe i błąd formularza przeżywają przeliczenie.
        _state.update { next.copy(notice = it.notice, settingsError = null, prefs = it.prefs) }
    }

    private fun decisionOf(s: Strategy): DecisionEntity {
        val st = _state.value
        val today = LocalDate.now()
        return DecisionEntity(
            fingerprint = s.fingerprint,
            description = s.offerIds.joinToString(" → "),
            finalValue = s.finalValue.toPlainString(),
            capital = st.settings.capital,
            start = today.toString(),
            horizonEnd = today.plusMonths(st.settings.horizonMonths.toLong()).toString(),
            lastNotifiedDifference = null,
            approvedAt = today.toString(),
            planJson = PlanJson.encode(planFrom(s, st.snapshot)),
        )
    }

    /** Zapisuje nową decyzję; poprzednia, jeśli to inna strategia (inny łańcuch ofert), ląduje w historii jako zastąpiona. */
    private suspend fun replaceDecision(s: Strategy) {
        val old = repo.decision()
        val new = decisionOf(s)
        if (old != null && !PlanLifecycle.isSameChain(old.description, new.description)) {
            repo.archiveDecision(old, "Zastąpiona", LocalDate.now())
        }
        repo.saveDecision(new)
    }

    fun approve(s: Strategy) {
        viewModelScope.launch {
            replaceDecision(s)
            compute(fetch = false)
        }
    }

    /** „Zawarłem pierwszą lokatę”: zapisuje jej wynik jako zawarty i zatwierdza całą strategię. */
    fun lockFirstLeg(s: Strategy) {
        val leg = s.legs.firstOrNull() ?: return
        viewModelScope.launch {
            repo.addLocked(
                LockedEntity(
                    offerId = leg.offerId, start = leg.start.toString(), amount = leg.amount.toPlainString(),
                    payout = leg.result.payout.toPlainString(), availableDate = leg.result.availableDate.toString(),
                ),
            )
            replaceDecision(s)
            compute(fetch = false)
        }
    }

    /** Panel „Strategia”: zaznacza kolejną lokatę planu jako zawartą (wynik z planu, tak jak przy pierwszej lokacie). */
    fun lockPlanLeg(p: PlanLeg) {
        viewModelScope.launch {
            if (repo.lockedLegs().none { lockKey(it.offerId, it.start) == p.key }) {
                repo.addLocked(
                    LockedEntity(
                        offerId = p.offerId, start = p.start.toString(), amount = p.amount.toPlainString(),
                        payout = p.payout.toPlainString(), availableDate = p.availableDate.toString(),
                    ),
                )
            }
            compute(fetch = false)
            _state.update { it.copy(notice = "Zapisano jako zawartą. Przypomnę Ci przed końcem tej lokaty.") }
        }
    }

    fun resetDecision() {
        viewModelScope.launch {
            repo.decision()?.let { repo.archiveDecision(it, "Anulowana", LocalDate.now()) }
            repo.clearDecisionAndLocked()
            compute(fetch = false)
        }
    }

    fun reject(s: Strategy) {
        viewModelScope.launch {
            repo.reject(RejectedEntity(s.fingerprint, s.finalValue.toPlainString(), LocalDate.now().toString()))
            compute(fetch = false)
        }
    }

    /** Wyklucza ofertę ze strategii albo ją przywraca. Zawarte już lokaty nie są ruszane. */
    fun toggleExcluded(offerId: String) {
        viewModelScope.launch {
            val nowExcluded = offerId !in repo.excludedIds()
            repo.setExcluded(offerId, nowExcluded)
            compute(fetch = false)
            _state.update {
                it.copy(notice = if (nowExcluded) "Oferta wykluczona ze strategii. Możesz ją przywrócić na jej ekranie szczegółów." else "Oferta przywrócona do strategii.")
            }
        }
    }

    /** Przycisk testowy w ustawieniach: sprawdza, czy powiadomienia dochodzą na tym telefonie. */
    fun testNotification(permissionGranted: Boolean = true) {
        val ok = permissionGranted && Notifier.post(
            getApplication<Application>(), "Test powiadomień", "Tak będzie wyglądać powiadomienie o lepszej strategii.", test = true,
        )
        _state.update {
            it.copy(notice = if (ok) "Wysłano testowe powiadomienie." else "Brak zgody na powiadomienia. Włącz je dla aplikacji w ustawieniach systemu.")
        }
    }

    /** Zapisuje plan (kwota, czas lokowania, próg powiadomienia). Zwraca true, gdy dane były poprawne. */
    private suspend fun trySaveSettings(capital: String, threshold: String, horizonMonths: String, goalName: String, goalAmount: String): Boolean {
        val cap = capital.replace(',', '.').trim().toBigDecimalOrNull()
        val th = threshold.replace(',', '.').trim().toBigDecimalOrNull()
        val months = horizonMonths.trim().toIntOrNull()
        if (cap == null || th == null || months == null || cap.signum() <= 0 || th.signum() < 0 || months < 1 || months > 120) {
            _state.update { it.copy(settingsError = "Kwota do ulokowania musi być większa od zera, minimalny zysk nie może być ujemny, a czas lokowania to 1–120 miesięcy.") }
            return false
        }
        val goal = if (goalAmount.isBlank()) java.math.BigDecimal.ZERO else goalAmount.replace(',', '.').trim().toBigDecimalOrNull()
        if (goal == null || goal.signum() < 0) {
            _state.update { it.copy(settingsError = "Kwota celu musi być liczbą większą od zera albo pusta (bez celu).") }
            return false
        }
        repo.saveSettings(
            repo.settings().copy(
                capital = cap.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                thresholdPln = th.setScale(2, RoundingMode.HALF_UP).toPlainString(),
                horizonMonths = months,
                goalName = if (goal.signum() == 0) "" else goalName.trim().take(60),
                goalAmount = goal.setScale(2, RoundingMode.HALF_UP).toPlainString(),
            ),
        )
        return true
    }

    /** Zapisuje plan i przelicza strategie. [onSaved] wywoływane tylko po udanym zapisie (np. przejście do strategii). */
    fun saveSettings(capital: String, threshold: String, horizonMonths: String, goalName: String, goalAmount: String, onSaved: () -> Unit = {}) {
        viewModelScope.launch {
            if (!trySaveSettings(capital, threshold, horizonMonths, goalName, goalAmount)) return@launch
            compute(fetch = false)
            _state.update { it.copy(notice = "Plan zapisany. Strategie przeliczone.") }
            onSaved()
        }
    }

    /** Koniec wprowadzenia: zapisuje plan i dopiero wtedy pokazuje aplikację (ekran startowy to Strategie). */
    fun completeOnboarding(capital: String, threshold: String, horizonMonths: String, goalName: String, goalAmount: String) {
        viewModelScope.launch {
            if (!trySaveSettings(capital, threshold, horizonMonths, goalName, goalAmount)) return@launch
            setPrefs(_state.value.prefs.copy(onboarded = true))
            compute(fetch = false)
        }
    }

    fun showOnboardingAgain() = setPrefs(_state.value.prefs.copy(onboarded = false))

    private fun setPrefs(p: UserPrefs) {
        appPrefs.save(p)
        _state.update { it.copy(prefs = p, settingsError = null) }
    }

    fun setNotificationsEnabled(on: Boolean) = setPrefs(_state.value.prefs.copy(notificationsEnabled = on))

    fun setMaturityReminders(on: Boolean) = setPrefs(_state.value.prefs.copy(maturityReminders = on))

    fun setMaturityDaysBefore(days: Int) = setPrefs(_state.value.prefs.copy(maturityDaysBefore = days))

    fun setMultiLegNotify(on: Boolean) = setPrefs(_state.value.prefs.copy(multiLegNotify = on))

    fun setWifiOnly(on: Boolean) {
        setPrefs(_state.value.prefs.copy(wifiOnly = on))
        DailyCheckScheduler.schedule(getApplication<Application>(), on)
    }

    fun setTheme(mode: ThemeMode) = setPrefs(_state.value.prefs.copy(theme = mode))

    /** Usuwa wszystkie dane użytkownika z telefonu (plan wraca do wartości domyślnych) i pokazuje wprowadzenie od nowa. */
    fun deleteAllData() {
        viewModelScope.launch {
            repo.deleteAllUserData()
            setPrefs(_state.value.prefs.copy(onboarded = false))
            compute(fetch = false)
            _state.update { it.copy(notice = "Dane zostały usunięte z telefonu.") }
        }
    }

    fun exportTo(uri: Uri) {
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) {
                try {
                    val json = repo.exportJson()
                    getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
                        ?: return@withContext "Nie udało się zapisać pliku."
                    "Dane zapisane do pliku."
                } catch (e: Exception) {
                    "Nie udało się zapisać pliku."
                }
            }
            _state.update { it.copy(notice = msg) }
        }
    }

    /** Import zastępuje wszystkie dane użytkownika; przy błędzie nic się nie zmienia. */
    fun importFrom(uri: Uri) {
        viewModelScope.launch {
            val msg = withContext(Dispatchers.IO) {
                try {
                    val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use { it.readBytes() }
                        ?: return@withContext "Nie udało się odczytać pliku."
                    if (bytes.size > 1_000_000) return@withContext "Plik jest za duży na eksport z tej aplikacji."
                    repo.importJson(String(bytes, Charsets.UTF_8))
                    "Dane zostały zastąpione danymi z pliku."
                } catch (e: IllegalArgumentException) {
                    e.message ?: "Plik jest niepoprawny."
                } catch (e: Exception) {
                    "Nie udało się odczytać pliku."
                }
            }
            compute(fetch = false)
            _state.update { it.copy(notice = msg) }
        }
    }
}
