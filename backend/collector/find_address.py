"""Szukanie nowego adresu strony z lokatami, gdy stary przestał działać (404, przekierowanie, brak stawek).

Kolejność: (1) adres, na który przekierowuje stary, (2) linki ze strony głównej banku i z sitemap.xml zawierające „lokat”/„oszczędności”,
(3) sprawdzenie najlepszych kandydatów: strona musi się pobrać, zawierać słowo „lokat”, znaki % i najlepiej stawki znanych ofert banku.
Wynik to PROPOZYCJA dla właściciela (Issue); niczego nie podmienia sam. Tylko biblioteka standardowa. Fetcher jest wstrzykiwany (testy)."""
import re
import urllib.parse
from html.parser import HTMLParser

import check_rates
import detect_changes

WORDS = re.compile(r"lokat|oszcz[eę]dno|oszczednosci", re.I)
BAD = ("regulamin", ".pdf", "kalkulator", "walut", "firm", "biznes", "pomoc", "faq", "kontakt", "kariera", "blog", "cookie")
MAX_FETCHES = 8


class _Links(HTMLParser):
    def __init__(self):
        super().__init__()
        self.links, self._href, self._text = [], None, []

    def handle_starttag(self, tag, attrs):
        if tag == "a":
            self._href, self._text = dict(attrs).get("href"), []

    def handle_data(self, data):
        if self._href is not None:
            self._text.append(data)

    def handle_endtag(self, tag):
        if tag == "a" and self._href is not None:
            self.links.append((self._href, " ".join(self._text).strip()))
            self._href = None


def _host(url):
    return urllib.parse.urlsplit(url).netloc.lower().removeprefix("www.")


def _same_site(a, b):
    ha, hb = _host(a), _host(b)
    return ha == hb or ha.endswith("." + hb) or hb.endswith("." + ha)


def url_score(url):
    path = urllib.parse.urlsplit(url).path.lower()
    score = (3 if "lokat" in path else 0) + (1 if "oszcz" in path else 0) - sum(2 for b in BAD if b in path)
    return score - path.count("/") * 0.1  # krótsza ścieżka = bardziej ogólna strona produktu


def candidates(old_url, fetch, moved_to=None):
    root = "{0.scheme}://{0.netloc}".format(urllib.parse.urlsplit(old_url))
    found = {}
    if moved_to:
        found[moved_to] = 100
    try:
        parser = _Links()
        parser.feed(fetch(root + "/"))
        for href, text in parser.links:
            full = urllib.parse.urljoin(root + "/", (href or "").split("#")[0])
            if full.startswith("http") and _same_site(full, root) and (WORDS.search(full) or WORDS.search(text)):
                found.setdefault(full, url_score(full) + (1 if WORDS.search(text) else 0))
    except Exception:
        pass
    try:
        for loc in re.findall(r"<loc>\s*([^<\s]+)\s*</loc>", fetch(root + "/sitemap.xml")):
            if _same_site(loc, root) and WORDS.search(loc):
                found.setdefault(loc, url_score(loc))
    except Exception:
        pass
    found.pop(old_url, None)
    return [u for u, _ in sorted(found.items(), key=lambda kv: -kv[1])]


def verify(url, offers, fetch):
    """Pobiera kandydata i ocenia go. Zwraca słownik albo None, gdy strona się nie pobrała."""
    try:
        text = detect_changes.html_to_text(fetch(url))
    except Exception:
        return None
    matched = [o["offer_id"] for o in offers if check_rates.check_offer(o, text)[0] == "ok"]
    return {"url": url, "has_lokat": "lokat" in text.lower(), "percent_count": text.count("%"), "matched": matched}


def propose(alert, offers, fetch, moved_to=None):
    """Najlepszy kandydat na nowy adres dla źródła z alertu albo None. `offers`: oferty tego banku."""
    best, fetched = None, 0
    for url in candidates(alert["url"], fetch, moved_to):
        if fetched >= MAX_FETCHES:
            break
        fetched += 1
        v = verify(url, offers, fetch)
        if not v or not v["has_lokat"] or v["percent_count"] < 3:
            continue
        key = (len(v["matched"]), url == moved_to)
        if best is None or key > best[0]:
            best = (key, v)
    if best is None:
        return None
    v = best[1]
    v["confidence"] = "wysoka" if len(v["matched"]) >= 2 else "średnia" if v["matched"] else "niska"
    return v


def proposals_markdown(alerts, proposals):
    lines = []
    for a in alerts:
        p = proposals.get(a["id"])
        if p:
            lines.append(f"- **{a['bank_id']}** (`{a['id']}`): możliwy nowy adres {p['url']}. Zgodność: {p['confidence']}; "
                         f"znaleziono stawki {len(p['matched'])} z {p.get('known', '?')} znanych ofert banku. Sprawdź ręcznie przed podmianą.")
        else:
            lines.append(f"- **{a['bank_id']}** (`{a['id']}`): nie znalazłem kandydata na nowy adres, trzeba poszukać ręcznie.")
    return ("\n## Propozycje nowych adresów\n\n" + "\n".join(lines) + "\n") if lines else ""
