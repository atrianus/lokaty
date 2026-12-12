"""Wykrywacz zmian stron ofert: pobiera strony z sources.json, porównuje tekst
z poprzednim dniem i zapisuje raport. Tylko biblioteka standardowa."""
import hashlib, json, re, sys, urllib.error, urllib.parse, urllib.request
from datetime import datetime, timezone
from html.parser import HTMLParser
from pathlib import Path

HERE = Path(__file__).resolve().parent
SKIP = {"script", "style", "noscript", "svg", "head"}


class _Text(HTMLParser):
    def __init__(self):
        super().__init__()
        self.parts, self.depth = [], 0

    def handle_starttag(self, tag, attrs):
        if tag in SKIP:
            self.depth += 1

    def handle_endtag(self, tag):
        if tag in SKIP and self.depth:
            self.depth -= 1

    def handle_data(self, data):
        if not self.depth and data.strip():
            self.parts.append(data.strip())


def html_to_text(html):
    p = _Text()
    p.feed(html)
    return re.sub(r"[ \t ]+", " ", "\n".join(p.parts))


FINAL_URL = {}  # adres docelowy po przekierowaniach (uzupełnia fetch; testowe fetchery go nie ustawiają)


def fetch(url):
    req = urllib.request.Request(url, headers={"User-Agent": "lokaty-change-detector/1.0 (+https://github.com/atrianus/lokaty)"})
    with urllib.request.urlopen(req, timeout=30) as r:
        FINAL_URL[url] = r.geturl()
        return r.read().decode(r.headers.get_content_charset() or "utf-8", "replace")


def _norm(url):
    u = urllib.parse.urlsplit(url)
    return (u.netloc.lower().removeprefix("www."), u.path.rstrip("/").lower())


def structure_change(old, new):
    """Czy strona wygląda na przebudowaną (a nie tylko zmienioną stawką)? Zwraca ("structure", opis) albo None.
    Sygnały: rozmiar tekstu poza zakresem 0,5–2× poprzedniego, ponad połowa mniej znaków %, zniknięcie słowa „lokat”."""
    if not old or len(old) < 200:
        return None
    lo, ln = len(old), len(new)
    if ln < 0.5 * lo or ln > 2 * lo:
        return "structure", f"rozmiar tekstu strony zmienił się z {lo} na {ln} znaków (przebudowa strony?)"
    po, pn = old.count("%"), new.count("%")
    if po >= 3 and pn < 0.5 * po:
        return "structure", f"liczba oprocentowań na stronie spadła z {po} do {pn}"
    if "lokat" in old.lower() and "lokat" not in new.lower():
        return "structure", "ze strony zniknęło słowo „lokat” (inna podstrona lub przebudowa)"
    return None


def diagnose(source, error=None, text=None):
    """Czy adres strony przestał umożliwiać pobranie oferty? Zwraca (rodzaj, opis) albo None.
    Rodzaje: gone (404/410), moved (przekierowanie na inną ścieżkę), no_rates (brak znaku %), other (inne błędy)."""
    if error is not None:
        if isinstance(error, urllib.error.HTTPError) and error.code in (404, 410):
            return "gone", f"HTTP {error.code}: strona nie istnieje pod tym adresem"
        return "other", f"{type(error).__name__}: {error}"
    final = FINAL_URL.get(source["url"])
    if final and _norm(final) != _norm(source["url"]):
        return "moved", f"adres przekierowuje na {final}"
    if text is not None and len(text) < 200:
        return "other", "za mało tekstu (strona wymaga skryptów lub zablokowała pobranie)"
    if text is not None and "%" not in text:
        return "no_rates", "na stronie nie ma już żadnego oprocentowania (znaku %)"
    return None


def check(source, state_dir, fetcher=fetch):
    """Zwraca (status, szczegół). status: new | unchanged | changed | error."""
    st, d, _ = check_ex(source, state_dir, fetcher)
    return st, d


def check_ex(source, state_dir, fetcher=fetch):
    """Jak check, plus trzeci element: diagnoza problemu z adresem (diagnose) albo None."""
    FINAL_URL.pop(source["url"], None)
    if source.get("render") and fetcher is fetch:  # strona renderowana skryptami: przeglądarka (render_fetch.py)
        import render_fetch
        fetcher = lambda url: render_fetch.fetch_rendered(url, final_url_sink=FINAL_URL)
    try:
        text = html_to_text(fetcher(source["url"]))
    except Exception as e:  # jedna strona nie może zatrzymać reszty
        return "error", f"{type(e).__name__}: {e}", diagnose(source, error=e)
    path = state_dir / f"{source['id']}.txt"
    old = path.read_text(encoding="utf-8") if path.exists() else None
    problem = diagnose(source, text=text) or structure_change(old, text)
    st, d = _compare(source, state_dir, text)
    return st, d, problem


def _compare(source, state_dir, text):
    path = state_dir / f"{source['id']}.txt"
    if len(text) < 200:
        return "error", f"za mało tekstu ({len(text)} znaków: {text[:150]!r}); strona wymaga skryptów lub zablokowała pobranie"
    old = path.read_text(encoding="utf-8") if path.exists() else None
    path.write_text(text, encoding="utf-8")
    if old is None:
        return "new", hashlib.sha256(text.encode()).hexdigest()[:12]
    return ("unchanged" if old == text else "changed"), hashlib.sha256(text.encode()).hexdigest()[:12]


