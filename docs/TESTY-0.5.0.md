# Testy wersji 0.5.0 („Piggo”)

Zmiany: nazwa Piggo, nowa ikona i maskotka (moneta-świnka), jaśniejsza kolorowa paleta i bardziej zaokrąglone karty, cel oszczędzania.

1. Ikona na ekranie głównym: fioletowe tło, złota moneta z uszkami i ryjkiem; nazwa pod ikoną „Piggo”.
2. Pierwsze uruchomienie (świeża instalacja albo Opcje → Usuń wszystkie moje dane): maskotka, „Cześć, jestem Piggo!”, trzy wymagane pola i dwa opcjonalne (cel: nazwa i kwota).
3. Zakładka Strategie: u góry maskotka i „Piggo”. Gdy ustawiono cel, żółta karta „Cel: …” z paskiem postępu i zdaniem „Po N mies. z najlepszą strategią będziesz mieć … (X% celu)”. Bez celu karty nie ma.
4. Mój plan: pola celu zapisują się i można je wyczyścić (puste = bez celu); ujemna lub nieliczbowa kwota daje komunikat.
5. Eksport i import: plik z celem wraca z celem; plik z wersji 0.3.0/0.4.0 (bez celu) importuje się poprawnie.
6. Aktualizacja z 0.4.0 bez usuwania danych: plan i strategie zostają, a cel jest pusty (migracja bazy 3→4).
7. Ciemny motyw (Opcje → Wygląd): karty i karta celu czytelne.

## Uwaga: zmiana nazwy pakietu
Od tej wersji aplikacja ma identyfikator `pl.piggo.app`, więc instaluje się jako **nowa, osobna aplikacja** obok starej „Lokaty". Stara wersja nie zaktualizuje się: odinstaluj ją (wcześniej Dane → Eksportuj, potem w Piggo Importuj). Instrukcja instalacji: docs/INSTALACJA-TESTERZY.md.

## Przypomnienia o końcu lokaty (Opcje → Powiadomienia)
- Włącznik „Przypominaj o końcu lokaty" i wybór wyprzedzenia: 1, 3 albo 7 dni (domyślnie 3).
- Dotyczy lokat zapisanych w aplikacji jako zawarte. Pierwsze powiadomienie: „Lokata kończy się wkrótce"; drugie w dniu końca: „Lokata się skończyła: czas założyć kolejną". Każde idzie raz, razem w jednym powiadomieniu na dobę.
- Cisza, gdy po lokacie zapisano już kolejną. Po 7 dniach od końca przypomnienia ustają.
- Test: zapisz lokatę kończącą się za 2–3 dni i poczekaj na codzienne sprawdzenie (albo ustaw wyprzedzenie 7 dni).

## Panel „Strategia” i historia
- Nowa zakładka **Strategia** (pierwsza od lewej). Gdy masz wybraną strategię, aplikacja startuje właśnie od niej; bez strategii startuje od zakładki **Propozycje** (dawne „Strategie”). Zakładka „Mój plan” nazywa się teraz **Plan**.
- Wybór strategii („Wybierz tę strategię” albo „Zawarłem pierwszą lokatę”) od razu przenosi do panelu.
- Panel pokazuje wartość na końcu, zysk, okres, pasek postępu i dla każdej lokaty kartę „Krok n z m”: kwota, stawka, okres, daty, wypłata, warunki oraz instrukcję „jak założyć” krok po kroku, przycisk otwierający stronę oferty i „Zawarłem tę lokatę” (dla kolejnej do założenia).
- Strategia zostaje w panelu do zastąpienia inną albo 30 dni po zakończeniu. Potem trafia do **Historii strategii** (na dole panelu) jako „zakończona”; zastąpiona inną jako „zastąpiona”; wyczyszczona przyciskiem jako „anulowana”.
- Historia wchodzi do eksportu i importu danych (nowa wersja pliku 4; starsze pliki nadal się importują).
- Stare zatwierdzone strategie (sprzed tej wersji) nie mają szczegółów: panel poprosi o ponowny wybór w Propozycjach.
- Testuj: wybór strategii, zaznaczanie kolejnych lokat, zmianę strategii (powinna pojawić się w historii), czytelność instrukcji. Zakończenie + 30 dni możesz sprawdzić tylko zmieniając datę w telefonie.

## Nowy wygląd (makiety) i maskotka
- Paleta z makiet: miętowe tło, białe zaokrąglone karty, ciemna zieleń, kremowa karta celu, ciemnozielone plakietki z oprocentowaniem w ofertach, pola formularza z pogrubionymi etykietami nad polem.
- Nagłówek ekranu głównego pokazuje nazwę celu wpisaną przez użytkownika („Cel: wakacje”); bez celu „Twoje oszczędności”. Cel ustawia się w wprowadzeniu i w zakładce Mój plan.
- Maskotka Piggo na ekranie Propozycje i w panelu Strategia: **śpi** (z kalendarzem), gdy nie ma wybranej strategii albo brak internetu; **aktywna z roślinką z monet**, gdy strategia jest wybrana i oferty są świeże; aktywna podczas liczenia. Podpis pod maskotką mówi, dlaczego.
- Test: włącz tryb samolotowy i otwórz aplikację (maskotka śpi z podpisem o braku internetu), potem wybierz strategię (roślinka), potem sprawdź tryb ciemny.
