"""Statyczne kontrole kodu Androida (CI buduje aplikację dopiero po wgraniu, a te testy łapią typowe pomyłki wcześniej).

Sprawdzają spójność: wersja bazy Room i migracja, lista encji, wersje eksportu, odwołania do zasobów, uprawnienia i zadanie w tle.
"""
import re
import unittest
from pathlib import Path

APP = Path(__file__).resolve().parents[1] / "android-app" / "src" / "main"
KT = APP / "kotlin" / "pl" / "piggo" / "app"


def text(rel: str) -> str:
    return (KT / rel).read_text(encoding="utf-8")


class RoomTest(unittest.TestCase):
    def setUp(self):
        self.db = text("data/Database.kt")

    def test_wersja_bazy_i_migracja(self):
        version = int(re.search(r"version = (\d+), exportSchema", self.db).group(1))
        self.assertEqual(version, 5)
        migrations = [(int(a), int(b)) for a, b in re.findall(r"Migration\((\d+), (\d+)\)", self.db)]
        self.assertIn((2, 3), migrations)
        self.assertIn((3, 4), migrations)
        self.assertIn(".addMigrations(MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)", self.db)

    def test_cel_oszczedzania_w_encji_i_migracji(self):
        mig = re.search(r"MIGRATION_3_4.*?\n}\n", self.db, re.S).group(0)
        self.assertIn("ADD COLUMN `goalName` TEXT NOT NULL DEFAULT ''", mig)
        self.assertIn("ADD COLUMN `goalAmount` TEXT NOT NULL DEFAULT '0.00'", mig)
        self.assertRegex(self.db, r'val goalName: String = ""')
        self.assertRegex(self.db, r'val goalAmount: String = "0.00"')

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
        self.assertIn("const val VERSION = 4", self.b)
        self.assertIn('!in 1..VERSION', self.b)

    def test_cel_w_eksporcie_i_import_starego_pliku_bez_celu(self):
        self.assertIn('put("goalName"', self.b)
        self.assertIn('s.optString("goalName", "")', self.b)
        self.assertIn('if (s.has("goalAmount"))', self.b)

    def test_eksport_i_import_maja_wykluczone_i_odcisk(self):
        for needle in ('o.put("excluded"', 'o.optJSONArray("excluded")', '"lastNotifiedFingerprint"'):
            self.assertIn(needle, self.b)


class ZasobyTest(unittest.TestCase):
    def test_odwolania_do_drawable_istnieja(self):
        used = set()
        for f in KT.rglob("*.kt"):
            used |= set(re.findall(r"R\.drawable\.(\w+)", f.read_text(encoding="utf-8")))
        existing = {p.stem for p in (APP / "res" / "drawable").glob("*.xml")} | {p.stem for p in (APP / "res" / "drawable-nodpi").glob("*.png")}
        self.assertEqual(used - existing, set(), "brakujące zasoby")

    def test_manifest_ma_uprawnienia_powiadomien_i_sieci(self):
        m = (APP / "AndroidManifest.xml").read_text(encoding="utf-8")
        self.assertIn("android.permission.POST_NOTIFICATIONS", m)
        self.assertIn("android.permission.INTERNET", m)

    def test_zakladki_i_ekran_szczegolow(self):
        s = text("ui/Screens.kt")
        for label in ("Strategia", "Pomysły", "Oferty", "Mój plan", "Opcje"):
            self.assertIn(f'Text("{label}", maxLines = 1)', s)
        for old in ('Text("Ustawienia")', 'Text("Dane")', "Horyzont", "Próg powiadomienia"):
            self.assertNotIn(old, s)
        self.assertIn("OfferDetailScreen(", s)
        self.assertIn("BackHandler(", s)


class PowiadomieniaOpcjeTest(unittest.TestCase):
    def test_powiadomienia_o_kilku_lokatach_i_prog_w_opcjach(self):
        self.assertIn("multiLegNotify", text("data/AppPrefs.kt"))
        self.assertIn("maxLegs = 1", text("work/DailyCheckWorker.kt"))
        scr = text("ui/Screens.kt")
        self.assertIn("Powiadamiaj o strategiach z kilku lokat", scr)
        self.assertIn("Zapisz próg", scr)


