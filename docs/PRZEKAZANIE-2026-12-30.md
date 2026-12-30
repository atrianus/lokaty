# Przekazanie projektu „Piggo” (dawniej „Lokaty”) do kolejnego agenta

Stan na 30.12.2026. To jest **aktualny** punkt wejścia. Starszy `docs/PRZEKAZANIE.md` (stan 22.11–6.12) zostaje jako historia decyzji i szczegółów technicznych; tam, gdzie się różni od tego pliku, obowiązuje ten plik.

## 1. Co wkleić na początku nowego czatu

> Kontynuujemy projekt Piggo (aplikacja Android do optymalizacji lokat bankowych w Polsce), repozytorium https://github.com/atrianus/lokaty (publiczne). Przeczytaj `docs/PRZEKAZANIE-2026-12-30.md`, potem w razie potrzeby `docs/PRZEKAZANIE.md`. Pracuj po polsku, krótko, instrukcje klik po kliku; jestem początkującym założycielem i chcę zerowy lub minimalny koszt. Zacznij od sekcji 6 („Co należy zrobić”) i zapytaj, który punkt robimy.

## 2. Projekt i użytkownik
- **Piggo** (pakiet `pl.piggo.app`): aplikacja Android dla młodych ludzi, zachęca do oszczędzania na lokatach. Buduje strategie z istniejących ofert (np. A+A, A+B), liczy zysk netto po podatku, codziennie porównuje je z decyzją użytkownika. Wygląd ma być intuicyjny, przyjazny, z maskotką-świnką zmieniającą stan (śpi: brak strategii/internetu; aktywna z roślinką z monet: strategia wybrana).
- Użytkownik: początkujący założyciel, **zawsze odpowiada po polsku**, koszt ma być zerowy lub minimalny, wszystko tłumaczyć krótko i klik po kliku (GitHub, Android).
- Plan Claude: darmowy. Bash bez sieci (brak instalacji pakietów, brak pobierania stron skryptem); WebSearch/WebFetch działają, ale WebFetch otwiera tylko adresy z wyników wyszukiwania albo podane przez użytkownika.

