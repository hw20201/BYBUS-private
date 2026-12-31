from pathlib import Path
import json
import re
import unittest

from release_notes import public_release_sections, render_release_notes, update_summary


class ReleaseNotesTest(unittest.TestCase):
    def test_maintained_release_notes_are_publishable(self):
        source = (Path(__file__).resolve().parent.parent / 'docs/release-notes.md').read_text(encoding='utf-8')
        result = render_release_notes({"versionName": "v1.6.1", "versionCode": 456}, source)
        self.assertIn("[下载完整安装包](", result)

    def test_current_release_history_matches_maintained_notes(self):
        root = Path(__file__).resolve().parent.parent
        gradle = (root / 'app/build.gradle.kts').read_text(encoding='utf-8')
        version_code = int(re.search(r'versionCode\s*=\s*(\d+)', gradle)[1])
        version_name = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)[1]
        history = json.loads((root / 'docs/update-history.json').read_text(encoding='utf-8'))
        entries = [entry for entry in history['versions'] if entry['versionCode'] == version_code]
        source = (root / 'docs/release-notes.md').read_text(encoding='utf-8')
        self.assertEqual(len(entries), 1)
        self.assertEqual(entries[0]['versionName'], version_name)
        self.assertEqual(entries[0]['notes'], update_summary(source))

    def test_github_groups_changes_but_manifest_retains_labels(self):
        source = "## 更新内容\n- [修复] 技能说明换行。\n- [新增] 饰品锁定。\n- [修复] 目录缺项。"
        self.assertEqual(
            update_summary(source),
            "- [修复] 技能说明换行。\n- [新增] 饰品锁定。\n- [修复] 目录缺项。",
        )
        result = render_release_notes({"versionName": "v1.1.9", "versionCode": 271}, source)
        self.assertTrue(result.startswith("## 新增\n\n- 饰品锁定。\n\n## 修复\n\n- 技能说明换行。\n- 目录缺项。"))
        self.assertIn("github.com/hw20201/BYBUS-private/releases/download/v1.1.9-build.271/GuituBus-Android.apk", result)
        self.assertNotIn("github.com/gravere/BYBUS/", result)
        self.assertIn("[下载完整安装包](", result)
        self.assertNotIn("（", result)
        self.assertNotIn("## 优化", result)

    def test_public_format_rejects_uncategorized_or_wordy_changes(self):
        for line in ("修复文字", "兼容：文字", "[优化] " + "字" * 43, "[新增]  "):
            with self.subTest(line=line), self.assertRaises(ValueError):
                public_release_sections("## 更新内容\n- " + line)
        with self.assertRaises(ValueError):
            public_release_sections("## 更新内容\n" + "- [更新] 一条。\n" * 9)

    def test_archived_older_labels_remain_readable(self):
        self.assertEqual(update_summary("## 更新内容\n- 兼容：旧说明。"), "- 兼容：旧说明。")


if __name__ == "__main__":
    unittest.main()
