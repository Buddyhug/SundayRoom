import importlib.util
import json
from pathlib import Path
from types import SimpleNamespace
import unittest

spec = importlib.util.spec_from_file_location("commissioner_install", Path(__file__).resolve().parents[1] / "tools/commissioner/install_board.py")
install = importlib.util.module_from_spec(spec)
spec.loader.exec_module(install)
BOARD = json.dumps({"pages": [{"title": "Fixture", "lines": ["A", "B"]}]}).encode()


class TransferTest(unittest.TestCase):
    def fake(self, tv=True, device_list=b"List of devices attached\nfixture\tdevice\n", model=b"SHIELD Android TV", failed=False, packages=None):
        calls = []
        installed = packages if packages is not None else [install.PACKAGES[0] if tv else install.PACKAGES[-1]]
        def run(args, data=None):
            calls.append((args, data))
            if args == ["devices"]:
                out = device_list
            elif args[-1] == "ro.product.model":
                out = model
            elif "pm" in args:
                out = b"package:/fixture/base.apk" if args[-1] in installed else b""
            else:
                return SimpleNamespace(returncode=1 if failed else 0, stdout=b"")
            return SimpleNamespace(returncode=0, stdout=out)
        return calls, run

    def test_existing_tv_only_board_is_streamed(self):
        calls, run = self.fake()
        self.assertEqual(install.PACKAGES[0], install.transfer(run, BOARD))
        args, data = calls[-1]
        self.assertEqual(BOARD, data)
        self.assertIn("commissioner-upload.tmp", args[-1])
        self.assertIn("mv files/commissioner-upload.tmp files/commissioner.json", args[-1])
        self.assertNotIn("/data/local/tmp", args[-1])
        self.assertTrue(all("install" not in args for args, _ in calls))

    def test_fallback_to_existing_debug(self):
        _, run = self.fake(tv=False)
        self.assertEqual(install.PACKAGES[-1], install.transfer(run, BOARD))

    def test_multiple_installed_requires_explicit_target_and_preview_supported(self):
        calls, run = self.fake(packages=install.PACKAGES)
        with self.assertRaises(OSError):
            install.transfer(run, BOARD)
        self.assertTrue(all(data is None for _, data in calls))
        self.assertEqual("com.sundayroom.app.tv.preview", install.transfer(run, BOARD, package="com.sundayroom.app.tv.preview"))
        self.assertIn("com.sundayroom.app.tv.preview", calls[-1][0][-1])

    def test_reject_other_device_and_multiple_without_selection(self):
        for kwargs in ({"model": b"Phone"}, {"device_list": b"one device\ntwo device\n"}):
            calls, run = self.fake(**kwargs)
            with self.assertRaises(OSError):
                install.transfer(run, BOARD)
            self.assertTrue(all(data is None for _, data in calls))

    def test_invalid_board_rejected_before_adb(self):
        calls, run = self.fake()
        for bad in (b"{}", b'{"pages":[]}', b'x' * (install.LIMIT + 1),
                    json.dumps({"pages": [{"title": "😀" * 61, "lines": ["x"]}]}).encode()):
            with self.assertRaises((ValueError, KeyError)):
                install.transfer(run, bad)
        self.assertFalse(calls)

    def test_transfer_failure_cleans_staging(self):
        calls, run = self.fake(failed=True)
        with self.assertRaises(OSError):
            install.transfer(run, BOARD)
        self.assertIn("rm -f files/commissioner-upload.tmp", calls[-1][0][-1])
