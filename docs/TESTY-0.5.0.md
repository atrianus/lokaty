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