class PrzypomnieniaOLokatachTest(unittest.TestCase):
    def test_przypomnienia_w_workerze_i_opcjach(self):
        w = text("work/DailyCheckWorker.kt")
        self.assertIn("Maturity.reminders", w)
        self.assertIn("markReminderSent", w)
        self.assertLess(w.index("remindAboutMaturity(repo"), w.index("repo.decision()"), "przypomnienia nie mogą zależeć od zatwierdzonej strategii")
        self.assertIn("Przypominaj o końcu lokaty", text("ui/Screens.kt"))
        self.assertIn("maturityDaysBefore", text("data/AppPrefs.kt"))
        self.assertIn("ID_MATURITY", text("work/Notifier.kt"))
        self.assertIn("Piggo przypomni Ci", text("ui/Screens.kt"))


class NowyWygladTest(unittest.TestCase):
    RES = KT.parents[3] / "res"

    def test_maskotki_i_nastroje(self):
        for n in ("mascot_sleeping", "mascot_growth", "mascot_happy"):
            self.assertTrue((self.RES / "drawable-nodpi" / f"{n}.png").exists(), n)
        c = text("ui/Components.kt")
        for needle in ("MascotModeler.mood", "R.drawable.mascot_sleeping", "R.drawable.mascot_growth", "Cel: $name", "RateBadge", "FormField"):
            self.assertIn(needle, c)
        self.assertIn("Mascot(state)", text("ui/Screens.kt"))
        self.assertIn("Mascot(state)", text("ui/PanelScreen.kt"))

    def test_paleta_z_makiety(self):
        t = text("ui/Theme.kt")
        for color in ("0xFF0F6B4F", "0xFFEEF7F2", "0xFFFFF4D6"):
            self.assertIn(color, t)
        self.assertIn("NavigationBarItemDefaults.colors", text("ui/Screens.kt"))
        self.assertIn("RateBadge(", text("ui/OfferScreens.kt"))


class PanelStrategiiTest(unittest.TestCase):
    def test_panel_historia_i_baza(self):
        db = text("data/Database.kt")
        self.assertIn("version = 5", db)
        self.assertIn("MIGRATION_4_5", db)
        self.assertIn("MIGRATION_4_5)", db.split("addMigrations(")[1].split("\n")[0])
        self.assertIn("HistoryEntity::class", db)
        self.assertIn("planJson", db)
        self.assertIn("VERSION = 4", text("data/Backup.kt"))
        self.assertIn('"history"', text("data/Backup.kt"))

    def test_start_na_panelu_i_przeniesienie_do_historii(self):
        scr = text("ui/Screens.kt")
        self.assertIn("TAB_PANEL else TAB_PROPOSALS", scr)
        self.assertIn("onChosen()", scr)
        vm = text("ui/MainViewModel.kt")
        self.assertIn('"Zastąpiona"', vm)
        self.assertIn('"Anulowana"', vm)
        self.assertIn("archiveIfExpired", vm)
        self.assertIn("archiveIfExpired", text("work/DailyCheckWorker.kt"))
        self.assertIn('"Zakończona"', text("data/Repository.kt"))
        panel = text("ui/PanelScreen.kt")
        for fragment in ("Zawarłem tę lokatę", "HowTo.steps", "Historia strategii", "Otwórz stronę oferty"):
            self.assertIn(fragment, panel)


class PodpisywanieTest(unittest.TestCase):
    ROOT = Path(__file__).resolve().parents[1]

    def test_pakiet_to_piggo_i_klucz_z_sekretow(self):
        g = (self.ROOT / "android-app" / "build.gradle.kts").read_text(encoding="utf-8")
        self.assertIn('namespace = "pl.piggo.app"', g)
        self.assertIn('applicationId = "pl.piggo.app"', g)
        for var in ("PIGGO_KEYSTORE_FILE", "PIGGO_KEYSTORE_PASSWORD", "PIGGO_KEY_ALIAS", "PIGGO_KEY_PASSWORD"):
            self.assertIn(var, g)
        self.assertNotRegex(g, r'storePassword = "[^"]')
        self.assertFalse(list(self.ROOT.glob("**/*.jks")) + list(self.ROOT.glob("**/*.keystore")), "klucz podpisu nie może trafić do repozytorium")

    def test_workflow_wydania_uzywa_sekretow_i_weryfikuje_podpis(self):
        w = (self.ROOT / ".github" / "workflows" / "release.yml").read_text(encoding="utf-8")
        self.assertIn("secrets.PIGGO_KEYSTORE_BASE64", w)
        self.assertIn("apksigner", w)
        self.assertIn("gh release create", w)
        self.assertIn("contents: write", w)


