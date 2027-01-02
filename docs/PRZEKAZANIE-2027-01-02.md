# Przekazanie projektu „Piggo” – stan na 2.01.2027

To jest **aktualny** punkt wejścia. Starsze `PRZEKAZANIE-2026-12-30.md` i `PRZEKAZANIE.md` to historia; gdzie się różnią, obowiązuje ten plik.

## 1. Co wkleić na początku nowego czatu
> Kontynuujemy projekt Piggo (aplikacja Android do lokat), repozytorium https://github.com/atrianus/lokaty. Przeczytaj `docs/PRZEKAZANIE-2027-01-02.md`. Pracuj po polsku, krótko, instrukcje klik po kliku; jestem początkującym założycielem i chcę zerowy lub minimalny koszt. Zacznij od sekcji 4 i zapytaj, który punkt robimy.

## 2. Zasady (bez zmian)
Obowiązuje sekcja 3 z `PRZEKAZANIE-2026-12-30.md`. Najważniejsze: tylko istniejące oferty o stałej stawce; sekrety tylko w GitHub Secrets; PR scala i wydania tworzy użytkownik; nie omijamy blokad banków.

## 3. Zrobione 30.12–2.01
- Oferty BOŚ (4) i ING (5) potwierdzone 2.01 (PR #33, #36). Credit Agricole na decyzję użytkownika pominięty (6 ofert nieświeżych od 5.12).
- Polityka prywatności: https://atrianus.github.io/lokaty/prywatnosc.html i `/privacy.html`; link w Opcjach (PR #34). Nie sprawdzał jej prawnik; obiecuje przechowywanie e-maili maks. 12 miesięcy.
- Wydawca: Michał Swatko; konto atrianus@gmail.com (prywatne, też GitHub); kontakt atrianus+piggo@gmail.com; tylko Polska.
- API 36, AAB w „Wydaniu testowym” (artefakt `Piggo-AAB-google-play`, PR #35).
- Zakładka „Propozycje” → „Pomysły” (PR #37). Wydanie **v0.5.3** (versionCode 8) z APK.
- Sklep: nazwa „Piggo – ucz się oszczędzać” (PR #38); ikona, grafika, opisy i 4 zrzuty w `docs/sklep/`. Pytanie do Google, bezpieczeństwo danych i informacja dla testerów: `GOOGLE-PLAY.md`.
- Użytkownik miał na telefonie wersję z innym kluczem; po eksporcie, reinstalacji i imporcie jest na wersji z Releases.

## 4. Do zrobienia
1. **Forum Play Console:** pytanie o konto osobiste/organizacji wysłane 2.01, czekamy na odpowiedź (nie jest wiążąca). **Przed odpowiedzią nie płacić 25 USD.** Google wymaga konta organizacji (D-U-N-S) dla produktów i usług finansowych; nie wiadomo, czy obejmie Piggo. Brak odpowiedzi ok. tygodnia: zdecydować o ryzyku.
2. **Testerzy:** min. 12 osób (poza właścicielem) nieprzerwanie przez 14 dni, cel 15–20.
3. **Po decyzji o koncie:** rejestracja, utworzenie aplikacji, deklaracje, test zamknięty. Przy pierwszym przesłaniu AAB **najpierw omówić klucz podpisu (Play App Signing)**: nowy klucz Google oznacza reinstalację u testerów z APK. AAB jest podpisany obecnym kluczem testowym (wcześniej planowano osobny klucz publikacyjny): zdecydować, czy zostaje jako klucz przesyłania.
4. **Oferty:** potwierdzić ponownie do **9.01**; przed **15.01** sprawdzić nową edycję BOŚ. Pekao standardowa nadal wymaga tabeli od użytkownika. Zgłoszenia #16 i #27 otwarte.
5. Pozostałe z `PRZEKAZANIE-2026-12-30.md` sekcja 6, pkt 5–6.

## 5. Praktyczne
- Testy: `python3 -I -m unittest discover -s tools -p 'test_*.py'` (140). Kod Androida kompiluje tylko CI. Sprawdzaj wynik testów przed commitem.
- WebFetch otwiera strony BOŚ i ING dopiero po WebSearch.
