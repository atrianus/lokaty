package pl.lokaty.engine

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.system.exitProcess

private var failures = 0
private fun check(name: String, expected: Any?, actual: Any?) {
    if (expected != actual) { failures++; println("BŁĄD $name: oczekiwano $expected, jest $actual") } else println("ok   $name")
}

private fun leg(id: String, start: String, end: String) =
    LockedLeg(id, LocalDate.parse(start), BigDecimal("1000.00"), BigDecimal("1030.00"), LocalDate.parse(end))

fun main() {
    val a = leg("a", "2026-09-10", "2026-12-10")
    fun r(today: String, days: Int = 3, sent: Set<String> = emptySet(), legs: List<LockedLeg> = listOf(a)) =
        Maturity.reminders(legs, LocalDate.parse(today), days, sent)
    check("za wcześnie (4 dni przy progu 3)", 0, r("2026-12-06").size)
    check("3 dni przed: SOON", ReminderStage.SOON, r("2026-12-07").single().stage)
    check("3 dni przed: licznik dni", 3L, r("2026-12-07").single().daysLeft)
    check("dzień końca: DUE", ReminderStage.DUE, r("2026-12-10").single().stage)
    check("2 dni po: DUE", -2L, r("2026-12-12").single().daysLeft)
    check("po 7 dniach koniec przypominania", 0, r("2026-12-18").size)
    check("tuż przed końcem okna", 1, r("2026-12-17").size)
    check("próg 7 dni", ReminderStage.SOON, r("2026-12-03", 7).single().stage)
    check("próg 1 dzień: 2 dni przed to jeszcze nie", 0, r("2026-12-08", 1).size)
    val soonKey = Maturity.key(a, ReminderStage.SOON)
    check("SOON już wysłane: nie powtarzamy", 0, r("2026-12-08", sent = setOf(soonKey)).size)
    check("po SOON przychodzi DUE", ReminderStage.DUE, r("2026-12-10", sent = setOf(soonKey)).single().stage)
    check("DUE wysłane: cisza", 0, r("2026-12-11", sent = setOf(Maturity.key(a, ReminderStage.DUE))).size)
    check("DUE wysłane: zaległe SOON nie wraca", 0, r("2026-12-09", sent = setOf(Maturity.key(a, ReminderStage.DUE))).size)
    val next = leg("b", "2026-12-10", "2027-03-10")
    check("kolejna lokata już założona: cisza", 0, r("2026-12-10", legs = listOf(a, next)).size)
    check("kolejna lokata trwa, ale jej koniec daleko", 0, r("2026-12-11", legs = listOf(a, next)).size)
    val parallel = leg("c", "2026-11-01", "2026-12-12")
    check("równoległe lokaty: sortowanie po końcu", listOf("a", "c"), r("2026-12-10", legs = listOf(parallel, a)).map { it.leg.offerId })
    check("brak lokat", 0, r("2026-12-10", legs = emptyList()).size)
    if (failures > 0) { println("Błędów: $failures"); exitProcess(1) } else println("Wszystko ok")
}
