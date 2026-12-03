# Wersja 0.3.0: co zmieniono i jak to sprawdzić

## Co nowego
1. **Wykluczanie ofert.** Zakładka „Oferty” pokazuje wszystkie oferty z migawki. Po dotknięciu oferty widać jej szczegóły i przycisk „Wyklucz ofertę ze strategii”. Wykluczona oferta znika z proponowanych strategii, z codziennej kontroli w tle i z wariantów po zerwaniu. Zawarte już lokaty zostają. Wykluczenia są zapisywane w telefonie i trafiają do eksportu danych.
2. **Ekran szczegółów oferty.** Stawka, okres, limity kwot, ważność, rodzaj odsetek, zasada liczenia dni, zasady zerwania, data sprawdzenia stawki, warunki (nowi klienci, nowe środki, konto), uwagi z oferty, lista brakujących danych i przycisk „Warunki w banku”. Szczegóły otwierają się też po dotknięciu lokaty w karcie strategii.
3. **Powiadomienia.** Raz na dobę (z dostępem do sieci) aplikacja pobiera oferty i porównuje je z zatwierdzoną strategią. Jedno powiadomienie na strategię; kolejne o tej samej strategii dopiero po wzroście przewagi o następny próg. Dotknięcie powiadomienia otwiera aplikację. W ustawieniach jest przycisk „Wyślij powiadomienie testowe”.
4. **Podatek i kalendarz.** Potwierdzone: podatek 19% od odsetek zaokrągla się „do pełnych groszy w górę” (art. 63 § 1a Ordynacji podatkowej), czyli tak jak liczy silnik. Dodano kontrolę krzyżową liczb dla 7 prawdziwych ofert i testy świąt na 2026–2027.

Zmiana bazy: przy aktualizacji dane (strategia, zawarte lokaty, ustawienia) są zachowane dzięki migracji bazy. Eksport z wersji 0.2.x nadal da się zaimportować.

## Testy automatyczne (CI)
- Python (`tools/`): 80 testów, w tym `test_android_static.py` (spójność bazy, migracji, eksportu, zasobów, zadania w tle).
- Silnik (`engine/build-and-test.sh`): dodane `ExclusionTest` (wykluczanie, powiadomienia raz na strategię, pola szczegółów) i `ReferenceTest` (liczby dla 7 ofert, podatek, święta).
- Kompilacja aplikacji i APK: zadanie `android` w CI.

## Test na telefonie (10 minut)
1. Zainstaluj APK z najnowszego przebiegu „Struktura repozytorium” (artefakt `lokaty-debug-apk`) **na wierzch starej wersji**, bez odinstalowywania. Sprawdź, czy strategia i zawarte lokaty z poprzedniej wersji nadal są.
2. Zakładka **Oferty**: powinno być 21 ofert. Przy „Lokata dla młodych” i „Lokata z funduszem” (Erste) jest znacznik „kwalifikowalność: sprawdź”.
3. Dotknij oferty BNP „Twoja Lokata na nowe środki”: sprawdź warunki, uwagi i „Dane niepełne: brakuje …”.
4. **Wyklucz** ofertę, która jest teraz w najlepszej strategii. Wróć do Strategii: strategia ma się zmienić i nie zawierać wykluczonej oferty. Wróć do szczegółów i naciśnij „Przywróć ofertę do strategii”: wynik wraca.
5. W Strategiach dotknij lokaty w karcie strategii: otwierają się szczegóły; przycisk „wstecz” w telefonie zamyka szczegóły.
6. **Dane → Eksportuj**, następnie wyklucz inną ofertę, potem **Importuj** ten plik: wykluczenie ma zniknąć (import przywraca stan z pliku).
7. **Ustawienia → Wyślij powiadomienie testowe**: system może zapytać o zgodę; po zgodzie ma pojawić się powiadomienie, a dotknięcie otwiera aplikację.
8. Powiadomienie o lepszej strategii (prawdziwe) pojawi się dopiero, gdy po zatwierdzeniu strategii pojawi się lepsza o co najmniej próg. Żeby to wymusić: zatwierdź strategię, a w Ustawieniach ustaw próg 0,01 zł i poczekaj na pierwszą dobową kontrolę (albo sprawdź w Strategiach komunikat „Jest lepsza strategia”).

## Porównanie z kalkulatorami banków (prosimy o sprawdzenie)
Założenia: lokata zakładana 1.12.2026, odsetki na koniec okresu, rok 365 dni, podatek 19% w górę do grosza. Silnik i niezależny skrypt dają te same liczby; **brakuje porównania z kalkulatorami banków** (tolerancja testu: 1 zł).

| Oferta | Kwota | Odsetki brutto | Podatek | Wypłata |
|---|---|---|---|---|
| Alior 92 dni 3,60% | 10 000 zł | 90,74 zł | 17,25 zł | 10 073,49 zł |
| PKO BP 3 mies. 3,30% | 10 000 zł | 81,37 zł | 15,47 zł | 10 065,90 zł |
| PKO BP 6 mies. 3,40% | 25 000 zł | 423,84 zł | 80,53 zł | 25 343,31 zł |
| mBank 3 mies. 3,40% | 10 000 zł | 83,84 zł | 15,93 zł | 10 067,91 zł |
| VeloBank 6 mies. 3,50% | 50 000 zł | 872,60 zł | 165,80 zł | 50 706,80 zł |

Jeśli kalkulator banku daje inny wynik o więcej niż 1 zł, zapisz bank, kwotę, okres i wynik: to wskaże zasadę liczenia dni lub zaokrąglenia, którą trzeba poprawić (punkt 5 planu: `day_count_rule`).

## Znane ograniczenia
- Kompilacji Androida nie da się sprawdzić w środowisku agenta; pierwszą kompilację robi CI po wgraniu zmian. Przy błędzie kompilacji wklej log z kroku „Build debug APK”.
- Powiadomienie wymaga zgody systemowej (Android 13+). Bez zgody odcisk strategii nie jest zapisywany, więc po jej udzieleniu powiadomienie przyjdzie przy następnej kontroli.
- Okresowe zadanie w tle Android może opóźnić (oszczędzanie baterii); dobowa kontrola nie jest co do minuty.
