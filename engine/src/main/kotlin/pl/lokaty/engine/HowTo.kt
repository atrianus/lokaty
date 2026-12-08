package pl.lokaty.engine

/**
 * Instrukcja zakładania lokaty krok po kroku. Ogólna (każdy bank wygląda inaczej), ale ze wszystkimi liczbami strategii
 * i z ostrzeżeniami o warunkach oferty. Dane przychodzą już sformatowane (kwota, stawka, okres, data).
 */
object HowTo {
    fun steps(
        bank: String, product: String, amount: String, rate: String, term: String, startText: String,
        conditions: Collection<String>, waitForPrevious: Boolean, hasUrl: Boolean,
    ): List<String> = buildList {
        if (waitForPrevious) add("Poczekaj na wypłatę z poprzedniej lokaty. Nową załóż $startText albo w ciągu kilku dni po wypłacie.")
        add(
            "Zaloguj się do bankowości internetowej lub aplikacji banku $bank." +
                if ("account_required" in conditions) " Oferta wymaga konta w tym banku: jeśli go nie masz, załóż je najpierw." else "",
        )
        add(
            if (hasUrl) "Otwórz ofertę przyciskiem „Otwórz stronę oferty” albo znajdź w banku „$product”."
            else "Znajdź w banku ofertę „$product” (zwykle w sekcji Lokaty lub Oszczędności).",
        )
        add("Wybierz lokatę i ustaw: kwota $amount, okres $term, oprocentowanie stałe $rate w skali roku.")
        if ("new_funds_only" in conditions) {
            add("Oferta jest tylko dla nowych środków: sprawdź w regulaminie, co bank uznaje za nowe środki, i zasil konto takimi pieniędzmi przed założeniem lokaty.")
        }
        if ("new_customers_only" in conditions) {
            add("Oferta jest tylko dla nowych klientów: sprawdź w regulaminie, czy się kwalifikujesz. Piggo tego nie sprawdza.")
        }
        if ("offer_expired" in conditions) {
            add("Piggo oznaczyło tę ofertę jako wygasłą: sprawdź, czy bank nadal ją oferuje, zanim cokolwiek zrobisz.")
        }
        add("Zanim zatwierdzisz, porównaj stawkę, okres i warunki na ekranie banku z danymi powyżej. Jeśli coś się różni, nie zakładaj lokaty i sprawdź propozycje w Piggo jeszcze raz.")
        add("Sprawdź, czy lokata nie odnawia się automatycznie na gorszych warunkach. Piggo przypomni Ci o jej końcu.")
        add("Wróć do Piggo i dotknij „Zawarłem tę lokatę”. Dzięki temu dostaniesz przypomnienie przed jej końcem.")
    }
}
