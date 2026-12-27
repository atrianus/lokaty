"""Parsery deterministyczne: z tekstu strony banku (zapisanego przez wykrywacz zmian)
wyciągają stawkę, termin, kwoty i daty. Tylko biblioteka standardowa.

Każdy parser zwraca {offer_id: {pola}}. Pusty wynik oznacza „strona się zmieniła”,
nigdy „oferty nie ma”: nic się wtedy nie zmienia automatycznie, tylko trafia do raportu."""
import re
from datetime import date
from decimal import Decimal

MONTHS = {"stycznia": 1, "lutego": 2, "marca": 3, "kwietnia": 4, "maja": 5, "czerwca": 6, "lipca": 7,
          "sierpnia": 8, "września": 9, "października": 10, "listopada": 11, "grudnia": 12}


def norm(text):
    return re.sub(r"\s+", " ", text.replace("\xa0", " "))


def rate(s):
    """„3,4” -> „3.40”"""
    return str(Decimal(s.replace(",", ".")).quantize(Decimal("0.01")))


def money(s):
    digits = re.sub(r"\D", "", s)
    return digits or None


def pl_date(day, month_name, year):
    return date(int(year), MONTHS[month_name.lower()], int(day)).isoformat()


def alior_nowe_srodki(text):
    t = norm(text)
    m = re.search(r"Oprocentowanie lokaty wynosi:(.{0,200}?)Lokata", t) or re.search(r"Oprocentowanie lokaty wynosi:(.{0,200})", t)
    if not m:
        return {}
    pairs = re.findall(r"(\d+(?:,\d+)?)\s*%\s*na\s*(\d+)\s*dni", m.group(1))
    lo = re.search(r"Minimalna kwota lokaty wynosi\s*([\d ]+?)\s*zł", t)
    hi = re.search(r"oddzielnie dla każdego z dostępnych okresów, wynosi\s*([\d ]+?)\s*zł", t)
    frm = re.search(r"otwartych od (\d{1,2}) (\w+) (\d{4}) r", t)
    try:
        valid_from = pl_date(*frm.groups()) if frm else None
    except (KeyError, ValueError):
        valid_from = None
    out = {}
    for r, days in pairs:
        out[f"alior/nowe-srodki-{days}d"] = {**({"valid_from": valid_from} if valid_from else {}),
            "rate_annual": rate(r), "term": {"value": int(days), "unit": "days"},
            "amount_min": money(lo.group(1)) if lo else None, "amount_max": money(hi.group(1)) if hi else None}
    return out


def pko_bp_nowe_srodki(text):
    t = norm(text)
    pairs = re.findall(r"(\d+(?:,\d+)?)\s*%\s*w skali roku\s*na\s*(\d+)\s*mies", t)
    amt = re.search(r"od\s*(\d+)\s*tys\. zł\s*do\s*maks\.\s*(\d+)\s*tys\. zł", t)
    per = re.search(r"Okres oferowania\s*(\d{2})\.(\d{2})(?:\.\d{4})?\s*-\s*(\d{2})\.(\d{2})\.(\d{4})", t)
    valid_from = valid_until = None
    if per:
        d1, m1, d2, m2, y = map(int, per.groups())
        valid_until = date(y, m2, d2).isoformat()
        valid_from = date(y - 1 if m1 > m2 else y, m1, d1).isoformat()
    out = {}
    for r, months in pairs:
        f = {"rate_annual": rate(r), "term": {"value": int(months), "unit": "months"},
             "amount_min": str(int(amt.group(1)) * 1000) if amt else None,
             "amount_max": str(int(amt.group(2)) * 1000) if amt else None}
        if valid_from:
            f["valid_from"], f["valid_until"] = valid_from, valid_until
        out[f"pko-bp/nowe-srodki-{months}m"] = f
    return out


