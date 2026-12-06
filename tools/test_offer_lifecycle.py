import sys, unittest
from datetime import date
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "backend" / "collector"))
import offer_lifecycle as L

TODAY = date(2026, 12, 10)


def offer(**kw):
    return {"offer_id": "b/x", "bank_id": "b", "last_verified_at": "2026-12-09T06:00:00Z", **kw}


class T(unittest.TestCase):
    def test_swieza_oferta_bez_uwag(self):
        self.assertIsNone(L.classify(offer(), TODAY))

    def test_wygasla(self):
        self.assertEqual(L.classify(offer(valid_until="2026-12-09"), TODAY)[0], "expired")

    def test_ostatni_dzien_jeszcze_obowiazuje(self):
        self.assertEqual(L.classify(offer(valid_until="2026-12-10"), TODAY)[0], "expiring")

    def test_wygasa_za_3_dni_ale_nie_za_4(self):
        self.assertEqual(L.classify(offer(valid_until="2026-12-13"), TODAY)[0], "expiring")
        self.assertIsNone(L.classify(offer(valid_until="2026-12-14"), TODAY))

    def test_nieswieza_weryfikacja_po_7_dniach(self):
        self.assertIsNone(L.classify(offer(last_verified_at="2026-12-03T00:00:00Z"), TODAY))
        self.assertEqual(L.classify(offer(last_verified_at="2026-12-02T00:00:00Z"), TODAY)[0], "stale")

    def test_brak_daty_weryfikacji(self):
        o = offer(); del o["last_verified_at"]
        self.assertEqual(L.classify(o, TODAY)[0], "stale")

    def test_raport_pusty_gdy_brak_uwag_i_grupuje_rodzaje(self):
        self.assertEqual(L.report([], TODAY), "")
        r = L.report([{"offer_id": "a/1", "kind": "stale", "detail": "x", "url": ""}, {"offer_id": "a/2", "kind": "expired", "detail": "y", "url": ""}], TODAY)
        self.assertLess(r.index("Wygasłe"), r.index("nieświeżą"))

    def test_prog_zgodny_z_silnikiem(self):
        src = (Path(__file__).resolve().parents[1] / "engine/src/main/kotlin/pl/lokaty/engine/Freshness.kt").read_text(encoding="utf-8")
        self.assertIn(f"STALE_DAYS = {L.STALE_DAYS}L", src)


class ConfirmFreshTest(unittest.TestCase):
    def test_odswieza_tylko_potwierdzone_oferty_ze_swiezej_strony(self):
        import json, tempfile
        from datetime import datetime, timezone
        sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "backend" / "collector"))
        import check_rates
        d = Path(tempfile.mkdtemp())
        (d / "offers").mkdir(); (d / "collector" / "state").mkdir(parents=True)
        (d / "collector" / "sources.json").write_text(json.dumps({"sources": [
            {"id": "a", "bank_id": "x", "url": "https://x.pl/a"}, {"id": "b", "bank_id": "x", "url": "https://x.pl/b"}]}), encoding="utf-8")
        (d / "collector" / "state" / "last_run.json").write_text(json.dumps({"fresh": ["a"]}), encoding="utf-8")
        old = "2026-11-01T00:00:00Z"
        for oid, url in [("x/ok", "https://x.pl/a"), ("x/stara-strona", "https://x.pl/b"), ("x/brak", "https://x.pl/a")]:
            (d / "offers" / (oid.replace("/", "__") + ".json")).write_text(json.dumps(
                {"offer_id": oid, "source_url": url, "last_verified_at": old, "verification": "verified"}), encoding="utf-8")
        results = [("x/ok", "verified", "ok", ""), ("x/stara-strona", "verified", "ok", ""), ("x/brak", "verified", "missing", "")]
        done = check_rates.confirm_fresh(d, results, datetime(2026, 12, 6, 6, 0, tzinfo=timezone.utc))
        self.assertEqual(done, ["x/ok"])
        got = {p.stem: json.loads(p.read_text(encoding="utf-8"))["last_verified_at"] for p in (d / "offers").glob("*.json")}
        self.assertEqual(got["x__ok"], "2026-12-06T06:00:00Z")
        self.assertEqual(got["x__stara-strona"], old)
        self.assertEqual(got["x__brak"], old)


if __name__ == "__main__":
    unittest.main()
