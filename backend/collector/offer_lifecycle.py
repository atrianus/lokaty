"""Cykl życia ofert: wykrywa oferty wygasłe, wygasające w ciągu 3 dni i takie, których stawki dawno nie potwierdzono.
Nic nie zmienia w ofertach (silnik i tak pomija oferty po dacie końca); tylko pisze raport lifecycle-report.md,
który workflow zamienia w Issue dla właściciela. Tylko biblioteka standardowa."""
import json, sys
from datetime import date, datetime, timezone
from pathlib import Path

HERE = Path(__file__).resolve().parent
OFFERS = HERE.parent / "offers"
EXPIRING_DAYS = 3
STALE_DAYS = 7  # tyle samo co Freshness.STALE_DAYS w silniku (po tylu dniach aplikacja ostrzega użytkownika)


def _day(value):
    try:
        return date.fromisoformat(value[:10])
    except (TypeError, ValueError):
        return None


def classify(offer, today):
    """Zwraca (rodzaj, opis) albo None. Rodzaje: expired | expiring | stale."""
    until = _day(offer.get("valid_until"))
    if until is not None and until < today:
        return "expired", f"oferta wygasła {until.isoformat()}; zaktualizuj ją nową edycją albo usuń plik"
    if until is not None and (until - today).days <= EXPIRING_DAYS:
        return "expiring", f"oferta kończy się {until.isoformat()} (za {(until - today).days} dni); przygotuj nową edycję"
    verified = _day(offer.get("last_verified_at"))
    if verified is None:
        return "stale", "brak daty weryfikacji stawki"
    age = (today - verified).days
    if age > STALE_DAYS:
        return "stale", f"stawka nie była potwierdzana od {age} dni (ostatnio {verified.isoformat()}); sprawdź stronę banku"
    return None


def run(offers_dir, today):
    findings = []
    for p in sorted(offers_dir.glob("*.json")):
        o = json.loads(p.read_text(encoding="utf-8"))
        c = classify(o, today)
        if c:
            findings.append({"offer_id": o["offer_id"], "bank_id": o["bank_id"], "kind": c[0], "detail": c[1],
                             "url": o.get("source_url", "")})
    return findings


def report(findings, today):
    if not findings:
        return ""
    titles = {"expired": "Wygasłe oferty", "expiring": "Oferty kończące się w ciągu 3 dni", "stale": "Oferty z nieświeżą weryfikacją"}
    lines = [f"# Cykl życia ofert ({today.isoformat()})", "",
             "Aplikacja ostrzega użytkowników o ofertach niepotwierdzanych dłużej niż 7 dni. Poniższe wymagają Twojej uwagi.", ""]
    for kind in ("expired", "expiring", "stale"):
        rows = [f for f in findings if f["kind"] == kind]
        if rows:
            lines += [f"## {titles[kind]} ({len(rows)})", ""]
            lines += [f"- `{f['offer_id']}`: {f['detail']}. {f['url']}" for f in rows]
            lines.append("")
    return "\n".join(lines)


def main():
    today = datetime.now(timezone.utc).date()
    text = report(run(OFFERS, today), today)
    (HERE / "lifecycle-report.md").write_text(text, encoding="utf-8")
    print(text or "Wszystkie oferty aktualne i świeżo potwierdzone.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
