import json, sys, tempfile, unittest
from datetime import datetime, timezone
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "backend" / "collector"))
import cross_check, weekly_report

NOW = datetime(2026, 12, 7, 6, 0, tzinfo=timezone.utc)
PAGE = "<html><body>" + "<p>Lokata 3,30% w skali roku.</p>" * 6 + "</body></html>"


def backend(run_at="2026-12-06T05:30:00Z", fresh=("a",), offers=None):
    d = Path(tempfile.mkdtemp())
    (d / "offers").mkdir(); (d / "collector" / "state").mkdir(parents=True)
    (d / "collector" / "state" / "last_run.json").write_text(json.dumps({"run_at": run_at, "fresh": list(fresh)}), encoding="utf-8")
    (d / "collector" / "sources.json").write_text(json.dumps({"sources": [{"id": "a", "bank_id": "b", "url": "https://x"}]}), encoding="utf-8")
    for o in offers or [{"offer_id": "b/x", "bank_id": "b", "verification": "verified", "rate_annual": "3.30", "last_verified_at": "2026-12-06T05:00:00Z"}]:
        (d / "offers" / (o["offer_id"].replace("/", "__") + ".json")).write_text(json.dumps(o), encoding="utf-8")
    return d


class Cross(unittest.TestCase):
    CFG = {"enabled": True, "sources": [{"id": "s", "bank_id": "b", "url": "https://x"}]}

    def test_wylaczone_nic_nie_pobiera(self):
        def boom(u): raise AssertionError("nie powinno pobierać")
        self.assertEqual(cross_check.run(backend(), boom, {"enabled": False, "sources": self.CFG["sources"]}), [])

    def test_zgodnosc_i_rozbieznosc(self):
        self.assertEqual(cross_check.run(backend(), lambda u: PAGE, self.CFG)[0][1], "agree")
        self.assertEqual(cross_check.run(backend(), lambda u: PAGE.replace("3,30", "2,10"), self.CFG)[0][1], "disagree")

    def test_niedostepne_zrodlo_to_nie_rozbieznosc(self):
        def f(u): raise OSError("x")
        self.assertEqual(cross_check.run(backend(), f, self.CFG)[0][1], "unreadable")

    def test_domyslna_konfiguracja_jest_wylaczona_i_poprawna(self):
        cfg = json.loads((Path(cross_check.HERE) / "cross_sources.json").read_text(encoding="utf-8"))
        self.assertFalse(cfg["enabled"])
        banks = {b["bank_id"] for b in json.loads((Path(cross_check.HERE).parent / "banks.json").read_text(encoding="utf-8"))["banks"]}
        for s in cfg["sources"]:
            self.assertIn(s["bank_id"], banks)


class Weekly(unittest.TestCase):
    def test_zdrowy_system(self):
        text, problems = weekly_report.build(backend(), NOW, cross_cfg={"enabled": False, "sources": []})
        self.assertEqual(problems, 0)
        self.assertIn("Codzienna kontrola działa", text)

    def test_alarm_gdy_codzienna_kontrola_stoi(self):
        text, problems = weekly_report.build(backend(run_at="2026-11-30T05:30:00Z"), NOW, cross_cfg={"enabled": False, "sources": []})
        self.assertIn("ALARM", text)
        self.assertGreaterEqual(problems, 1)

    def test_brak_pliku_last_run_to_alarm(self):
        d = backend(); (d / "collector" / "state" / "last_run.json").unlink()
        self.assertIn("ALARM", weekly_report.build(d, NOW, cross_cfg={"enabled": False, "sources": []})[0])

    def test_zrodla_ktore_sie_nie_pobraly(self):
        text, _ = weekly_report.build(backend(fresh=()), NOW, cross_cfg={"enabled": False, "sources": []})
        self.assertIn("Nie pobrały się", text)


if __name__ == "__main__":
    unittest.main()
