"""Check preview-only callback registration and player isolation."""
import pathlib
import unittest
import xml.etree.ElementTree as ET

ROOT = pathlib.Path(__file__).resolve().parents[1]
SOURCE = (ROOT / 'app/src/main/java/com/sundayroom/app/MainActivity.kt').read_text()
ANDROID = '{http://schemas.android.com/apk/res/android}'

def function(name):
    return SOURCE.split(f'private fun {name}(',1)[1].split('\n    }',1)[0]

class YahooSignInPreviewTest(unittest.TestCase):
    def test_callback_is_preview_specific(self):
        manifest=ET.parse(ROOT / 'app/src/androidTvPreview/AndroidManifest.xml').getroot()
        data=manifest.find('.//intent-filter/data')
        self.assertEqual('com.sundayroom.app.tv.preview',data.get(ANDROID+'scheme'))
        self.assertEqual('oauth',data.get(ANDROID+'host'))
        self.assertEqual('/yahoo',data.get(ANDROID+'path'))
        self.assertNotIn('com.sundayroom.app.tv.preview://oauth/yahoo', (ROOT / 'app/src/main/AndroidManifest.xml').read_text())

    def test_tv_client_entry_is_explicit_and_session_only(self):
        self.assertIn('button("Enter Yahoo Client ID") { showYahooClientIdDialog() }', SOURCE)
        dialog = function('showYahooClientIdDialog')
        self.assertIn('input.requestFocus()', dialog)
        self.assertIn('showSoftInput(input', dialog)
        self.assertIn('isSaveEnabled = false', dialog)
        self.assertIn('yahooClientId = null', function('clearYahooSignIn'))
        self.assertNotIn('saveLocalPreference(', dialog)

    def test_callback_clears_intent_and_never_controls_playback(self):
        callback=function('handleYahooCallback')
        self.assertIn('intent.data = null', callback)
        self.assertIn('yahooAuthGate.isCurrent(request)', callback)
        for name in ('startYahooSignIn','clearYahooSignIn','handleYahooCallback'):
            body=function(name)
            for op in ('playChannel(', 'player.prepare(', 'setMediaItem(', 'attachPlayer(', 'saveLocalPreference('):
                self.assertNotIn(op,body)
        self.assertIn('clearYahooSignIn()', SOURCE.split('override fun onDestroy()',1)[1])
