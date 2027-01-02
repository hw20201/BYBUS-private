import tempfile
import unittest
from pathlib import Path

from release_manifest import stage_release_apk


class ReleaseApkTest(unittest.TestCase):
    def test_repackage_removes_old_generated_names_without_rewriting_input(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            old = root / 'GuituBus-v1.8.18-arm64-v8a.apk'
            old.write_bytes(b'previous')
            (root / 'BYBUS-Android.apk').hardlink_to(old)
            (root / 'GuituBus-Android.apk').hardlink_to(old)
            source = root / 'app-release.apk'
            source.write_bytes(b'new')
            extra = root / 'GuituBus-PlayTest-475.apk'
            extra.write_bytes(b'unrelated')
            staged = stage_release_apk(source, root)
            self.assertEqual('GuituBus-Android.apk', staged.name)
            self.assertEqual(b'new', staged.read_bytes())
            self.assertEqual(b'unrelated', extra.read_bytes())
            self.assertEqual({source, extra, staged}, set(root.glob('*.apk')))
            self.assertEqual(staged, stage_release_apk(staged, root))
            self.assertEqual(b'new', staged.read_bytes())

    def test_alias_used_as_input_is_preserved(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            source = root / 'BYBUS-Android.apk'
            source.write_bytes(b'signed')
            self.assertEqual(b'signed', stage_release_apk(source, root).read_bytes())
            self.assertEqual(b'signed', source.read_bytes())