def mbank_promo_3m(text):
    t = norm(text)
    hi_rate = re.search(r"(\d+,\d+)\s*%\s*w skali roku\s*[-–]\s*jeśli w chwili składania wniosku o lokatę promocyjną jesteś posiadaczem", t)
    lo_rate = re.search(r"(\d+,\d+)\s*%\s*w skali roku\s*[-–]\s*jeśli w chwili składania wniosku o lokatę promocyjną nie jesteś posiadaczem", t)
    lo = re.search(r"minimalną kwotę jednej lokaty\s*([\d ]+?)\s*PLN", t)
    hi = re.search(r"Maksymalna kwota wszystkich lokat promocyjnych, które możesz założyć w ramach promocji:\s*([\d ]+?)\s*PLN", t)
    until = re.search(r"Do promocji możesz przystąpić do (\d{2})\.(\d{2})\.(\d{4})", t)
    base = {"term": {"value": 3, "unit": "months"},
            "amount_min": money(lo.group(1)) if lo else None, "amount_max": money(hi.group(1)) if hi else None}
    frm = re.search(r"obowiązuje od (\d{2})\.(\d{2})\.(\d{4})", t)
    if frm:
        base["valid_from"] = date(int(frm.group(3)), int(frm.group(2)), int(frm.group(1))).isoformat()
    if until:
        base["valid_until"] = date(int(until.group(3)), int(until.group(2)), int(until.group(1))).isoformat()
    out = {}
    if hi_rate:
        out["mbank/promo-3m-intensive"] = {**base, "rate_annual": rate(hi_rate.group(1))}
    if lo_rate:
        out["mbank/promo-3m-standard"] = {**base, "rate_annual": rate(lo_rate.group(1))}
    return out


def pekao_lokuj_z_nami_7(text):
    t = norm(text)
    r = re.search(r"(\d+(?:,\d+)?)\s*%\s*w skali roku na\s*(\d+)\s*miesi", t)
    lo = re.search(r"minimalna kwota lokaty to\s*([\d. ]+?)\s*zł", t)
    hi = re.search(r"maksymalnie na lokatę możesz wpłacić\s*([\d. ]+?)\s*zł", t)
    frm = re.search(r"przystąpić od (\d{1,2}) (\w+) (\d{4}) r\.", t)
    until = re.search(r"umowę lokaty możesz zawrzeć do (\d{1,2}) (\w+) (\d{4}) r\.", t)
    if not r:
        return {}
    f = {"rate_annual": rate(r.group(1)), "term": {"value": int(r.group(2)), "unit": "months"},
         "amount_min": money(lo.group(1)) if lo else None, "amount_max": money(hi.group(1)) if hi else None}
    try:
        if frm:
            f["valid_from"] = pl_date(*frm.groups())
        if until:
            f["valid_until"] = pl_date(*until.groups())
    except (KeyError, ValueError):
        pass
    return {"pekao/lokuj-z-nami-7": f}


def velobank_nowe_srodki(text):
    t = norm(text)
    m = re.search(r"Promocja „Lokata na Nowe Środki” \(edycja [\d/]+\) trwa (\d{1,2})\.(\d{1,2})\.(\d{4}) r\. do (\d{1,2})\.(\d{1,2})\.(\d{4}) r\..{0,300}?oprocentowaniem promocyjnym w skali roku:(.{0,200}?)\. Minimalna", t)
    if not m:
        return {}
    d1, m1, y1, d2, m2, y2 = map(int, m.groups()[:6])
    pairs = re.findall(r"(\d+(?:,\d+)?)\s*%\s*na\s*(\d+)\s*(miesi)", m.group(7))
    hi = re.search(r"maksymalnie 3 lokaty do ([\d ]+?)\s*zł każda", t)
    lo = re.search(r"([\d ]+?)\s*zł \(w bankowości internetowej", t)
    out = {}
    for r, n, _ in pairs:
        out[f"velobank/nowe-srodki-{n}m"] = {
            "rate_annual": rate(r), "term": {"value": int(n), "unit": "months"},
            "amount_min": money(lo.group(1).split("zł")[-1]) if lo else None,
            "amount_max": money(hi.group(1)) if hi else None,
            "valid_from": date(y1, m1, d1).isoformat(), "valid_until": date(y2, m2, d2).isoformat()}
    return out


