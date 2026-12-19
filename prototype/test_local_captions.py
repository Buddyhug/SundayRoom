import json
import tempfile
import unittest
import wave
from pathlib import Path
from unittest.mock import patch

from LocalCaptions import translate, read_cues, edit_distance


class OfflineTest(unittest.TestCase):
    def setUp(self):
        tmp = tempfile.TemporaryDirectory()
        self.addCleanup(tmp.cleanup)
        self.audio = Path(tmp.name) / 'private.wav'
        with wave.open(str(self.audio), 'wb') as clip:
            clip.setparams((1, 2, 16000, 0, 'NONE', ''))
            clip.writeframes(bytes(32000))
        self.args = (self.audio, self.audio, self.audio, 'nl')

    @patch('LocalCaptions.subprocess.run')
    def test_no_consent_or_existing_file(self, run):
        with self.assertRaises(ValueError):
            translate(*self.args)
        output = self.audio.with_suffix('.srt')
        output.write_text('keep')
        with self.assertRaises(ValueError):
            translate(*self.args, consent=True, output=output)
        run.assert_not_called()
        self.assertEqual('keep', output.read_text())

    def test_private_captions_only_in_explicit_export(self):
        def fake(command, **options):
            self.assertIn('-tr', command)
            p = Path(command[command.index('-of') + 1]).with_suffix('.srt')
            p.write_text('1\n00:00:00,000 --> 00:00:00,990\nPrivate sentence.')
        with patch('LocalCaptions.subprocess.run', side_effect=fake):
            out = self.audio.with_suffix('.srt')
            report = translate(*self.args, consent=True, output=out)
            self.assertIn('Private', out.read_text())
            self.assertNotIn('private', json.dumps(report).lower())
            self.assertEqual(1, report['cues'])

    def test_quality_and_invalid_times(self):
        self.assertEqual(0.25, edit_distance('The ball is red.', 'The ball is blue.'))
        for bad in ('00:00:60,999', '00:00:00,000', '00:00:50,000', 'bad'):
            self.audio.write_text('1\n00:00:00,000 --> ' + bad + '\nText')
            with self.assertRaises(ValueError):
                read_cues(self.audio, 1000)
