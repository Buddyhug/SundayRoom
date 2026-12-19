import unittest
from pathlib import Path

from AndroidTvContract import ROOT, artifact_checks, parse_badging, run_contract, source_checks


GOOD_BADGING = """package: name='com.sundayroom.app.tv' versionCode='1' versionName='0.1.0-tv'
application: label='Sunday Room' icon='res/drawable/ic_sunday_room_launcher.xml' banner='res/drawable/ic_sunday_room_banner.xml'
launchable-activity: name='com.sundayroom.app.MainActivity'
leanback-launchable-activity: name='com.sundayroom.app.MainActivity'
uses-feature: name='android.software.leanback'
uses-feature-not-required: name='android.hardware.touchscreen'
"""


class AndroidTvContractTests(unittest.TestCase):
    def test_source_contract_matches_tv_variant(self):
        self.assertTrue(all(check["ok"] for check in source_checks(ROOT)))
        report = run_contract(ROOT)
        self.assertTrue(report["ok"])
        self.assertTrue(report["redacted"])

    def test_badging_contract_requires_tv_identity_and_launcher(self):
        self.assertEqual("com.sundayroom.app.tv", parse_badging(GOOD_BADGING)["package"])
        self.assertTrue(all(check["ok"] for check in artifact_checks(GOOD_BADGING)))

    def test_beta_requires_separate_identity_and_visible_label(self):
        beta = (
            GOOD_BADGING.replace("com.sundayroom.app.tv", "com.sundayroom.app.tv.beta")
            .replace("0.1.0-tv", "0.1.0-tv-beta")
            .replace("label='Sunday Room'", "label='Sunday Room Beta'")
        )
        self.assertTrue(all(check["ok"] for check in artifact_checks(beta, beta=True)))
        self.assertFalse(all(check["ok"] for check in artifact_checks(beta)))
        self.assertFalse(all(check["ok"] for check in artifact_checks(GOOD_BADGING, beta=True)))

    def test_preview_does_not_collide_with_existing_packages(self):
        preview = (
            GOOD_BADGING.replace("com.sundayroom.app.tv", "com.sundayroom.app.tv.preview")
            .replace("0.1.0-tv", "0.1.0-tv-preview")
            .replace("label='Sunday Room'", "label='Sunday Room Preview'")
        )
        self.assertTrue(all(check["ok"] for check in artifact_checks(preview, preview=True)))
        self.assertFalse(all(check["ok"] for check in artifact_checks(preview, beta=True)))
        self.assertFalse(all(check["ok"] for check in artifact_checks(GOOD_BADGING, preview=True)))

    def test_badging_contract_rejects_non_tv_package(self):
        checks = artifact_checks(GOOD_BADGING.replace("com.sundayroom.app.tv", "com.sundayroom.app"))
        self.assertFalse(next(check["ok"] for check in checks if check["name"] == "android_tv_application_id"))


if __name__ == "__main__":
    unittest.main()
