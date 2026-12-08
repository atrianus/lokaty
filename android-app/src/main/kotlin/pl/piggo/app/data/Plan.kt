package pl.piggo.app.data

import org.json.JSONArray
import org.json.JSONObject
import pl.lokaty.engine.Snapshot
import pl.lokaty.engine.Strategy
import pl.piggo.app.ui.percent
import pl.piggo.app.ui.term
import java.math.BigDecimal
import java.time.LocalDate

/**
 * Jedna lokata wybranej strategii, zapisana razem z danymi do wyświetlenia (bank, produkt, stawka, okres, adres oferty)
 * z chwili zatwierdzenia: panel „Strategia” działa też wtedy, gdy oferta zniknie z bieżącej migawki.
 */
data class PlanLeg(
    val offerId: String,
    val bank: String,
    val product: String,
    val rate: String,
    val term: String,
    val url: String?,
    val conditions: List<String>,
    val start: LocalDate,
    val amount: BigDecimal,
    val payout: BigDecimal,
    val availableDate: LocalDate,
) {
    /** Klucz porównywany z zapisem zawartych lokat (identyfikator oferty i data startu). */
    val key: String get() = lockKey(offerId, start.toString())
}

fun lockKey(offerId: String, start: String) = "$offerId|$start"

object PlanJson {
    fun encode(legs: List<PlanLeg>): String = JSONArray().apply {
        legs.forEach {
            put(
                JSONObject().apply {
                    put("offerId", it.offerId); put("bank", it.bank); put("product", it.product)
                    put("rate", it.rate); put("term", it.term); put("url", it.url ?: JSONObject.NULL)
                    put("conditions", JSONArray(it.conditions)); put("start", it.start.toString())
                    put("amount", it.amount.toPlainString()); put("payout", it.payout.toPlainString())
                    put("availableDate", it.availableDate.toString())
                },
            )
        }
    }.toString()

    /** Rzuca wyjątek przy uszkodzonym zapisie (używane przy walidacji importu). */
    fun decodeStrict(text: String): List<PlanLeg> {
        val a = JSONArray(text)
        return (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            val c = o.optJSONArray("conditions") ?: JSONArray()
            PlanLeg(
                offerId = o.getString("offerId"), bank = o.getString("bank"), product = o.optString("product", ""),
                rate = o.optString("rate", ""), term = o.optString("term", ""),
                url = if (o.isNull("url")) null else o.optString("url").ifBlank { null },
                conditions = (0 until c.length()).map { c.getString(it) },
                start = LocalDate.parse(o.getString("start")), amount = BigDecimal(o.getString("amount")),
                payout = BigDecimal(o.getString("payout")), availableDate = LocalDate.parse(o.getString("availableDate")),
            )
        }
    }

    /** Wersja łagodna dla ekranu: uszkodzony zapis to po prostu brak szczegółów. */
    fun decode(text: String): List<PlanLeg> = runCatching { decodeStrict(text) }.getOrDefault(emptyList())
}

/** Szczegóły wszystkich lokat strategii (już zawartych i planowanych) do zapisu przy zatwierdzeniu. */
fun planFrom(s: Strategy, snapshot: Snapshot?): List<PlanLeg> {
    val offers = snapshot?.offers?.associateBy { it.id } ?: emptyMap()
    val banks = snapshot?.banks?.associate { it.id to it.name } ?: emptyMap()
    fun leg(offerId: String, start: LocalDate, amount: BigDecimal, payout: BigDecimal, available: LocalDate, labels: List<String>): PlanLeg {
        val o = offers[offerId]
        return PlanLeg(
            offerId = offerId,
            bank = o?.let { banks[it.bankId] } ?: offerId.substringBefore('/'),
            product = o?.title?.takeIf { it.isNotBlank() } ?: "",
            rate = o?.let { percent(it.offer.rateAnnual) } ?: "",
            term = o?.let { term(it.offer.termValue, it.offer.termUnit) } ?: "",
            url = o?.sourceUrl?.takeIf { it.startsWith("https://") || it.startsWith("http://") },
            conditions = (labels + (o?.labels ?: emptyList())).distinct(),
            start = start, amount = amount, payout = payout, availableDate = available,
        )
    }
    return s.lockedLegs.map { leg(it.offerId, it.start, it.amount, it.payout, it.availableDate, emptyList()) } +
        s.legs.map { leg(it.offerId, it.start, it.amount, it.result.payout, it.result.availableDate, it.labels) }
}
