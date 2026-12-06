package pl.lokaty.engine

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.system.exitProcess

private var failures = 0
private fun check(name: String, expected: Any?, actual: Any?) {
    if (expected != actual) { failures++; println("BŁĄD $name: oczekiwano $expected, jest $actual") } else println("ok   $name")
}

private fun ref(id: String, verified: String?) = OfferRef(
    id, id.substringBefore('/'),
    Offer(InterestType.AT_MATURITY, BigDecimal("3.00"), 3, TermUnit.MONTHS, dayCount = DayCount.ACTUAL_365),
    LocalDate.of(2026, 11, 1), null, lastVerifiedAt = verified)

fun main() {
    val today = LocalDate.of(2026, 12, 10)
    check("wiek z daty", 5L, Freshness.ageDays("2026-12-05", today))
    check("wiek ze znacznika czasu", 5L, Freshness.ageDays("2026-12-05T23:59:59Z", today))
    check("brak daty", null, Freshness.ageDays(null, today))
    check("śmieci zamiast daty", null, Freshness.ageDays("wczoraj", today))
    check("7 dni to jeszcze świeża", false, Freshness.isStale("2026-12-03T10:00:00Z", today))
    check("8 dni to już nieświeża", true, Freshness.isStale("2026-12-02T10:00:00Z", today))
    check("brak daty to nieświeża", true, Freshness.isStale(null, today))
    check("data z przyszłości nie jest nieświeża", false, Freshness.isStale("2026-12-12", today))
    val offers = listOf(ref("a/x", "2026-12-09"), ref("b/y", "2026-11-01"), ref("c/z", null))
    check("lista nieświeżych w kolejności i bez powtórzeń", listOf("c/z", "b/y"), Freshness.staleOffers(offers, listOf("c/z", "a/x", "b/y", "c/z", "nie-ma/takiej"), today).map { it.id })
    if (failures > 0) { println("Niezaliczone: $failures"); exitProcess(1) }
    println("Wszystkie testy świeżości przeszły.")
}
