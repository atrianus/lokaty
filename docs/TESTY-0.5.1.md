# Testy wersji 0.5.1 („Piggo”)

Zmiany względem 0.5.0: maskotka reaguje na internet na żywo, cel jest widoczny w zakładce Strategia, „Zapisz plan” przenosi do przeliczonych strategii, nowe banki i oferty (BOŚ, Toyota Bank, Bank Pocztowy, nowa edycja PKO, nowe stawki mBank i Velo). Pełna lista scenariuszy do odhaczenia jest w pliku Excel `Piggo-scenariusze-testowe.xlsx`.

Zakładki (od lewej): **Strategia**, **Propozycje**, **Oferty**, **Mój plan**, **Opcje**.

## Co sprawdzić po aktualizacji z 0.5.0
Wersja 0.5.1 ma ten sam identyfikator `pl.piggo.app` i ten sam podpis, więc instaluje się jako aktualizacja bez usuwania danych: plan, wybrana strategia i historia powinny zostać.

## Nowe w 0.5.1
1. **Maskotka na żywo.** Włącz tryb samolotowy: maskotka zasypia od razu, z podpisem „brak internetu”, bez restartu aplikacji. Wyłącz tryb samolotowy: po chwili wraca stan aktywny. Z wybraną strategią i internetem: maskotka z roślinką z monet.
2. **Cel w zakładce Strategia.** Gdy w Mój plan ustawisz cel (nazwa i kwota), nagłówek pierwszej zakładki mówi „Cel: …”, a pod maskotką jest karta celu z paskiem postępu. Bez celu: „Twoje oszczędności” i brak karty.
3. **Zapisz plan.** W Mój plan zmień kwotę, próg lub horyzont i kliknij „Zapisz plan”: aplikacja przechodzi do **Propozycji** z przeliczonymi strategiami i pokazuje „Plan zapisany. Strategie przeliczone.”. Przy błędnej wartości (np. ujemna kwota) zostaje na formularzu z komunikatem.
4. **Nowe oferty.** W Ofertach widać BOŚ Bank (lokata na nowe środki), Toyota Bank (Lokata Plus) i Bank Pocztowy (promocja 6% na 5 mies. dla nowych klientów oraz lokaty 3 i 12 mies.). Przy ofertach z ograniczeniami jest notka „Kwalifikowalność: sprawdź”. PKO „nowe środki” ma okres do 14.01.2027, mBank 3,30% / 3,10%.
5. **Nieświeże stawki.** Oferty Pekao (standardowa) i Credit Agricole mogą mieć ostrzeżenie o nieświeżej stawce, bo bank nie udostępnia ich automatom. ING jest potwierdzane ręcznie.

## Jak działa próg powiadomienia (Opcje)
„Powiadom, gdy da się zyskać więcej o (zł)” nie zmienia listy Propozycji. Decyduje, kiedy aplikacja wyśle powiadomienie, że pojawiła się lepsza strategia niż wybrana: gdy różnica zysku przekroczy próg. Jeśli różnice między strategiami są mniejsze niż próg, nic się nie zmieni. Do testu ustaw próg 1 zł i odśwież strategie.

## Lokata zawarta
Nie ma ręcznego dodawania dowolnej lokaty. Lokatę zaznacza się jako zawartą przy wybranej strategii: w Propozycjach „Zawarłem pierwszą lokatę”, a w panelu Strategia „Zawarłem tę lokatę” (kolejne kroki).

## Co dalej sprawdzić (bez zmian z 0.5.0)
- Pierwsze uruchomienie, cel, eksport/import (plik wersji 4; starsze nadal się importują), ciemny motyw (Opcje → Wygląd).
- Przypomnienia o końcu lokaty (Opcje → Powiadomienia): włącznik i wyprzedzenie 1, 3 albo 7 dni; powiadomienie dla strategii wielolokatowej.
- Panel Strategia: instrukcja „jak założyć”, zaznaczanie kolejnych lokat, zmiana strategii (poprzednia trafia do Historii jako „zastąpiona”), „Wyczyść” (historia jako „anulowana”). Zakończenie + 30 dni da się sprawdzić tylko zmieniając datę w telefonie.

## Jak zgłaszać uwagi
Wpisz wynik w arkuszu `Piggo-scenariusze-testowe.xlsx` (kolumny Status i Uwagi) i prześlij plik razem ze zrzutami ekranu błędów.
