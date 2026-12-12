import sys, unittest
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "backend" / "collector"))
import render_fetch as R
import detect_changes as D


class T(unittest.TestCase):
    def test_robots_zabrania(self):
        self.assertFalse(R.allowed_by_robots("https://x.pl/a/b", lambda u: "User-agent: *\nDisallow: /a"))

    def test_robots_pozwala(self):
        self.assertTrue(R.allowed_by_robots("https://x.pl/b", lambda u: "User-agent: *\nDisallow: /a"))

    def test_blad_sieci_to_brak_pobrania(self):
        def boom(u): raise OSError("x")
        self.assertFalse(R.allowed_by_robots("https://x.pl/b", boom))

    def test_zrodlo_render_nie_uzywa_zwyklego_fetchera_ale_testowy_tak(self):
        called = []
        def f(url): called.append(url); return "<p>" + "Lokata 3% " * 40 + "</p>"
        import tempfile
        with tempfile.TemporaryDirectory() as d:
            st, _ = D.check({"id": "s", "bank_id": "b", "url": "https://x.pl/", "render": True}, Path(d), f)
        self.assertEqual(st, "new"); self.assertEqual(called, ["https://x.pl/"])

    def test_zrodla_ing_sa_renderowane(self):
        import json
        s = json.loads((Path(__file__).resolve().parents[1] / "backend/collector/sources.json").read_text(encoding="utf-8"))["sources"]
        self.assertTrue(all(x.get("render") for x in s if x["bank_id"] == "ing-bsk"))


if __name__ == "__main__":
    unittest.main()
