"""Weryfikacja krzyżowa: czy stawka oferty zweryfikowanej na stronie banku jest też w niezależnym źródle wtórnym.
Wskazówka, nie dowód: serwisy porównawcze spóźniają się o kilka dni, więc rozbieżność oznacza „sprawdź”, nie „błąd”.
Działa tylko przy "enabled": true w cross_sources.json. Tylko biblioteka standardowa; fetcher wstrzykiwany."""
import json
from pathlib import Path

import check_rates
import detect_changes

HERE = Path(__file__).resolve().parent


def run(backend, fetch, config=None):
    cfg = config if config is not None else json.loads((HERE / "cross_sources.json").read_text(encoding="utf-8"))
    if not cfg.get("enabled"):
        return []
    texts = {}
    for s in cfg["sources"]:
        try:
            texts.setdefault(s["bank_id"], []).append(detect_changes.html_to_text(fetch(s["url"])))
        except Exception as e:
            texts.setdefault(s["bank_id"], []).append(None)
    results = []
    for p in sorted((backend / "offers").glob("*.json")):
        o = json.loads(p.read_text(encoding="utf-8"))
        pages = [t for t in texts.get(o["bank_id"], []) if t and t.count("%") >= 3]
        if o.get("verification") != "verified" or o.get("rate_annual") is None or o["bank_id"] not in texts:
            continue
        if not pages:
            results.append((o["offer_id"], "unreadable", "źródło wtórne niedostępne lub bez oprocentowań"))
        elif any(check_rates.check_offer(o, t)[0] == "ok" for t in pages):
            results.append((o["offer_id"], "agree", f"stawka {o['rate_annual']}% jest też w źródle wtórnym"))
        else:
            results.append((o["offer_id"], "disagree", f"stawki {o['rate_annual']}% nie ma w źródle wtórnym (opóźnienie serwisu albo zmiana u banku)"))
    return results


def markdown(results):
    if not results:
        return ""
    order = {"disagree": 0, "unreadable": 1, "agree": 2}
    lines = ["## Weryfikacja krzyżowa stawek", ""]
    lines += [f"- **{st}** `{oid}`: {detail}" for oid, st, detail in sorted(results, key=lambda r: (order[r[1]], r[0]))]
    return "\n".join(lines) + "\n"
