package pl.piggo.app.data

import android.content.Context
import pl.lokaty.engine.Advisor
import pl.lokaty.engine.BreakAnalysis
import pl.lokaty.engine.BreakOption
import pl.lokaty.engine.CheckResult
import pl.lokaty.engine.Exclusions
import pl.lokaty.engine.Limits
import pl.lokaty.engine.LockedLeg
import pl.lokaty.engine.Optimizer
import pl.lokaty.engine.OptimizerResult
import pl.lokaty.engine.PlanLifecycle
import pl.lokaty.engine.RejectedStrategy
import pl.lokaty.engine.SavedDecision
import pl.lokaty.engine.Snapshot
import pl.lokaty.engine.Strategy
import java.math.BigDecimal
import java.time.LocalDate

/** Ustawienia w typach domenowych (BigDecimal zamiast tekstu). */
data class Settings(
    val threshold: BigDecimal,
    val capital: BigDecimal,
    val horizonMonths: Int,
    val limits: Limits,
)

fun SettingsEntity.toSettings() = Settings(BigDecimal(thresholdPln), BigDecimal(capital), horizonMonths, Limits(maxLegs, maxGapDays, maxShown))

fun LockedEntity.toLeg() = LockedLeg(offerId, LocalDate.parse(start), BigDecimal(amount), BigDecimal(payout), LocalDate.parse(availableDate))

/** Punkt wyjścia dla optymalizatora: kapitał, nogi jeszcze trwające i data startu. Zakończone nogi są „rozliczone” (kapitał = ich wypłata). */
data class Base(val capital: BigDecimal, val locked: List<LockedLeg>, val start: LocalDate)

/**
 * Jedyne miejsce, które łączy bazę, migawkę ofert i silnik. Zegar (LocalDate.now) żyje tylko tutaj i w interfejsie:
 * silnik dostaje datę jako parametr.
 */
class Repository(private val context: Context) {
    private val database = AppDatabase.get(context)
    private val dao = database.dao()
    private val store = SnapshotStore(context)

    suspend fun settings(): SettingsEntity = dao.settings() ?: SettingsEntity().also { dao.saveSettings(it) }
    suspend fun saveSettings(s: SettingsEntity) = dao.saveSettings(s)
    suspend fun decision(): DecisionEntity? = dao.decision()
    suspend fun saveDecision(d: DecisionEntity) = dao.saveDecision(d)
    suspend fun history(): List<HistoryEntity> = dao.history()

    /** Przenosi strategię do historii (z wypłatą ostatniej zawartej lokaty, jeśli jest zapisana). Decyzji nie kasuje. */
    suspend fun archiveDecision(d: DecisionEntity, status: String, today: LocalDate) {
        val plan = PlanJson.decode(d.planJson)
        val locked = dao.lockedLegs()
        val actual = plan.lastOrNull()?.let { last -> locked.firstOrNull { lockKey(it.offerId, it.start) == last.key }?.payout }
        val end = PlanLifecycle.end(plan.map { it.availableDate }, LocalDate.parse(d.horizonEnd))
        dao.addHistory(
            HistoryEntity(
                status = status, archivedAt = today.toString(), capital = d.capital, start = plan.minOfOrNull { it.start }?.toString() ?: d.start,
                end = end.toString(), plannedValue = d.finalValue, actualValue = actual, description = d.description, planJson = d.planJson,
            ),
        )
    }

    /** Strategia, która skończyła się ponad 30 dni temu, trafia do historii. Zwraca true, jeśli coś przeniesiono. */
    suspend fun archiveIfExpired(today: LocalDate): Boolean {
        val d = dao.decision() ?: return false
        val plan = PlanJson.decode(d.planJson)
        val end = PlanLifecycle.end(plan.map { it.availableDate }, LocalDate.parse(d.horizonEnd))
        if (!PlanLifecycle.shouldArchive(end, today)) return false
        archiveDecision(d, "Zakończona", today)
        dao.clearDecision()
        return true
    }
    suspend fun rejected(): List<RejectedEntity> = dao.rejected()
    suspend fun reject(r: RejectedEntity) = dao.reject(r)
    suspend fun lockedLegs(): List<LockedEntity> = dao.lockedLegs()
    suspend fun addLocked(l: LockedEntity) = dao.addLocked(l)

