import unittest
import Start_Sunday_Room as app


class ScopeTest(unittest.TestCase):
    def test_public_logo_survives_and_private_links_are_omitted(self):
        safe = 'https://fixture.invalid/image?size=80'
        self.assertEqual(safe, app.validate_metadata_url(safe))
        for suffix in ('image?%74oken=x', 'image?X-Amz-Signature=x', 'image#token=x',
                       'base/live/a/b/video', '%6dovie/a/b/video', 'image?sig=x'):
            url = 'https://fixture.invalid/' + suffix
            self.assertIsNone(app.validate_metadata_url(url))
            with self.assertRaises(ValueError):
                app.validate_private_m3u('#EXTM3U\n' + url)

    def test_xml_entities_are_decoded_before_review(self):
        with self.assertRaises(ValueError):
            app.validate_private_xmltv('<tv><icon src="https://fixture.invalid/a?size=2&amp;to&#107;en=x"/></tv>')