## 3. Ustalenia, których nie wolno łamać
1. Strategie tylko z istniejących ofert. Kwalifikowalność (nowi klienci itp.) jest tylko informacją: oferty o ograniczonej kwalifikowalności dodajemy z adnotacją „Kwalifikowalność: sprawdź”.
2. Oferty o stawce zmiennej lub warunkowej (Dynamiczny Zysk, Overnight, stawki behawioralne, „do X%”) są poza aplikacją.
3. Automatycznie aktualizuje się stawka istniejącej oferty. **Wyjątek od 27.12.2026:** dla PKO „nowe środki”, mBank (promo 3m) i VeloBank zmiana samych dat edycji (z ewentualną stawką) też jest stosowana automatycznie, z zabezpieczeniami i adnotacją „Edycja zmieniona automatycznie” (PR #30). Nowe oferty i zmiany warunków zatwierdza człowiek.
4. Android najpierw, iOS po publikacji. Dane użytkownika tylko na telefonie.
5. Klucz API i sekrety podpisu **tylko w GitHub Secrets**, nigdy w czacie ani w repo. Prywatny plik z hasłami podpisu (`PIGGO-SEKRETY-PRYWATNE.txt`) użytkownik dostał osobno; nie wklejaj jego treści.
6. **Merge’e PR robi użytkownik.** Sesja agenta nie może mergować, wypychać tagów ani używać API Actions/sekretów (proxy zwraca 403 lub zrywa połączenie). Wypychanie gałęzi działa; PR otwieraj przez `gh api repos/atrianus/lokaty/pulls -f title=… -f head=… -f base=main -F body=@plik` (GraphQL, więc `gh pr create`, jest zablokowany). Wydanie tworzy użytkownik ręcznie w Releases (tag `v…` → uruchamia workflow „Wydanie testowe”).
7. Nie omijamy zabezpieczeń banków (zapory, robots.txt). Gdy strona jest zablokowana dla automatów, potwierdzamy oferty ręcznie.
8. Atrybucja w commitach i PR: stopka z sesją Claude zgodnie z komunikatem systemowym.

## 4. Architektura i stan techniczny
Monorepo: `contracts/` (schemat migawki 1.0), `backend/` (`banks.json`, `collector/`, `offers/`, `offers/draft/`, `extractor/`, `publisher/`), `engine/` (Kotlin JVM, czysty), `android-app/` (Compose, Room v5, WorkManager), `test-data/`, `tools/` (testy Python, 137 przechodzi), `docs/`.

Automaty (GitHub Actions): `ci.yml` (structure, schema, engine, android), `collect.yml` (codziennie: wykrywanie zmian stron, synchronizacja ofert z parserami, ekstrakcja modelem, cykl życia ofert, Issues), `publish.yml` (migawka na GitHub Pages), `weekly-report.yml`, `release.yml` („Wydanie testowe (podpisany APK)”: tag `v*` lub ręcznie; przy istniejącym wydaniu dołącza APK z `--clobber`).

Aplikacja: zakładki Strategia, Propozycje, Oferty, Mój plan, Opcje. Panel Strategia = ekran startowy po wyborze strategii (kroki zakładania, historia, 30 dni po końcu). Powiadomienia: wielolokatowe, próg, przypomnienia o końcu lokaty (1/3/7 dni). Kopia: eksport/import JSON (wersja 4). Maskotka sprawdza internet na żywo (PR #28). „Zapisz plan” przenosi do Propozycji (PR #26). Wersja w kodzie: **0.5.1** (versionCode 6). Kod Androida kompiluje tylko CI (lokalnie brak SDK); silnik: `bash engine/build-and-test.sh`.

Parsery stawek (`backend/extractor/parsers.py`): Alior, PKO nowe środki, mBank promo, Pekao „Lokuj z nami VII”, VeloBank, Toyota Bank, Bank Pocztowy. Bez parsera: ING (zapora Incapsula), Credit Agricole (robots.txt), BOŚ (HTTP 403 dla automatu), Pekao standardowa (strona podaje „do 2,0%”, tabela w PDF zablokowana), Erste, BNP, Millennium. Źródła ING usunięto z `sources.json`; mechanizm `"render": true` (Playwright, `render_fetch.py`) zostaje dla stron wymagających tylko skryptów.

## 5. Co zostało zrobione (od 7.12 do 30.12.2026)
- Nazwa i pakiet Piggo, podpisane wydania testowe (sekrety dodane i sprawdzone), wydanie v0.5.0 z APK, instrukcja `docs/INSTALACJA-TESTERZY.md`.
- Nowy wygląd z makiet PDF, maskotka, panel Strategia, historia, przypomnienia, powiadomienia, cel oszczędzania.
- Poprawki z testów 0.5.1: „Zapisz plan” → Propozycje, maskotka na żywo, cel w zakładce Strategia. Użytkownik potwierdził, że poprawki działają. Instrukcje testów: `docs/TESTY-0.5.1.md`; arkusze Excel `Piggo-scenariusze-testowe-0.5.1.xlsx` i `Piggo-testy-poprawek-0.5.1.xlsx` (wysłane użytkownikowi, nie ma ich w repo).
- Oferty: mBank edycja 11 (3,30/3,10%), Velo edycja 15/2026, PKO nowe środki 15.12.2026–14.01.2027 (3,30/3,40%), nowe banki BOŚ (4), Toyota Bank Lokata Plus (5), Bank Pocztowy (3); ING potwierdzone ręcznie 20.12.
- Automat: zgłoszenie „oferty do przeglądu” zamyka się samo, automatyczne nowe edycje dla PKO/mBank/Velo, parsery Toyota i Pocztowy. Zgłoszenia #4 i #14 zamknięte; #16 (oferty nieświeże) otwarte do czasu ręcznego potwierdzenia BOŚ, ING, Credit Agricole.
- Nazwa Piggo: w Google Play są 3 małe aplikacje „Piggo” (Korea, Filipiny, Tajlandia; budżetowe/oszczędnościowe, nie lokaty). TMview: znak graficzny „Piggo” zarejestrowany we Francji (INPI, klasy 36 i 42, niebieska świnka) oraz wygasły znak UE (zgłoszenie 15.11.2001). **Decyzja użytkownika: bez rejestracji znaku w UPRP** (koszt nieuzasadniony, można zarejestrować później); ryzyko zmniejszać opisowym dopiskiem w nazwie sklepu („Piggo – lokaty i oszczędzanie”), własnym wyglądem ikony/maskotki i publikacją tylko w Polsce. Nie sprawdzono jeszcze znaków PL/EU/WIPO w klasach 9, 36, 42 poza opisanymi.

## 6. Co należy zrobić (w kolejności)
1. **Dane ofert (cyklicznie, co ≤ 7 dni):** potwierdzić ręcznie BOŚ (kończy się 15.01.2027, sprawdzić nową edycję), ING (5 ofert) i Credit Agricole (6 ofert, ostatnio 5.12; potrzebne stawki od użytkownika, strona zablokowana), Pekao standardowa (stawki 2,00/1,80/1,60% wymagają potwierdzenia z tabeli PDF od użytkownika). Odczyt stron: WebFetch dla ING i BOŚ działa, automat nie. Po odczycie zaktualizować `last_verified_at` w `backend/offers/<bank>__*.json`.
2. **Polityka prywatności** (wymagana do Google Play). Brakuje odpowiedzi użytkownika: (a) kto jest wydawcą/administratorem danych (imię i nazwisko, pseudonim czy firma), (b) czy publikacja tylko w Polsce po polsku (rekomendacja: tak). Kontakt: alias Gmail z plusem wystarczy na start; osobne konto Gmail, jeśli formularz Google Play go odrzuci. Treść: dane planu i strategii tylko w telefonie, bez konta; aplikacja pobiera publiczną migawkę z GitHub Pages (GitHub może logować dane techniczne); brak reklam i analityki; powiadomienia lokalne; usunięcie danych w Opcjach, eksport/import. Opublikować PL i EN na GitHub Pages i podać stały adres.
3. **Wydanie v0.5.1:** sprawdzić, czy użytkownik utworzył wydanie `v0.5.1` z APK (Releases). Jeśli nie, poprowadzić: Releases → Draft a new release → tag `v0.5.1` → Publish, potem sprawdzić APK.
4. **Materiały do sklepu:** ikona 512×512, grafika funkcji 1024×500, zrzuty ekranu, opisy krótki i pełny (źródła graficzne: wektor `ic_mascot.xml`, `ic_launcher_foreground.xml`, oryginalne obrazy użytkownika), formularz „bezpieczeństwo danych”.
5. **Przed publikacją:** konto Google Play (25 USD jednorazowo), osobny klucz publikacyjny (nie testowy), sprawdzić aktualne wymagania testu zamkniętego dla nowych kont osobistych, ponownie sprawdzić art. 63 Ordynacji w ISAP, rozważyć rejestrację deweloperską, sprawdzić warunki Pages przy starcie komercyjnym.
6. **Opcjonalnie:** ręczne dodawanie lokaty spoza strategii (dziś lokatę zaznacza się tylko jako zawartą przy strategii; użytkownik nie zdecydował, czy to potrzebne), standardowe lokaty PKO (brak potwierdzonej tabeli), kolejne banki od użytkownika (Nest Bank, banki spółdzielcze: użytkownik nie podał linków), regulaminy PKO/BNP/Alior/Credit Agricole, Millennium Dedykowana (zerwanie), modelowanie opłat, wyłączona kontrola krzyżowa (do sprawdzenia warunków serwisów), pomiar wydajności na telefonie, iOS po publikacji na Androidzie.

## 7. Jak pracować (praktyczne)
- Repozytorium sesji: `/home/claude/lokaty` (po zerwaniu sesji sprawdź, czy istnieje; w razie potrzeby `add_repo` + klon, bez `--depth` przy merge/rebase).
- Testy: `python3 -I -m unittest discover -s tools -p 'test_*.py'` (137 OK), `python3 -I tools/test_android_static.py`, silnik `bash engine/build-and-test.sh`. Podgląd migawki: `python3 -I backend/publisher/publish.py --out <katalog>` (54 oferty, 14 banków).
- **Nie uruchamiaj `sync_offers.py` bez `write=False` na żywym repo, jeśli nie chcesz zmieniać dat potwierdzeń**; nie commituj przypadkowych zmian w `backend/offers` i `sync-report.md`.
- Każdy PR opisuj krótko po polsku; po otwarciu poproś użytkownika o merge. Zmiany kodu Androida sprawdza dopiero CI, więc zaznacz to w opisie.
- Pamięć użytkownika: `/areas/aplikacja-lokaty.md` (historia decyzji) i `/areas/generator-ofert.md` (inny, niepowiązany projekt: nie mieszać).

## 8. Znane ograniczenia i ryzyka
- Aplikacja nie ma ręcznego dodawania dowolnej lokaty ani modelowania opłat.
- Nowe oferty (BOŚ, Toyota, Pocztowy) mają `day_count_rule: unknown`; BOŚ: niejednoznaczne daty obowiązywania (przyjęto 1.12.2026–15.01.2027), stawki z tekstu (tabela jest obrazem); Toyota: pominięte terminy 24 i 36 mies. (nieznana wypłata odsetek).
- Oferty nieświeże po 7 dniach są oznaczane w aplikacji ostrzeżeniem; bez ręcznego potwierdzania ING/BOŚ/Credit Agricole/Pekao standardowa będą się starzeć.
- Zmiana nazwy pakietu po publikacji niemożliwa: `pl.piggo.app` jest ostateczny.
