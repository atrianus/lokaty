import sys, tempfile, unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "backend" / "collector"))
import detect_changes as d

PAGE = "<html><head><title>x</title><script>var a=1;</script></head><body><h1>Lokata</h1><p>" + "Oprocentowanie 3,30% w skali roku. " * 10 + "</p></body></html>"
SRC = {"id": "t", "bank_id": "b", "url": "http://x"}


class T(unittest.TestCase):
    def setUp(self):
        self.dir = Path(tempfile.mkdtemp())

    def test_tekst_bez_skryptow(self):
        t = d.html_to_text(PAGE)
        self.assertIn("Oprocentowanie 3,30%", t)
        self.assertNotIn("var a", t)

    def test_nowa_potem_bez_zmian_potem_zmiana(self):
        self.assertEqual(d.check(SRC, self.dir, lambda u: PAGE)[0], "new")
        self.assertEqual(d.check(SRC, self.dir, lambda u: PAGE)[0], "unchanged")
        self.assertEqual(d.check(SRC, self.dir, lambda u: PAGE.replace("3,30", "3,50"))[0], "changed")

    def test_blad_pobrania_nie_przerywa(self):
        def boom(u): raise OSError("brak sieci")
        res = d.run([SRC, {**SRC, "id": "u"}], self.dir, boom)
        self.assertEqual([r["status"] for r in res], ["error", "error"])

    def test_pusta_strona_to_blad(self):
        self.assertEqual(d.check(SRC, self.dir, lambda u: "<html></html>")[0], "error")

    def test_raport_zmiany_na_gorze(self):
        r = d.report([{**SRC, "status": "unchanged", "detail": "a"}, {**SRC, "id": "z", "status": "changed", "detail": "b"}], "dziś")
        self.assertLess(r.index("changed"), r.index("unchanged"))

    def test_404_to_problem_gone(self):
        import urllib.error
        def nf(u): raise urllib.error.HTTPError(u, 404, "Not Found", None, None)
        res = d.run([SRC], self.dir, nf)
        self.assertEqual(res[0]["problem"][0], "gone")

    def test_przekierowanie_na_inna_sciezke(self):
        def f(u):
            d.FINAL_URL[u] = "https://x.pl/nowy/adres"
            return PAGE
        src = {**SRC, "url": "https://x.pl/stary"}
        self.assertEqual(d.run([src], self.dir, f)[0]["problem"][0], "moved")

    def test_przekierowanie_tylko_www_i_slash_to_nie_problem(self):
        def f(u):
            d.FINAL_URL[u] = "https://www.x.pl/stary/"
            return PAGE
        src = {**SRC, "url": "https://x.pl/stary"}
        self.assertIsNone(d.run([src], self.dir, f)[0]["problem"])

    def test_brak_oprocentowania_na_stronie(self):
        page = "<html><body><p>" + "Zapraszamy do naszego banku, sprawdź ofertę. " * 10 + "</p></body></html>"
        self.assertEqual(d.run([SRC], self.dir, lambda u: page)[0]["problem"][0], "no_rates")

    def test_alert_dopiero_po_kolejnych_dniach_i_znika_po_naprawie(self):
        import urllib.error
        hp = self.dir / "health.json"
        def nf(u): raise urllib.error.HTTPError(u, 404, "Not Found", None, None)
        self.assertEqual(d.update_health(d.run([SRC], self.dir, nf), hp, "2026-12-05"), [])
        a = d.update_health(d.run([SRC], self.dir, nf), hp, "2026-12-06")
        self.assertEqual(len(a), 1)
        self.assertEqual(a[0]["since"], "2026-12-05")
        self.assertIn("sources.json", d.alerts_markdown(a))
        self.assertEqual(d.update_health(d.run([SRC], self.dir, lambda u: PAGE), hp, "2026-12-07"), [])
        self.assertEqual(d.alerts_markdown([]), "")

    def test_zwykla_awaria_sieci_zglaszana_po_trzech_dniach(self):
        hp = self.dir / "health.json"
        def boom(u): raise OSError("brak sieci")
        out = [d.update_health(d.run([SRC], self.dir, boom), hp, f"2026-12-0{i}") for i in (1, 2, 3)]
        self.assertEqual([len(x) for x in out], [0, 0, 1])

    def test_przebudowa_strony_alert_od_razu_i_utrzymany_kilka_dni(self):
        hp = self.dir / "health.json"
        big = "<html><body><p>" + "Lokata 3,30% w skali roku. " * 40 + "</p></body></html>"
        d.check(SRC, self.dir, lambda u: big)
        small = "<html><body><p>" + "Lokata, nowa wersja strony bez tabeli. 3,3% " * 6 + "</p></body></html>"
        res = d.run([SRC], self.dir, lambda u: small)
        self.assertEqual(res[0]["problem"][0], "structure")
        self.assertEqual(len(d.update_health(res, hp, "2026-12-05")), 1)
        # kolejne dni: strona już się nie zmienia, alert wciąż trwa (ttl), potem znika
        days = [len(d.update_health(d.run([SRC], self.dir, lambda u: small), hp, f"2026-12-0{i}")) for i in (6, 7, 8, 9)]
        self.assertEqual(days, [1, 1, 1, 0])

    def test_zmiana_samej_stawki_to_nie_przebudowa(self):
        d.check(SRC, self.dir, lambda u: PAGE)
        self.assertIsNone(d.run([SRC], self.dir, lambda u: PAGE.replace("3,30", "3,50"))[0]["problem"])

    def test_sources_poprawne(self):
        import json
        s = json.loads((Path(d.HERE) / "sources.json").read_text(encoding="utf-8"))["sources"]
        ids = [x["id"] for x in s]
        self.assertEqual(len(ids), len(set(ids)))
        banks = {b["bank_id"] for b in json.loads((d.HERE.parent / "banks.json").read_text(encoding="utf-8"))["banks"]}
        for x in s:
            self.assertIn(x["bank_id"], banks)
            self.assertTrue(x["url"].startswith("https://"))


if __name__ == "__main__":
    unittest.main()
