package pl.lokaty.engine

import java.time.LocalDate

/**
 * Świeżość danych oferty: kiedy ostatnio potwierdzono jej stawkę na stronie banku.
 * Oferta bez daty weryfikacji albo niepotwierdzana dłużej niż STALE_DAYS jest „nieświeża”: aplikacja ostrzega, żeby sprawdzić stawkę w banku.
 */
object Freshness {
    const val STALE_DAYS = 7L

    /** Wiek weryfikacji w dniach (null: brak albo niepoprawna data). Przyjmuje „2026-12-05” i „2026-12-05T14:30:00Z”. */
    fun ageDays(lastVerifiedAt: String?, today: LocalDate): Long? {
        val d = runCatching { LocalDate.parse(lastVerifiedAt!!.take(10)) }.getOrNull() ?: return null
        return java.time.temporal.ChronoUnit.DAYS.between(d, today)
    }

    fun isStale(lastVerifiedAt: String?, today: LocalDate): Boolean = (ageDays(lastVerifiedAt, today) ?: Long.MAX_VALUE) > STALE_DAYS

    /** Oferty z podanych identyfikatorów, które są nieświeże (w kolejności identyfikatorów, bez powtórzeń). */
    fun staleOffers(offers: List<OfferRef>, ids: Collection<String>, today: LocalDate): List<OfferRef> {
        val byId = offers.associateBy { it.id }
        return ids.distinct().mapNotNull { byId[it] }.filter { isStale(it.lastVerifiedAt, today) }
    }
}
