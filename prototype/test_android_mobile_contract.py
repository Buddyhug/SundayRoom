import unittest
from AndroidMobileContract import artifact_checks, run_contract

class AndroidMobileContractTests(unittest.TestCase):
    def test_default_target_is_mobile_ready(self):
        report = run_contract()
        self.assertTrue(report["ok"], report)

    def test_tv_package_is_rejected_as_mobile_artifact(self):
        report = artifact_checks("package: name='com.sundayroom.app.tv'\nlaunchable-activity:")
        self.assertFalse(report[0]["ok"])
        self.assertTrue(report[1]["ok"])

    def test_dedicated_mobile_package_is_accepted(self):
        report = artifact_checks("package: name='com.sundayroom.app.mobile'\nlaunchable-activity:", "com.sundayroom.app.mobile")
        self.assertTrue(all(item["ok"] for item in report), report)

    def test_mobile_variant_allows_rotation_and_resize(self):
        report = run_contract()
        checks = {item["name"]: item["ok"] for item in report["checks"]}
        self.assertTrue(checks["mobile_rotation_enabled"])
        self.assertTrue(checks["mobile_resize_enabled"])

    def test_mobile_variant_supports_picture_in_picture(self):
        report = run_contract()
        checks = {item["name"]: item["ok"] for item in report["checks"]}
        self.assertTrue(checks["mobile_picture_in_picture_enabled"])

    def test_mobile_layouts_stack(self):
        report = run_contract()
        checks = {item["name"]: item["ok"] for item in report["checks"]}
        self.assertTrue(checks["mobile_game_day_stacks"])
        self.assertTrue(checks["mobile_expanded_stacks"])

    def test_mobile_navigation_scrolls(self):
        report = run_contract()
        checks = {item["name"]: item["ok"] for item in report["checks"]}
        self.assertTrue(checks["mobile_navigation_scrolls"])

    def test_mobile_system_back_uses_screen_stack(self):
        report = run_contract()
        checks = {item["name"]: item["ok"] for item in report["checks"]}
        self.assertTrue(checks["mobile_system_back_callback"])
        self.assertTrue(checks["mobile_back_uses_screen_stack"])

if __name__ == "__main__":
    unittest.main()
