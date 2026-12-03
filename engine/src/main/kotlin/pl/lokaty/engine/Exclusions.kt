package pl.lokaty.engine

/**
 * Ręczne wykluczanie ofert przez użytkownika: wykluczona oferta nie bierze udziału w szukaniu strategii.
 * Zawarta już lokata (noga zapisana w telefonie) nie jest ruszana; `keep` służy do zostawienia ofert potrzebnych do analizy zerwania.
 */
object Exclusions {
    fun available(offers: List<OfferRef>, excluded: Set<String>, keep: Set<String> = emptySet()): List<OfferRef> =
        if (excluded.isEmpty()) offers else offers.filter { it.id !in excluded || it.id in keep }
}
