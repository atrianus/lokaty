package pl.lokaty.engine

import java.math.BigDecimal
import java.time.LocalDate
import kotlin.system.exitProcess

/**
 * Kontrola krzyżowa: wartości policzone niezależnie (Python, Decimal: odsetki actual/365 zaokrąglone half-up do grosza,
 * podatek 19% w górę do grosza wg art. 63 § 1a Ordynacji) dla stawek prawdziwych ofert z migawki z 27.11.2026.
 * To nie jest porównanie z kalkulatorem banku: założenie actual/365 trzeba potwierdzić w regulaminach (punkt 5 planu).
 */
private var failures = 0
private fun check(name: String, expected: Any?, actual: Any?) {
    if (expected != actual) { failures++; println("BŁĄD $name: oczekiwano $expected, jest $actual") } else println("ok   $name")
}

private data class Case(val name: String, val amount: String, val rate: String, val months: Int?, val days: Int?,
                        val maturity: String, val gross: String, val tax: String, val payout: String)

fun main() {
    val start = LocalDate.of(2026, 12, 1)
    val cases = listOf(
        Case("Alior 92 dni 3,60%", "10000", "3.60", null, 92, "2027-03-03", "90.74", "17.25", "10073.49"),
        Case("PKO 3 mies. 3,30%", "10000", "3.30", 3, null, "2027-03-01", "81.37", "15.47", "10065.90"),
        Case("PKO 6 mies. 3,40%", "25000", "3.40", 6, null, "2027-06-01", "423.84", "80.53", "25343.31"),
        Case("mBank 3 mies. 3,40%", "10000", "3.40", 3, null, "2027-03-01", "83.84", "15.93", "10067.91"),
        Case("VeloBank 6 mies. 3,50%", "50000", "3.50", 6, null, "2027-06-01", "872.60", "165.80", "50706.80"),
        Case("Pekao Lokuj z nami VII 4,20%", "5000", "4.20", 3, null, "2027-03-01", "51.78", "9.84", "5041.94"),
        Case("Erste Lokata dla młodych 5%", "2000", "5.00", 2, null, "2027-02-01", "16.99", "3.23", "2013.76"),
    )
    for (c in cases) {
        val offer = Offer(
            InterestType.AT_MATURITY, BigDecimal(c.rate), c.months ?: c.days!!, if (c.months != null) TermUnit.MONTHS else TermUnit.DAYS,
            dayCount = DayCount.ACTUAL_365, taxTiming = TaxTiming.AT_END,
        )
        val r = Interest.calculate(offer, BigDecimal(c.amount), start, Scenario.ToMaturity).result!!
        check("${c.name}: zapadalność", c.maturity, r.maturityDate.toString())
        check("${c.name}: odsetki brutto", c.gross, r.interestGross.toPlainString())
        check("${c.name}: podatek", c.tax, r.tax.toPlainString())
        check("${c.name}: wypłata", BigDecimal(c.payout).setScale(2).toPlainString(), r.payout.toPlainString())
    }

    // Podatek: zawsze w górę do grosza (art. 63 § 1a), nigdy do pełnych złotych.
    check("podatek od 0,01 zł to 0,01 zł", "0.01", Interest.tax(BigDecimal("0.01")).toPlainString())
    check("podatek od 10,00 zł to 1,90 zł (bez zaokrąglenia w górę)", "1.90", Interest.tax(BigDecimal("10.00")).toPlainString())
    check("podatek od 10,01 zł: 1,9019 → 1,91 zł", "1.91", Interest.tax(BigDecimal("10.01")).toPlainString())

    // Dni robocze i święta w okresie, w którym wygasają pierwsze oferty z migawki.
    check("Wigilia 2026 jest wolna", false, Calendar.isBusinessDay(LocalDate.of(2026, 12, 24)))
    check("2.01.2027 (sobota) to nie dzień roboczy, kolejny po 31.12.2026 to 4.01.2027",
        LocalDate.of(2027, 1, 4), Calendar.nextBusinessDay(LocalDate.of(2026, 12, 31)))
    check("Poniedziałek Wielkanocny 2027 (29.03) jest wolny", false, Calendar.isBusinessDay(LocalDate.of(2027, 3, 29)))
    check("Boże Ciało 2027 (27.05) jest wolne", false, Calendar.isBusinessDay(LocalDate.of(2027, 5, 27)))
    check("Zielone Świątki 2027 (16.05) to niedziela", false, Calendar.isBusinessDay(LocalDate.of(2027, 5, 16)))
    check("dostępność po 1.03.2027 (poniedziałek) to wtorek 2.03.2027", LocalDate.of(2027, 3, 2), Calendar.nextBusinessDay(LocalDate.of(2027, 3, 1)))

    println(if (failures == 0) "WSZYSTKIE OK" else "BŁĘDY: $failures")
    if (failures > 0) exitProcess(1)
}
