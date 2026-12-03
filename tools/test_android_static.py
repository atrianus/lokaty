"""Statyczne kontrole kodu Androida (CI buduje aplikację dopiero po wgraniu, a te testy łapią typowe pomyłki wcześniej).

Sprawdzają spójność: wersja bazy Room i migracja, lista encji, wersje eksportu, odwołania do zasobów, uprawnienia i zadanie w tle.
"""
import re
import unittest
from pathlib import Path

APP = Path(__file__).resolve().parents[1] / "android-app" / "src" / "main"
KT = APP / "kotlin" / "pl" / "lokaty" / "app"


def text(rel: str) -> str:
    return (KT / rel).read_text(encoding="utf-8")


class RoomTest(unittest.TestCase):
    def setUp(self):
        self.db = text("data/Database.kt")

    def test_wersja_bazy_i_migracja(self):
        version = int(re.search(r"version = (\d+), exportSchema", self.db).group(1))
        self.assertEqual(version, 3)
        migrations = [(int(a), int(b)) for a, b in re.findall(r"Migration\((\d+), (\d+)\)", self.db)]
        self.assertIn((2, 3), migrations)
        self.assertIn(".addMigrations(MIGRATION_2_3)", self.db)

    def test_wszystkie_encje_zarejestrowane(self):
        declared = set(re.findall(r"@Entity\(tableName = \"(\w+)\"\)\s*data class (\w+)", self.db))
        listed = set(re.search(r"entities = \[(.*?)\]", self.db, re.S).group(1).replace("::class", "").replace(" ", "").split(","))
        self.assertEqual({name for _, name in declared}, listed)

    def test_migracja_tworzy_te_same_kolumny_co_encje(self):
        mig = re.search(r"MIGRATION_2_3.*?\n}\n", self.db, re.S).group(0)
        self.assertIn("`excluded_offer`", mig)
        for col in ("offerId", "excludedAt"):
            self.assertIn(f"`{col}` TEXT NOT NULL", mig)
        self.assertIn("ADD COLUMN `lastNotifiedFingerprint` TEXT", mig)
        self.assertRegex(self.db, r"val lastNotifiedFingerprint: String\? = null")
        self.assertRegex(self.db, r"data class ExcludedEntity\(\s*@PrimaryKey val offerId: String,\s*val excludedAt: String,")

    def test_import_zastepuje_tez_wykluczone(self):
        self.assertIn("d.clearExcluded()", self.db)
        self.assertIn("excluded.forEach { d.exclude(it) }", self.db)


class BackupTest(unittest.TestCase):
    def setUp(self):
        self.b = text("data/Backup.kt")

    def test_stary_eksport_nadal_sie_importuje(self):
        self.assertIn("const val VERSION = 2", self.b)
        self.assertIn('!in 1..VERSION', self.b)

    def test_eksport_i_import_maja_wykluczone_i_odcisk(self):
        for needle in ('o.put("excluded"', 'o.optJSONArray("excluded")', '"lastNotifiedFingerprint"'):
            self.assertIn(needle, self.b)


class ZasobyTest(unittest.TestCase):
    def test_odwolania_do_drawable_istnieja(self):
        used = set()
        for f in KT.rglob("*.kt"):
            used |= set(re.findall(r"R\.drawable\.(\w+)", f.read_text(encoding="utf-8")))
        existing = {p.stem for p in (APP / "res" / "drawable").glob("*.xml")}
        self.assertEqual(used - existing, set(), "brakujące zasoby")

    def test_manifest_ma_uprawnienia_powiadomien_i_sieci(self):
        m = (APP / "AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn("android.permission.POST_NOTIFICATIONS", m)
        self.assertIn("android.permission.INTERNET", m)

    def test_zakladki_i_ekran_szczegolow(self):
        s = text("ui/Screens.kt")
        for label in ("Strategie", "Oferty", "Ustawienia", "Dane"):
            self.assertIn(f'Text("{label}")', s)
        self.assertIn("OfferDetailScreen(", s)
        self.assertIn("BackHandler(", s)


class PowiadomieniaTest(unittest.TestCase):
    def test_zadanie_w_tle_raz_na_dobe_z_siecia(self):
        a = text("LokatyApp.kt")
        self.assertIn("PeriodicWorkRequestBuilder<DailyCheckWorker>(1, TimeUnit.DAYS)", a)
        self.assertIn("NetworkType.CONNECTED", a)

    def test_worker_uzywa_wykluczen_i_zapisuje_odcisk_tylko_po_wyslaniu(self):
        w = text("work/DailyCheckWorker.kt")
        self.assertIn("repo.excludedIds()", w)
        self.assertRegex(w, r"if \(posted\) \{[^}]*lastNotifiedFingerprint = best\.fingerprint", )

    def test_kazde_wywolanie_planu_i_kontroli_przekazuje_wykluczone(self):
        for rel in ("ui/MainViewModel.kt", "work/DailyCheckWorker.kt"):
            src = text(rel)
            for call in re.findall(r"repo\.(?:plan|check|breakOptions)\(([^\n]*)\)", src):
                self.assertIn("excluded", call.lower(), f"{rel}: {call}")


if __name__ == "__main__":
    unittest.main()
