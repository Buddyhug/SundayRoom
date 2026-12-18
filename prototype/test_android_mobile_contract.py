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

if __name__ == "__main__":
    unittest.main()
