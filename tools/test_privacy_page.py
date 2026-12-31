"""Polityka prywatności: publikowana z migawką i podlinkowana w aplikacji pod tym samym adresem."""
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
STATIC = ROOT / "backend" / "publisher" / "static"


class PrivacyTest(unittest.TestCase):
    def test_strony_maja_administratora_i_kontakt(self):
        for name in ("prywatnosc.html", "privacy.html"):
            page = (STATIC / name).read_text(encoding="utf-8")
            self.assertIn("Michał Swatko", page)
            self.assertIn("atrianus+piggo@gmail.com", page)

    def test_aplikacja_linkuje_publikowana_strone(self):
        ui = (ROOT / "android-app/src/main/kotlin/pl/piggo/app/ui/Screens.kt").read_text(encoding="utf-8")
        self.assertIn("https://atrianus.github.io/lokaty/prywatnosc.html", ui)


if __name__ == "__main__":
    unittest.main()
