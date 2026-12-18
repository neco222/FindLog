"""No network, Android credentials or real Find Hub data are used."""
import json
import os
from pathlib import Path
import shutil
import subprocess
import sys
import tempfile
import unittest

import prepare
from prepare import git

ROOT = Path(sys.argv.pop(1)).resolve() if __name__ == "__main__" and len(sys.argv) > 1 else Path.cwd()
CTRL = Path(__file__).resolve().parents[1]


def commit(root, message):
    git(root, "add", "-A")
    git(root, "-c", "user.name=Test", "-c", "user.email=test@example.org", "commit", "-m", message)


class Pipeline(unittest.TestCase):
    def test_end_to_end(self):
        with tempfile.TemporaryDirectory() as tmp:
            d = Path(tmp)
            source, ctrl = d/"source", d/"ctrl"
            shutil.copytree(ROOT, source, ignore=shutil.ignore_patterns(".git", ".venv", "__pycache__", "data", "vendor", "ja"))
            (source/"README.ja.md").unlink(missing_ok=True)
            git(source, "init", "-q", "-b", "main")
            commit(source, "upstream baseline")
            git(source, "tag", "v3.23")
            git(d, "clone", "-q", str(source), str(ctrl))
            shutil.copytree(CTRL/"ja", ctrl/"ja", ignore=shutil.ignore_patterns("__pycache__"))
            shutil.rmtree(ctrl/".github")
            shutil.copytree(CTRL/".github", ctrl/".github")
            shutil.copy2(CTRL/"README.ja.md", ctrl)
            commit(ctrl, "overlay")

            def run(n, published="", translate=None):
                return prepare.prepare(ctrl, prepare.ORIGIN, d/f"run-{n}"/"prepared",
                                       str(source), n, published, translate or self.fail)

            def published(state):
                git(ctrl, "update-ref", "refs/remotes/origin/ja", state["commit"])
                return state["version"]

            first = run(1)
            self.assertEqual(first["version"], "v3.23-jp.1")
            a = d/"run-1"/"candidate"
            self.assertIn("位置情報", (a/"web/static/app.js").read_text())
            self.assertIn('applicationId "com.tagtracker.app.jp"', (a/"android/app/build.gradle").read_text())
            self.assertEqual((ctrl/".github/workflows/japanese-apk.yml").read_bytes(),
                             (a/".github/workflows/japanese-apk.yml").read_bytes())
            git(d, "clone", "-q", "--single-branch", "--branch", "ja",
                str(d/"run-1/prepared/candidate.bundle"), str(d/"clone"))
            self.assertEqual(git(d/"clone", "rev-parse", "HEAD"), first["commit"])
            self.assertIsNone(run(2, published(first)))
            java = source/"android/app/src/main/java/com/tagtracker/app/SettingsActivity.java"
            java.write_text(java.read_text().replace('heading("Legal & privacy");',
                             'heading("Test feature");\n        heading("Legal & privacy");'))
            (source/".github/workflows/untrusted.yml").write_text("not imported")
            commit(source, "upstream added a label")
            git(source, "tag", "v3.24")
            def translate(labels):
                self.assertEqual(labels, ["Test feature"])
                return {"Test feature":"テスト機能"}
            second = run(3, first["version"], translate)
            self.assertEqual(second["version"], "v3.24-jp.3")
            b = d/"run-3/candidate"
            self.assertIn('heading("テスト機能")', (b/java.relative_to(source)).read_text())
            self.assertFalse((b/".github/workflows/untrusted.yml").exists())
            (source/"README.md").write_text("change")
            commit(source, "upstream new commit, same tag")
            third = run(4, published(second))
            self.assertEqual(third["code"], 4)
            self.assertIn("Test feature", json.loads((d/"run-4/candidate/ja/cache.json").read_text()))
            java.write_text(java.read_text().replace('heading("7. App updates");', ""))
            commit(source, "broken hook")
            with self.assertRaises(ValueError):
                run(5, published(third))


if __name__ == "__main__":
    unittest.main()
