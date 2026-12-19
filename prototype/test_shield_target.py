import unittest
from unittest.mock import patch
from subprocess import CompletedProcess
from tempfile import TemporaryDirectory
from pathlib import Path
import ShieldTarget as st
import ShieldDiagnostics as diag


def reply(text="", code=0):
    return CompletedProcess([], code, text)


class TargetTests(unittest.TestCase):
    @patch.dict("os.environ", SUNDAY_ROOM_TARGET="auto")
    def test_prefers_tv_and_falls_back(self):
        self.assertEqual(st.target(lambda args: reply("package:x")), st.TV)
        self.assertEqual(st.target(lambda a: reply("package:x" if a[-1]==st.BASE else "")), st.BASE)
        self.assertEqual(st.activity(st.TV), "com.sundayroom.app.tv/com.sundayroom.app.MainActivity")
        with self.assertRaises(OSError):
            st.target(lambda args: reply())

    @patch.dict("os.environ", SUNDAY_ROOM_TARGET="beta")
    def test_explicit_beta_target_never_falls_back_to_old_package(self):
        self.assertEqual(st.target(lambda a: reply("package:x" if a[-1] == st.BETA else "")), st.BETA)
        self.assertEqual(st.activity(st.BETA), "com.sundayroom.app.tv.beta/com.sundayroom.app.MainActivity")
        with self.assertRaises(OSError):
            st.target(lambda a: reply("package:x" if a[-1] == st.TV else ""))

    @patch.dict("os.environ", SUNDAY_ROOM_TARGET="preview")
    def test_explicit_preview_target_never_falls_back_to_beta(self):
        self.assertEqual(st.target(lambda a: reply("package:x" if a[-1] == st.PREVIEW else "")), st.PREVIEW)
        with self.assertRaises(OSError):
            st.target(lambda a: reply("package:x" if a[-1] == st.BETA else ""))

    def test_wrong_package_stale_or_broken_xml_cannot_pass(self):
        xml = '<hierarchy><node package="com.sundayroom.app" text="Game Day"/></hierarchy>UI dumped'
        self.assertFalse(st.screen(lambda a: reply(xml), st.TV))
        self.assertFalse(st.screen(lambda a: reply(xml, 1), st.BASE))
        self.assertFalse(st.screen(lambda a: reply(xml[:20]), st.BASE))
        self.assertEqual(st.screen(lambda a: reply(xml), st.BASE)[0]["text"], "Game Day")

    @patch("ShieldDiagnostics.time.sleep")
    def test_invalid_capture_never_replaces_previous_output(self, sleep):
        with TemporaryDirectory() as tmp:
            out = Path(tmp)/"report"
            out.write_text("previous")
            calls = [reply("device"), reply("package:x"), reply(), reply(), reply("password=bad")]
            with patch.object(diag, "_run", side_effect=calls) as run:
                self.assertNotEqual(diag.capture_timeline("adb", out)[0], 0)
                self.assertIn("rm", run.call_args_list[2].args[1])
            self.assertEqual(out.read_text(), "previous")