    /** Identyfikatory ofert wykluczonych ręcznie przez użytkownika. */
    suspend fun excludedIds(): Set<String> = dao.excluded().map { it.offerId }.toSet()
    suspend fun setExcluded(offerId: String, excluded: Boolean) {
        if (excluded) dao.exclude(ExcludedEntity(offerId, LocalDate.now().toString())) else dao.include(offerId)
    }

    /** Kasuje zatwierdzoną strategię i zawarte lokaty (ustawienia i odrzucone zostają). */
    suspend fun clearDecisionAndLocked() {
        dao.clearDecision(); dao.clearLocked()
    }

    /** Usuwa wszystko, co użytkownik wprowadził (ustawienia wracają do domyślnych). */
    suspend fun deleteAllUserData() = database.replaceAll(SettingsEntity(), null, emptyList(), emptyList(), emptyList())

    suspend fun exportJson(): String = Backup.export(UserData(settings(), decision(), lockedLegs(), rejected(), dao.excluded(), dao.history()))

    /** Import zastępuje wszystkie dane użytkownika. Rzuca IllegalArgumentException (bez zmian w bazie), gdy plik jest niepoprawny. */
    suspend fun importJson(text: String) {
        val d = Backup.parse(text)
        database.replaceAll(d.settings, d.decision, d.locked, d.rejected, d.excluded, d.history)
    }

    /** Migawka z pamięci podręcznej lub przykładowa (bez sieci, szybko). */
    fun loadSnapshot(): LoadedSnapshot = store.loadCached()

    /** Próba pobrania świeżej migawki z sieci (wywoływać poza głównym wątkiem). */
    fun refreshSnapshot(): LoadedSnapshot = store.refresh()

    /** Nogi zakończone przed `today` są rozliczone: kapitał to wypłata ostatniej z nich, a lista zawartych zaczyna się od nowa. */
    fun base(settings: Settings, locked: List<LockedEntity>, today: LocalDate): Base {
        val legs = locked.map { it.toLeg() }
        if (legs.isEmpty()) return Base(settings.capital, emptyList(), today)
        val last = legs.maxBy { it.availableDate }
        if (last.availableDate <= today) return Base(last.payout, emptyList(), today)
        val running = legs.filter { it.availableDate > today }
        return Base(settings.capital, running, today)
    }

    fun plan(snapshot: Snapshot, s: Settings, base: Base, rejected: List<RejectedEntity>, excluded: Set<String>): OptimizerResult {
        val rej = rejected.associate { it.fingerprint to BigDecimal(it.valueAtRejection) }
        return Optimizer.optimize(
            Exclusions.available(snapshot.offers, excluded), base.capital, base.start, base.start.plusMonths(s.horizonMonths.toLong()), s.limits,
            locked = base.locked,
            isRejected = { st: Strategy -> rej[st.fingerprint]?.let { st.finalValue < it + s.threshold } ?: false },
        )
    }

    fun check(snapshot: Snapshot, d: DecisionEntity, s: Settings, base: Base, rejected: List<RejectedEntity>, excluded: Set<String>): CheckResult {
        val decision = SavedDecision(
            d.fingerprint, base.locked, BigDecimal(d.finalValue), base.capital,
            base.start, LocalDate.parse(d.horizonEnd), d.lastNotifiedDifference?.let { BigDecimal(it) }, d.lastNotifiedFingerprint,
        )
        return Advisor.check(Exclusions.available(snapshot.offers, excluded), decision, s.threshold, rejected.map { RejectedStrategy(it.fingerprint, BigDecimal(it.valueAtRejection)) }, s.limits)
    }

    /** Informacyjna analiza zerwania każdej trwającej lokaty (bez rekomendacji). */
    fun breakOptions(snapshot: Snapshot, base: Base, holdValue: BigDecimal, horizonEnd: LocalDate, s: Settings, excluded: Set<String>): List<BreakOption> {
        // Oferta już zawartej lokaty musi zostać w danych (potrzebne jej warunki), nawet jeśli została wykluczona.
        val offers = Exclusions.available(snapshot.offers, excluded, keep = base.locked.map { it.offerId }.toSet())
        return base.locked.mapNotNull { BreakAnalysis.analyze(offers, it, base.start, holdValue, horizonEnd, s.limits) }
    }
}