def toyota_lokata_plus(text):
    """Tabela „Okres (w miesiącach) 1 3 6 … od 2 000 zł 3,80% 4,30% …”. Zwracane tylko terminy do 12 mies. (24 i 36 mies. nie ma w aplikacji)."""
    t = norm(text)
    m = re.search(r"Okres \(w miesiącach\)\s*((?:\d+\s+)+)od\s+([\d ]+?)\s*zł\s*((?:\d+,\d+\s*%\s*)+)", t)
    if not m:
        return {}
    terms = m.group(1).split()
    rates = re.findall(r"(\d+,\d+)\s*%", m.group(3))
    if len(terms) != len(rates):
        return {}
    out = {}
    for n, r in zip(terms, rates):
        if int(n) <= 12:
            out[f"toyota-bank/lokata-plus-{n}m"] = {"rate_annual": rate(r), "term": {"value": int(n), "unit": "months"},
                                                    "amount_min": money(m.group(2))}
    return out


def pocztowy_lokaty_terminowe(text):
    """Promocja „na dzień dobry” (stała stawka, okres promocji) oraz lokaty 3 i 12 mies. ze stawkami online (Pocztowy24 i aplikacja)."""
    t = norm(text)
    out = {}
    promo = re.search(r"Promocyjna Lokata na dzień dobry III Lokata na okres (\d+) mies\w+, dostępna dla nowych Klientów, którzy w okresie od (\d{2})\.(\d{2})\.(\d{4}) r\. do (\d{2})\.(\d{2})\.(\d{4}) r\..{0,400}?Wysokość oprocentowania (\d+,\d+)\s*%", t)
    if promo:
        n, d1, m1, y1, d2, m2, y2, r = promo.groups()
        amt = re.search(r"od (\d[\d ]*?) zł do (\d[\d ]*?) zł", t)
        out[f"bank-pocztowy/promocyjna-na-dzien-dobry-iii-{n}m"] = {
            "rate_annual": rate(r), "term": {"value": int(n), "unit": "months"},
            "amount_min": money(amt.group(1)) if amt else None, "amount_max": money(amt.group(2)) if amt else None,
            "valid_from": date(int(y1), int(m1), int(d1)).isoformat(), "valid_until": date(int(y2), int(m2), int(d2)).isoformat()}
    low = re.search(r"Najniższa kwota lokaty to (\d[\d ]*?) zł", t)
    for n in (3, 12):
        m = re.search(rf"Lokata {n} miesięczn\w+ Lokata {n} miesięczn\w+ Załóż lokatę.{{0,300}}?Pocztowy24 i mobilnej Pocztowy (\d+,\d+)\s*%", t)
        if m:
            out[f"bank-pocztowy/lokata-{n}m"] = {"rate_annual": rate(m.group(1)), "term": {"value": n, "unit": "months"},
                                                 "amount_min": money(low.group(1)) if low else None}
    return out


# source_id -> (parser, prefiks offer_id obsługiwany przez parser)
PARSERS = {
    "alior-nowe-srodki": (alior_nowe_srodki, "alior/nowe-srodki-"),
    "pko-bp-nowe-srodki": (pko_bp_nowe_srodki, "pko-bp/nowe-srodki-"),
    "mbank-promo-3m": (mbank_promo_3m, "mbank/promo-3m-"),
    "velobank-nowe-srodki": (velobank_nowe_srodki, "velobank/nowe-srodki-"),
    "pekao-lokuj-z-nami-7": (pekao_lokuj_z_nami_7, "pekao/lokuj-z-nami-"),
    "toyota-lokata-plus": (toyota_lokata_plus, "toyota-bank/lokata-plus-"),
    "pocztowy-lokaty-terminowe": (pocztowy_lokaty_terminowe, "bank-pocztowy/"),
}
