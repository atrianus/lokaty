"""Raport tygodniowy dla właściciela: czy cały system zbierania ofert żyje i w jakiej jest kondycji.
Działa w osobnym workflow, więc zauważa też awarię codziennego przebiegu (brak świeżego state/last_run.json)."""
import json, sys
from datetime import datetime, timezone
from pathlib import Path

import cross_check
import detect_changes
import offer_lifecycle

HERE = Path(__file__).resolve().parent
BACKEND = HERE.parent
DEAD_AFTER_DAYS = 3


def build(backend, now, fetch=detect_changes.fetch, cross_cfg=None):
    state = backend / "collector" / "state"
    lines = [f"# Raport tygodniowy ({now.strftime('%Y-%m-%d')})", ""]
    problems = 0
    # 1. Czy codzienny przebieg żyje
    try:
        run_at = datetime.strptime(json.loads((state / "last_run.json").read_text(encoding="utf-8"))["run_at"], "%Y-%m-%dT%H:%M:%SZ").replace(tzinfo=timezone.utc)
        age = (now - run_at).days
        if age > DEAD_AFTER_DAYS:
            lines.append(f"> **ALARM:** ostatni przebieg codziennej kontroli był {age} dni temu ({run_at.date()}). Sprawdź zakładkę Actions (workflow „Codzienne wykrywanie zmian ofert”): może wygasł klucz, harmonogram został wyłączony albo przebieg się wywala.")
            problems += 1
        else:
            lines.append(f"- Codzienna kontrola działa: ostatni przebieg {run_at.date()} ({age} dni temu).")
    except (OSError, ValueError, KeyError):
        lines.append("> **ALARM:** brak pliku state/last_run.json, codzienna kontrola nigdy się nie wykonała.")
        problems += 1
    # 2. Źródła
    sources = json.loads((backend / "collector" / "sources.json").read_text(encoding="utf-8"))["sources"]
    try:
        fresh = set(json.loads((state / "last_run.json").read_text(encoding="utf-8"))["fresh"])
    except (OSError, ValueError, KeyError):
        fresh = set()
    silent = [s["id"] for s in sources if s["id"] not in fresh]
    lines.append(f"- Źródła stron: {len(sources)}; pobrane w ostatnim przebiegu: {len(sources) - len(silent)}.")
    if silent:
        lines.append(f"  - Nie pobrały się: {', '.join(silent)}.")
        problems += 1
    try:
        health = json.loads((state / "source_health.json").read_text(encoding="utf-8"))
    except (OSError, ValueError):
        health = {}
    for sid, h in sorted(health.items()):
        lines.append(f"  - Problem ze stroną `{sid}` od {h.get('since')} ({h.get('kind')}): {h.get('detail')}")
        problems += 1
    # 3. Oferty
    findings = offer_lifecycle.run(backend / "offers", now.date())
    total = len(list((backend / "offers").glob("*.json")))
    by = {k: sum(1 for f in findings if f["kind"] == k) for k in ("expired", "expiring", "stale")}
    lines.append(f"- Oferty: {total}; wygasłe {by['expired']}, kończące się w 3 dni {by['expiring']}, nieświeże (ponad 7 dni bez potwierdzenia) {by['stale']}.")
    problems += sum(by.values()) > 0
    for f in findings[:20]:
        lines.append(f"  - `{f['offer_id']}`: {f['detail']}")
    # 4. Weryfikacja krzyżowa (jeśli włączona)
    cross = cross_check.run(backend, fetch, cross_cfg)
    if cross:
        lines.append("")
        lines.append(cross_check.markdown(cross).rstrip())
        problems += sum(1 for r in cross if r[1] == "disagree")
    lines += ["", "Wniosek: " + ("wszystko w porządku." if problems == 0 else f"{problems} spraw do przejrzenia.")]
    return "\n".join(lines) + "\n", problems


def main():
    text, problems = build(BACKEND, datetime.now(timezone.utc))
    (HERE / "weekly-report.md").write_text(text, encoding="utf-8")
    print(text)
    return 0


if __name__ == "__main__":
    sys.exit(main())