def run(sources, state_dir, fetcher=fetch):
    state_dir.mkdir(parents=True, exist_ok=True)
    results = []
    for s in sources:
        st, d, prob = check_ex(s, state_dir, fetcher)
        results.append({**s, "status": st, "detail": d, "problem": prob})
    return results


# ile kolejnych dni z problemem, zanim zgłosimy właścicielowi (pojedyncza awaria strony to nie zmiana adresu)
THRESHOLD = {"gone": 2, "moved": 2, "no_rates": 2, "other": 3, "structure": 1}
STRUCTURE_TTL = 3  # alert o przebudowie trzymamy tyle dni, mimo że porównanie z „wczoraj” już jest czyste


def update_health(results, health_path, today):
    """Liczy kolejne dni z problemem dla każdego źródła. Zwraca listę alertów do zgłoszenia."""
    try:
        health = json.loads(health_path.read_text(encoding="utf-8"))
    except (OSError, ValueError):
        health = {}
    alerts = []
    for r in results:
        h = health.get(r["id"], {})
        if r.get("problem"):
            kind, msg = r["problem"]
            h = {"fails": h.get("fails", 0) + 1, "since": h.get("since", today), "kind": kind, "detail": msg}
            if kind == "structure":
                h["ttl"] = STRUCTURE_TTL
            if h["fails"] >= THRESHOLD[kind]:
                alerts.append({"id": r["id"], "bank_id": r["bank_id"], "url": r["url"], **h})
            health[r["id"]] = h
        elif h.get("kind") == "structure" and h.get("ttl", 0) > 0:
            h["ttl"] -= 1
            health[r["id"]] = h
            alerts.append({"id": r["id"], "bank_id": r["bank_id"], "url": r["url"], **h})
        else:
            health.pop(r["id"], None)
    ids = {r["id"] for r in results}
    health = {k: v for k, v in health.items() if k in ids}
    health_path.parent.mkdir(parents=True, exist_ok=True)
    health_path.write_text(json.dumps(health, ensure_ascii=False, indent=2, sort_keys=True), encoding="utf-8")
    return alerts


def alerts_markdown(alerts):
    if not alerts:
        return ""
    lines = ["## Adres strony z lokatami do sprawdzenia", "",
             "Poniższe strony przestały umożliwiać pobranie aktualnej oferty. Znajdź nowy adres strony z lokatami banku",
             "i podmień `url` w `backend/collector/sources.json` (oraz `source_url` w ofertach tego banku).", ""]
    for a in alerts:
        lines.append(f"- **{a['bank_id']}** (`{a['id']}`), od {a['since']}, kolejny dzień z rzędu: {a['fails']}. {a['detail']}. Adres: {a['url']}")
    return "\n".join(lines) + "\n"


def report(results, now=None):
    now = now or datetime.now(timezone.utc).strftime("%Y-%m-%d %H:%M UTC")
    lines = [f"# Raport zmian ofert ({now})", ""]
    order = {"changed": 0, "error": 1, "new": 2, "unchanged": 3}
    for r in sorted(results, key=lambda r: order[r["status"]]):
        lines.append(f"- **{r['status']}** `{r['id']}` ({r['bank_id']}): {r['detail']}")
    return "\n".join(lines) + "\n"


def main():
    sources = json.loads((HERE / "sources.json").read_text(encoding="utf-8"))["sources"]
    results = run(sources, HERE / "state")
    (HERE / "report.md").write_text(report(results), encoding="utf-8")
    alerts = update_health(results, HERE / "state" / "source_health.json", datetime.now(timezone.utc).strftime("%Y-%m-%d"))
    extra = ""
    if alerts:
        try:  # szukanie nowego adresu nigdy nie psuje przebiegu
            import find_address
            offers = [json.loads(p.read_text(encoding="utf-8")) for p in sorted((HERE.parent / "offers").glob("*.json"))]
            proposals = {}
            for a in alerts:
                mine = [o for o in offers if o["bank_id"] == a["bank_id"]]
                moved = re.search(r"przekierowuje na (\S+)", a["detail"])
                p = find_address.propose(a, mine, fetch, moved.group(1) if moved else None)
                if p:
                    p["known"] = len(mine)
                proposals[a["id"]] = p
            extra = find_address.proposals_markdown(alerts, proposals)
        except Exception as e:
            extra = f"\n(Szukanie nowego adresu nie powiodło się: {type(e).__name__}: {e})\n"
    (HERE / "alerts.md").write_text(alerts_markdown(alerts) + extra if alerts else "", encoding="utf-8")
    # strony pobrane poprawnie w TYM przebiegu (synchronizacja ofert używa tylko takich)
    (HERE / "state" / "last_run.json").write_text(json.dumps({
        "run_at": datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ"),
        "fresh": sorted(r["id"] for r in results if r["status"] != "error")}, indent=2), encoding="utf-8")
    print(report(results))
    return 0  # błędy pojedynczych stron nie psują przebiegu


if __name__ == "__main__":
    sys.exit(main())
