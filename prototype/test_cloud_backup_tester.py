import json
import subprocess
import sys
import unittest
from pathlib import Path

from CloudBackupTester import run_suite


class CloudBackupTesterTests(unittest.TestCase):
    def test_fixture_suite_passes_without_plaintext(self):
        report = run_suite()
        self.assertTrue(report['ok'])
        self.assertEqual(8, report['passed'])
        self.assertNotIn('sundayroom-backup-v1', json.dumps(report).lower())

    def test_cli_is_machine_readable_and_redacted(self):
        script = Path(__file__).with_name('CloudBackupTester.py')
        result = subprocess.run(
            [sys.executable, str(script), '--json'],
            check=False,
            capture_output=True,
            text=True,
        )
        self.assertEqual(0, result.returncode)
        self.assertTrue(json.loads(result.stdout)['ok'])
        self.assertNotIn('https://', result.stdout.lower())


if __name__ == '__main__':
    unittest.main()
