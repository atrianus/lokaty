package pl.lokaty.engine

import java.time.LocalDate
import kotlin.system.exitProcess

private var failures = 0
private fun check(name: String, expected: Any?, actual: Any?) {
    if (expected != actual) { failures++; println("BŁĄD $name: oczekiwano $expected, jest $actual") } else println("ok   $name")
}

private fun d(s: String) = LocalDate.parse(s)

fun main() {
    val start = d("2026-12-01"); val end = d("2027-03-01")
    check("koniec = najpóźniejsza lokata", end, PlanLifecycle.end(listOf(d("2027-01-01"), end, d("2026-12-20")), d("2030-01-01")))
    check("koniec bez lokat = horyzont", d("2030-01-01"), PlanLifecycle.end(emptyList(), d("2030-01-01")))
    check("przed startem", PlanPhase.UPCOMING, PlanLifecycle.phase(start, end, d("2026-11-30")))
    check("w dniu startu trwa", PlanPhase.RUNNING, PlanLifecycle.phase(start, end, start))
    check("dzień przed końcem trwa", PlanPhase.RUNNING, PlanLifecycle.phase(start, end, d("2027-02-28")))
    check("w dniu końca zakończona", PlanPhase.FINISHED, PlanLifecycle.phase(start, end, end))
    check("koniec + 29 dni: zostaje", false, PlanLifecycle.shouldArchive(end, d("2027-03-30")))
    check("koniec + 30 dni: jeszcze zostaje", false, PlanLifecycle.shouldArchive(end, d("2027-03-31")))
    check("koniec + 31 dni: do historii", true, PlanLifecycle.shouldArchive(end, d("2027-04-01")))
    check("przed końcem nie archiwizuj", false, PlanLifecycle.shouldArchive(end, d("2027-02-01")))
    check("dni do usunięcia w dniu końca", 30L, PlanLifecycle.daysUntilRemoval(end, end))
    check("dni do usunięcia ostatniego dnia", 0L, PlanLifecycle.daysUntilRemoval(end, d("2027-03-31")))
    check("postęp przed startem", 0f, PlanLifecycle.progress(start, end, d("2026-11-01")))
    check("postęp po końcu", 1f, PlanLifecycle.progress(start, end, d("2027-06-01")))
    check("postęp w połowie", 0.5f, PlanLifecycle.progress(d("2026-12-01"), d("2026-12-11"), d("2026-12-06")))
    check("zerowy okres w przyszłości", 0f, PlanLifecycle.progress(end, end, d("2027-01-01")))
    check("ten sam łańcuch", true, PlanLifecycle.isSameChain("a/1 → b/2", "a/1 → b/2"))
    check("inna strategia", false, PlanLifecycle.isSameChain("a/1 → b/2", "a/1 → c/3"))

    val full = HowTo.steps("Bank X", "Lokata Y", "10 000,00 zł", "5,00%", "3 mies.", "1.03.2027", listOf("new_funds_only", "account_required"), false, true)
    check("kroki: nowe środki", true, full.any { "nowych środków" in it })
    check("kroki: konto", true, full.any { "wymaga konta" in it })
    check("kroki: liczby w instrukcji", true, full.any { "10 000,00 zł" in it && "5,00%" in it && "3 mies." in it })
    check("kroki: przycisk oferty", true, full.any { "Otwórz stronę oferty" in it })
    check("kroki: ostatni to zaznaczenie zawarcia", true, "Zawarłem tę lokatę" in full.last())
    val later = HowTo.steps("Bank X", "Lokata Y", "1,00 zł", "1,00%", "1 mies.", "1.03.2027", emptyList(), true, false)
    check("kroki: czekanie na poprzednią", true, "Poczekaj" in later.first() && "1.03.2027" in later.first())
    check("kroki: bez adresu szukaj w banku", true, later.any { "Znajdź w banku" in it })
    check("kroki: bez warunków mniej kroków", true, later.size < full.size + 1 && later.none { "nowych klientów" in it })
    if (failures > 0) { println("Błędów: $failures"); exitProcess(1) } else println("Wszystko ok")
}
