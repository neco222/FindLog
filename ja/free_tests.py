"""Offline tests. Pass the path to a reviewed, rendered Japanese checkout."""
import csv
import gzip
import json
import os
from pathlib import Path
import sys
import tempfile
import time
import unittest
from unittest.mock import Mock, patch
from xml.etree import ElementTree as ET


class Edition(unittest.TestCase):
    def test_local_data(self):
        with tempfile.TemporaryDirectory() as tmp, patch.dict(
                os.environ, TT_DATA_DIR=tmp, TT_POLLING="0", TT_RCLONE_REMOTE=""):
            import server
            from server import db
            import tagapp

            self.assertEqual(db.DB_PATH.parent, Path(tmp).resolve())
            db.init()
            now = int(time.time())
            old, recent = now - 7 * 86400, now - 60
            tags = ["test-A", "test-B"]
            for i, tag in enumerate(tags):
                db.upsert_device(tag, tag)
                db.insert_locations(tag, [{"ts": ts, "lat": 1.0 + i, "lon": 2.0}
                                          for ts in (old, recent)])
            data = json.loads(tagapp.devices_json(30, False, False))
            self.assertEqual([d["id"] for d in data["devices"]], tags)
            self.assertFalse(any(d.get("locked") for d in data["devices"]))
            self.assertNotIn("license", data)
            for i, tag in enumerate(tags):
                points = json.loads(tagapp.history_json(tag, 0, 2**40))["points"]
                self.assertEqual([(p["ts"], p["lat"]) for p in points],
                                 [(old, 1.0 + i), (recent, 1.0 + i)])
                self.assertEqual(len(json.loads(tagapp.history_json(tag, old, old))["points"]), 1)
                csv_path, gpx_path = Path(tmp) / "track.csv", Path(tmp) / "track.gpx"
                self.assertEqual(tagapp.export_csv(str(csv_path), tag, 0, 2**40), 2)
                with csv_path.open(encoding="utf-8", newline="") as f:
                    self.assertEqual([(r["tag_id"], int(r["unix"])) for r in csv.DictReader(f)],
                                     [(tag, old), (tag, recent)])
                self.assertEqual(tagapp.export_gpx(str(gpx_path), tag, 0, 2**40), 2)
                self.assertEqual(len(ET.parse(gpx_path).findall(".//{*}trkpt")), 2)

            # Read actual compressed exports via a fake transport. No accounts or network.
            uploaded = []

            def capture(path, name, folder, **kwargs):
                with gzip.open(path, "rt", encoding="utf-8", newline="") as stream:
                    uploaded.extend((r["tag_id"], int(r["unix"])) for r in csv.DictReader(stream))

            drive, finder = Mock(), Mock()
            drive.DriveClient.return_value.upload.side_effect = capture
            finder.auth_state.return_value = {"signed_in": True}
            with patch.object(server, "drive_sync", drive, create=True), \
                    patch.object(server, "finder", finder, create=True):
                status = json.loads(tagapp.drive_status_json())
                self.assertFalse(status["on"])
                self.assertEqual(status["locations"], 4)
                self.assertEqual(status["scope"], "直近 24 時間の履歴")
                tagapp.set_drive_default(True)
                tagapp.drive_default_upload()
                self.assertCountEqual(uploaded, [(tag, recent) for tag in tags])
                uploaded.clear()
                tagapp.set_drive_full_history(True)
                self.assertEqual(json.loads(tagapp.drive_status_json())["scope"], "全期間の履歴")
                tagapp.drive_default_upload()
                self.assertCountEqual(uploaded, [(tag, ts) for tag in tags for ts in (old, recent)])
                uploaded.clear()
                tagapp.set_drive_full_history(False)
                tagapp.drive_default_upload()
                self.assertCountEqual(uploaded, [(tag, recent) for tag in tags])

    def test_map_and_android(self):
        self.assertFalse((ANDROID / "java/com/tagtracker/app/LicenseActivity.java").exists())
        files = [ANDROID / "AndroidManifest.xml", *(ANDROID / "java").rglob("*.java"),
                 ROOT / "web/index.html", ROOT / "web/help.html", ROOT / "web/static/app.js"]
        for path in files:
            with self.subTest(file=path):
                self.assertNotRegex(path.read_text("utf-8"),
                                    r'LicenseActivity|openLicense|Tag Tracker Pro|id="pro"|無料版|Pro 版')
        script = (ROOT / "web/static/app.js").read_text("utf-8")
        self.assertNotRegex(script, r"\blicensed?\b|\.locked\b")
        self.assertIn('data-h="custom"', (ROOT / "web/index.html").read_text("utf-8"))
        main = (ANDROID / "java/com/tagtracker/app/MainActivity.java").read_text("utf-8")
        for hook in ("TagApp.hasAppLock(this)", "UpdateChecker.checkDaily(this)",
                     '"history_json", deviceId, start, end)', "public void setParked("):
            self.assertIn(hook, main)


if __name__ == "__main__":
    ROOT = Path(sys.argv.pop(1)).resolve()
    ANDROID = ROOT / "android/app/src/main"
    sys.path[:0] = [str(ROOT), str(ANDROID / "python")]
    unittest.main()
