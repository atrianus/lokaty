import sys, unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "backend" / "collector"))
import find_address as fa

HOME = '<html><body><a href="/kariera">Kariera</a><a href="/klienci/oszczednosci/lokaty-nowe">Lokaty</a><a href="/regulamin-lokat.pdf">Regulamin lokat</a><a href="https://obcy.pl/lokaty">Lokaty obce</a></body></html>'
GOOD = "<html><body><h1>Lokaty</h1>" + "<p>Lokata na nowe środki 3,30% w skali roku. Lokata 3,50% w skali roku.</p>" * 6 + "</body></html>"
OFFERS = [{"offer_id": "b/a", "rate_annual": "3.30"}, {"offer_id": "b/b", "rate_annual": "3.50"}, {"offer_id": "b/c", "rate_annual": "9.99"}]
ALERT = {"id": "s", "bank_id": "b", "url": "https://bank.pl/stara/lokaty"}


def fetcher(pages):
    def f(u):
        if u in pages:
            return pages[u]
        raise OSError("404")
    return f


class T(unittest.TestCase):
    def test_kandydaci_ze_strony_glownej_bez_obcych_i_pdf_na_koncu(self):
        c = fa.candidates(ALERT["url"], fetcher({"https://bank.pl/": HOME}))
        self.assertEqual(c[0], "https://bank.pl/klienci/oszczednosci/lokaty-nowe")
        self.assertNotIn("https://obcy.pl/lokaty", c)
        self.assertEqual(c[-1], "https://bank.pl/regulamin-lokat.pdf")

    def test_sitemap_dodaje_kandydatow(self):
        sm = "<urlset><url><loc>https://bank.pl/oferta/lokaty</loc></url><url><loc>https://bank.pl/o-nas</loc></url></urlset>"
        c = fa.candidates(ALERT["url"], fetcher({"https://bank.pl/sitemap.xml": sm}))
        self.assertEqual(c, ["https://bank.pl/oferta/lokaty"])

    def test_propozycja_z_dopasowaniem_stawek(self):
        pages = {"https://bank.pl/": HOME, "https://bank.pl/klienci/oszczednosci/lokaty-nowe": GOOD}
        p = fa.propose(ALERT, OFFERS, fetcher(pages))
        self.assertEqual(p["url"], "https://bank.pl/klienci/oszczednosci/lokaty-nowe")
        self.assertEqual(p["matched"], ["b/a", "b/b"])
        self.assertEqual(p["confidence"], "wysoka")

    def test_strona_bez_lokat_i_procentow_nie_jest_propozycja(self):
        pages = {"https://bank.pl/": HOME, "https://bank.pl/klienci/oszczednosci/lokaty-nowe": "<html><body>" + "Witamy w banku. " * 30 + "</body></html>"}
        self.assertIsNone(fa.propose(ALERT, OFFERS, fetcher(pages)))

    def test_przekierowanie_ma_pierwszenstwo_przy_remisie(self):
        pages = {"https://bank.pl/nowy": GOOD, "https://bank.pl/": HOME, "https://bank.pl/klienci/oszczednosci/lokaty-nowe": GOOD}
        self.assertEqual(fa.propose(ALERT, OFFERS, fetcher(pages), moved_to="https://bank.pl/nowy")["url"], "https://bank.pl/nowy")

    def test_brak_kandydata_daje_komunikat(self):
        md = fa.proposals_markdown([ALERT], {"s": None})
        self.assertIn("nie znalazłem", md)
        self.assertEqual(fa.proposals_markdown([], {}), "")


if __name__ == "__main__":
    unittest.main()
