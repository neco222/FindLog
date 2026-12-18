"""Run with python3 ja/web_tests.py path-to-unmodified-upstream."""
from pathlib import Path
import json
import re
import shutil
import subprocess
import sys
import tempfile
import unittest
import web_ja as web

ROOT = Path(sys.argv.pop(1)) if __name__ == "__main__" and len(sys.argv) > 1 else Path(".")


class WebTests(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)
        self.web = self.root / "web"
        shutil.copytree(ROOT / "web", self.web, symlinks=True)
        self.app = self.web / "static/app.js"
        self.index = self.web / "index.html"

    def test_views(self):
        app_before = self.app.read_text()
        ids = re.compile(r'\b(?:data-h|id)="[^"]+"')
        ids_before = ids.findall(self.index.read_text())
        self.assertEqual(web.missing(self.root), [])
        web.apply(self.root)
        self.assertEqual(web.missing(self.root), [])
        self.assertEqual(ids.findall(self.index.read_text()), ids_before)
        self.assertIn("移動履歴", self.index.read_text())
        self.assertIn("パスワード", (self.web / "login.html").read_text())
        self.assertIn("同意して設定を始める", (self.web / "help.html").read_text())
        self.assertTrue(all('<html lang="ja">' in p.read_text() for p in self.web.glob("*.html")))
        self.assertEqual(json.loads((self.web / "static/manifest.webmanifest").read_text())["lang"], "ja")
        app = self.app.read_text()
        tokens = re.compile(r"Native\b|NATIVE\.\w+|/api/[a-z-]+|\$\{[^{}']+\}")
        self.assertEqual(tokens.findall(app_before), tokens.findall(app))
        self.assertIn("最終検出", app)
        self.assertIn("確認間隔", app)
        self.assertIn("ja-JP", app)
        subprocess.run(["node", "--check", self.app], check=True)

    def test_future_strings(self):
        self.index.write_text(self.index.read_text().replace(
            "</aside>", '<button title="Open history" data-title="Tag" id="d">Search &amp; filter</button></aside>'))
        with self.app.open("a") as out:
            out.write("""
            const code = 'd';
            document.getElementById('h').textContent = `Found ${n} results`;
            document.getElementById('Tag').setAttribute('aria-label', 'Open history');
            alert("New feature");
            """)
        cache = {"Open history": '履歴を"開く"', "Search & filter": "検索と絞り込み",
                 "Found": "検索結果", "results": "件", "New feature": "新機能"}
        self.assertEqual(set(web.missing(self.root)), set(cache))
        with self.assertRaises(ValueError):
            web.apply(self.root)
        with self.assertRaises(ValueError):
            web.apply(self.root, dict(cache, results="結果<script>"))
        self.assertIn('<html lang="en">', self.index.read_text())
        web.apply(self.root, cache)
        app = self.app.read_text()
        self.assertIn("const code = 'd';", app)
        self.assertIn("getElementById('h').textContent = `検索結果 ${n} 件`", app)
        self.assertIn("getElementById('Tag').setAttribute('aria-label'", app)
        self.assertIn('title="履歴を&quot;開く&quot;" data-title="Tag" id="d">検索と絞り込み', self.index.read_text())

    def test_drift(self):
        self.app.write_text(self.app.read_text().replace("L.control.zoom({", "newZoomControl({"))
        with self.assertRaisesRegex(ValueError, "Upstream web code changed"):
            web.apply(self.root)
        self.assertIn('<html lang="en">', self.index.read_text())


if __name__ == "__main__":
    unittest.main()
