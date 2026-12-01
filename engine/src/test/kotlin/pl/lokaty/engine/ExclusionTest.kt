package pl.lokaty.engine

import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import kotlin.system.exitProcess

private var failures = 0
private fun check(name: String, expected: Any?, actual: Any?) {
    if (expected != actual) { failures++; println("BŁĄD $name: oczekiwano $expected, jest $actual") } else println("ok   $name")
}

private fun ref(id: String, rate: String, months: Int = 3) = OfferRef(
    id, id.substringBefore('/'),
    Offer(InterestType.AT_MATURITY, BigDecimal(rate), months, TermUnit.MONTHS, dayCount = DayCount.ACTUAL_365),
    LocalDate.of(2026, 11, 1), LocalDate.of(2027, 12, 31))

fun main(args: Array<String>) {
    val start = LocalDate.of(2026, 11, 16); val horizon = LocalDate.of(2027, 6, 30); val cap = BigDecimal("10000.00")
    val a = ref("bank-a/a-3m", "5.00")
    val b = ref("bank-b/b-3m", "9.00")
    val all = listOf(a, b)

    // --- Filtr ---
    check("wykluczanie: pusty zbiór nic nie zmienia", all, Exclusions.available(all, emptySet()))
    check("wykluczanie: oferta znika", listOf("bank-a/a-3m"), Exclusions.available(all, setOf("bank-b/b-3m")).map { it.id })
    check("wykluczanie: nieznany identyfikator nie szkodzi", all.map { it.id }, Exclusions.available(all, setOf("nie-ma/takiej")).map { it.id })
    check("wykluczanie: keep zostawia ofertę do analizy zerwania", all.map { it.id }, Exclusions.available(all, setOf("bank-b/b-3m"), keep = setOf("bank-b/b-3m")).map { it.id })

    // --- Wpływ na strategie ---
    val withB = Optimizer.optimize(all, cap, start, horizon).inHorizon.first()
    check("bez wykluczeń najlepsza strategia zaczyna od oferty B", "bank-b/b-3m", withB.legs.first().offerId)
    val withoutB = Optimizer.optimize(Exclusions.available(all, setOf("bank-b/b-3m")), cap, start, horizon)
    check("po wykluczeniu B żadna strategia jej nie zawiera", false, withoutB.inHorizon.any { s -> s.offerIds.contains("bank-b/b-3m") })
    check("po wykluczeniu B zostaje strategia z A", true, withoutB.inHorizon.isNotEmpty())
    val noneLeft = Optimizer.optimize(Exclusions.available(all, setOf("bank-a/a-3m", "bank-b/b-3m")), cap, start, horizon)
    check("po wykluczeniu wszystkich brak strategii", 0, noneLeft.inHorizon.size)

    // Zawarta lokata w wykluczonej ofercie nadal liczy się w strategii (jest już w banku).
    val r = Interest.calculate(b.offer, cap, start, Scenario.ToMaturity).result!!
    val locked = LockedLeg(b.id, start, cap, r.payout, r.availableDate)
    val withLocked = Optimizer.optimize(Exclusions.available(all, setOf("bank-b/b-3m")), cap, start, horizon, locked = listOf(locked))
    check("zawarta lokata w wykluczonej ofercie zostaje w strategii", true,
        withLocked.inHorizon.all { it.lockedLegs.map { l -> l.offerId } == listOf("bank-b/b-3m") })

    // --- Powiadomienia: jedno na strategię ---
    val saved = Optimizer.optimize(listOf(a), cap, start, horizon).inHorizon.first()
    val decision = SavedDecision(saved.fingerprint, emptyList(), saved.finalValue, cap, start, horizon)
    val th = BigDecimal("100.00")
    val c = Advisor.check(all, decision, th)
    check("doradca: lepsza strategia powiadamia", true, c.notify)
    val diff = c.comparison!!.difference
    val fp = c.best!!.fingerprint
    check("ta sama strategia i przewaga: bez powtórki", false,
        Advisor.check(all, decision.copy(lastNotifiedDifference = diff, lastNotifiedFingerprint = fp), th).notify)
    check("inna strategia przy tej samej przewadze: powiadamia", true,
        Advisor.check(all, decision.copy(lastNotifiedDifference = diff, lastNotifiedFingerprint = "inny-odcisk"), th).notify)
    check("ta sama strategia, przewaga większa o próg: powiadamia", true,
        Advisor.check(all, decision.copy(lastNotifiedDifference = diff - th, lastNotifiedFingerprint = fp), th).notify)
    check("stary zapis bez odcisku: bez powtórki", false,
        Advisor.check(all, decision.copy(lastNotifiedDifference = diff, lastNotifiedFingerprint = null), th).notify)

    // --- Migawka: pola do ekranu szczegółów ---
    val path = args.firstOrNull() ?: "../test-data/snapshots/valid/przyklad-minimalny.json"
    val snap = SnapshotParser.parse(File(path).readText())
    val o = snap.offers.first()
    check("migawka: data weryfikacji wczytana", true, o.lastVerifiedAt != null)
    check("migawka: lista braków wczytana", true, o.missing.isNotEmpty() == (o.labels.contains("partial_data")))

    println(if (failures == 0) "WSZYSTKIE OK" else "BŁĘDY: $failures")
    if (failures > 0) exitProcess(1)
}
