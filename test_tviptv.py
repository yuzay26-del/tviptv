import os
import tempfile
import unittest
from unittest.mock import call, patch

import tviptv as tv


class PlaylistTests(unittest.TestCase):
    entry = {"url": "https://example.org/live", "attrs": {}, "name": "TV"}

    def test_retry_delays(self):
        with patch.object(tv, "_probe", side_effect=TimeoutError), patch.object(tv.time, "sleep") as sleep:
            self.assertFalse(tv.is_alive(self.entry, 1)[0])
            self.assertEqual(sleep.call_args_list, [call(1), call(2), call(3)])

    def test_segment(self):
        url = self.entry["url"]
        for body, expected in [(b"<HTML>error", None), (b"G" * 188, 0)]:
            responses = [(200, url, b"#EXTM3U\n#EXTINF:5,\na.ts"), (200, url, body)]
            with patch.object(tv, "fetch", side_effect=responses):
                self.assertEqual(tv._probe(self.entry, 1, True), expected)

    def test_world_queue(self):
        entries = range(13000)
        original = tv.cf.wait

        def bounded(pending, **kwargs):
            self.assertLessEqual(len(pending), 32)
            return original(pending, **kwargs)

        with patch.object(tv.cf, "wait", bounded), patch.object(tv, "_quick_alive", lambda i, t: i % 2 == 0):
            results = sorted(tv._scan_world(entries, 16, 1))
        self.assertEqual(results, [(i, i % 2 == 0) for i in entries])

    def test_empty_update_preserves_file_without_state(self):
        with tempfile.TemporaryDirectory() as root, patch.object(tv, "WWW", root), \
                patch.object(tv, "STATE_FILE", os.path.join(root, "state.json")), \
                patch.object(tv, "log"), patch.object(tv, "conf", return_value=tv.DEFAULTS), \
                patch.object(tv, "build", return_value=("", 0, [], 0, {})):
            path = os.path.join(root, tv.DEFAULTS["playlist_name"])
            with open(path, "w") as f:
                f.write("old")
            self.assertFalse(tv.update())
            with open(path) as f:
                self.assertEqual(f.read(), "old")
