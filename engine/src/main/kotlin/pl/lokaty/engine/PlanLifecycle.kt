package pl.lokaty.engine

import java.time.LocalDate
import java.time.temporal.ChronoUnit

enum class PlanPhase { UPCOMING, RUNNING, FINISHED }

/**
 * Cykl życia wybranej strategii w panelu „Strategia”: zostaje do zastąpienia nową albo do KEEP_DAYS dni po zakończeniu,
 * potem trafia do historii. Czysta logika: dostaje daty, nie czyta zegara.
 */
object PlanLifecycle {
    const val KEEP_DAYS = 30L

    /** Koniec strategii: najpóźniejsza data dostępności środków z lokat; bez lokat horyzont planu. */
    fun end(legEnds: List<LocalDate>, fallback: LocalDate): LocalDate = legEnds.maxOrNull() ?: fallback

    fun phase(start: LocalDate, end: LocalDate, today: LocalDate): PlanPhase = when {
        today.isBefore(start) -> PlanPhase.UPCOMING
        today.isBefore(end) -> PlanPhase.RUNNING
        else -> PlanPhase.FINISHED
    }

    /** Przenieść do historii dopiero PO upływie KEEP_DAYS (w dniu końca + 30 strategia jeszcze jest w panelu). */
    fun shouldArchive(end: LocalDate, today: LocalDate): Boolean = today.isAfter(end.plusDays(KEEP_DAYS))

    /** Ile dni jeszcze strategia zostanie w panelu po zakończeniu (0 w ostatnim dniu). */
    fun daysUntilRemoval(end: LocalDate, today: LocalDate): Long = ChronoUnit.DAYS.between(today, end.plusDays(KEEP_DAYS))

    /** Postęp 0..1 między startem a końcem. */
    fun progress(start: LocalDate, end: LocalDate, today: LocalDate): Float {
        val total = ChronoUnit.DAYS.between(start, end)
        if (total <= 0) return if (today.isBefore(end)) 0f else 1f
        val done = ChronoUnit.DAYS.between(start, today).coerceIn(0, total)
        return done.toFloat() / total.toFloat()
    }

    /** Ta sama strategia (kolejne zawarte lokaty tego samego łańcucha ofert) nie zastępuje poprzedniej. */
    fun isSameChain(oldDescription: String, newDescription: String): Boolean = oldDescription == newDescription
}
