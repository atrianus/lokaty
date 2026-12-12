# Collector

Adaptery banków (Python): odczytują stronę oferty i tworzą szkic ze statusem „niezweryfikowana”. Niepewne dane są oznaczane, nie zgadywane.

Zanim powstanie adapter dla banku, sprawdzamy warunki korzystania z jego strony.

## Zabezpieczenia przed zmianami stron (grudzień 2026)
- `detect_changes.py`: codzienne pobranie stron; alerty o 404, przekierowaniu, braku stawek, awarii oraz przebudowie strony (rozmiar tekstu, liczba %, słowo „lokat”); `find_address.py` szuka wtedy kandydata na nowy adres (przekierowanie, linki strony głównej, sitemap.xml, dopasowanie stawek znanych ofert) i zapisuje tylko PROPOZYCJĘ w Issue.
- `offer_lifecycle.py`: oferty wygasłe, kończące się w 3 dni i niepotwierdzane ponad 7 dni.
- `weekly_report.py` (workflow `weekly-report.yml`, poniedziałki): kondycja całego systemu, w tym alarm, gdy codzienna kontrola nie działa od ponad 3 dni.
- `cross_check.py` + `cross_sources.json`: porównanie stawek z serwisami porównawczymi. WYŁĄCZONE (`enabled: false`): przed włączeniem sprawdź warunki korzystania i robots.txt tych serwisów.
- Strony blokujące boty (Credit Agricole: robots.txt) nie są pobierane; ich oferty starzeją się i trafiają do Issue o nieświeżych ofertach, więc potwierdzaj je ręcznie.
- ING: strona jest chroniona zaporą (Incapsula: „Request unsuccessful”), która blokuje automaty także przeglądarkowe. Nie obchodzimy zabezpieczeń banku, więc źródła ING zostały usunięte z `sources.json`; stawki ING potwierdza się ręcznie (odczyt strony w przeglądarce raz na tydzień) i odświeża `last_verified_at` w ofertach `ing-bsk__*`. Mechanizm `"render": true` (`render_fetch.py`) zostaje dla stron, które wymagają tylko skryptów.