class WygladITozsamoscTest(unittest.TestCase):
    RES = KT.parents[3] / "res"

    def test_nazwa_i_maskotka(self):
        self.assertIn(">Piggo<", (self.RES / "values/strings.xml").read_text(encoding="utf-8"))
        self.assertTrue((self.RES / "drawable/ic_mascot.xml").exists())
        s = text("ui/Screens.kt")
        self.assertIn("R.drawable.mascot_happy", s)
        self.assertIn("Cześć, jestem Piggo!", s)

    def test_ikona_adaptacyjna_bez_odwolan_do_brakujacych_zasobow(self):
        icon = (self.RES / "mipmap-anydpi/ic_launcher.xml").read_text(encoding="utf-8")
        self.assertIn("@drawable/ic_launcher_foreground", icon)
        self.assertIn("@color/ic_launcher_background", icon)

    def test_cel_oszczedzania_w_interfejsie(self):
        s = text("ui/Screens.kt")
        for needle in ("GoalCard(state)", "Na co oszczędzasz?", "Ile to kosztuje (zł)", "Twój cel"):
            self.assertIn(needle, s)
        v = text("ui/MainViewModel.kt")
        self.assertIn("goalName: String, goalAmount: String", v)


class WprowadzenieIOpcjeTest(unittest.TestCase):
    def test_pierwsze_uruchomienie_wymusza_dane_planu(self):
        s = text("ui/Screens.kt")
        self.assertIn("if (!state.prefs.onboarded)", s)
        self.assertIn("OnboardingScreen(", s)
        # przycisk jest nieaktywny, dopóki wszystkie trzy pola nie są wypełnione
        self.assertIn("enabled = ready", s)
        self.assertIn('if (initial) ""', s)
        for label in ("Kwota do ulokowania (zł)", "Na ile miesięcy odkładasz pieniądze", "Powiadom mnie, gdy zyskam więcej o (zł)"):
            self.assertIn(label, s)

    def test_opcje_zawieraja_dane_i_podstawowe_ustawienia(self):
        s = text("ui/Screens.kt")
        for needle in ("Powiadamiaj o lepszej strategii", "Sprawdzaj tylko przez Wi", "ACTION_APP_NOTIFICATION_SETTINGS",
                       "ThemeMode.DARK", "Eksportuj dane do pliku", "Usuń wszystkie moje dane", "Pokaż wprowadzenie jeszcze raz", "Wersja aplikacji"):
            self.assertIn(needle, s)

    def test_ostrzezenie_o_nieswiezych_stawkach_w_aplikacji_i_powiadomieniu(self):
        self.assertIn("Freshness.staleOffers(", text("ui/Screens.kt"))
        w = text("work/DailyCheckWorker.kt")
        self.assertIn("Freshness.staleOffers(", w)
        self.assertIn("$staleNote", w)

    def test_wylaczone_powiadomienia_zatrzymuja_zadanie_w_tle(self):
        self.assertIn("notificationsEnabled) return Result.success()", text("work/DailyCheckWorker.kt"))

    def test_zakonczenie_wprowadzenia_i_usuniecie_danych_w_viewmodel(self):
        v = text("ui/MainViewModel.kt")
        self.assertRegex(v, r"fun completeOnboarding\([^)]*\)")
        self.assertIn("onboarded = true", v)
        self.assertIn("repo.deleteAllUserData()", v)
        self.assertIn("DailyCheckScheduler.schedule", v)


class PowiadomieniaTest(unittest.TestCase):
    def test_zadanie_w_tle_raz_na_dobe_z_siecia(self):
        a = text("work/DailyCheckScheduler.kt")
        self.assertIn("PeriodicWorkRequestBuilder<DailyCheckWorker>(1, TimeUnit.DAYS)", a)
        self.assertIn("NetworkType.CONNECTED", a)
        self.assertIn("NetworkType.UNMETERED", a)
        self.assertIn("DailyCheckScheduler.schedule", text("PiggoApp.kt"))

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
