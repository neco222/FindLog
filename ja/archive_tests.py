"""Offline Find Hub reconciliation tests. Run with python3 -B ja/archive_tests.py."""
from importlib.util import find_spec
import json
import os
from pathlib import Path
from types import SimpleNamespace
import sys
import tempfile
import time
import unittest
from unittest.mock import DEFAULT, patch


ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT), str(ROOT / "android/app/src/main/python")]
POINTS = [{"ts": 1, "lat": 1, "lon": 1}, {"ts": 2, "lat": 2, "lon": 1}]


class Archive(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        env = patch.dict(os.environ, TT_DATA_DIR=tmp.name, TT_POLLING="0",
                         TT_RCLONE_REMOTE="", TT_COOKIE_SECURE="0")
        env.start()
        cls.addClassCleanup(env.stop)
        from server import db, finder, poller
        import tagapp

        cls.root = Path(tmp.name).resolve()
        if db.DB_PATH.parent != cls.root or poller.GOOGLE_SECRETS_PATH.parent != cls.root:
            raise RuntimeError("Expected isolated data and credentials")
        cls.db, cls.finder, cls.poller, cls.app = db, finder, poller, tagapp
        cls.decode_list = staticmethod(finder.list_trackers)

    def setUp(self):
        self.app._status_path().unlink(missing_ok=True)
        path = patch.object(self.db, "DB_PATH", self.root / (self._testMethodName + ".db"))
        path.start()
        self.addCleanup(path.stop)
        network = patch.multiple(self.finder, auth_state=DEFAULT, is_connected=DEFAULT,
                                 list_trackers=DEFAULT, locate=DEFAULT, play_sound=DEFAULT)
        network.start()
        self.addCleanup(network.stop)
        self.finder.auth_state.return_value = {"signed_in": True, "unlocked": True}
        self.finder.is_connected.return_value = True
        self.finder.list_trackers.return_value = []
        self.finder.locate.return_value = []
        self.poller.GOOGLE_SECRETS_PATH.touch()

        # Reproduce an installation with saved history and the old devices schema.
        with self.db.connect() as c:
            c.execute("CREATE TABLE devices(id TEXT PRIMARY KEY, name TEXT NOT NULL, "
                      "color TEXT, last_polled_at INTEGER, last_error TEXT)")
            c.execute("INSERT INTO devices VALUES('old', '鍵', '#112233', 42, NULL)")
            c.executescript(self.db.SCHEMA)
        self.db.insert_locations("old", POINTS)
        self.db.init()

    def groups(self, active, archived):
        result = json.loads(self.app.devices_json(30, False))
        self.assertCountEqual([d["id"] for d in self.db.get_devices()], active)
        self.assertCountEqual([d["id"] for d in result["devices"]], active)
        self.assertCountEqual([d["id"] for d in result["archived"]], archived)
        return result

    def test_migration_removal_and_return(self):
        tag, = self.groups(["old"], [])["devices"]
        self.assertIsNone(tag["archived_at"])
        self.assertEqual((tag["color"], tag["last_polled_at"], tag["point_count"]), ("#112233", 42, 2))
        start = int(time.time())
        self.app.list_tags_json()  # Last tag removed.
        self.assertEqual(self.finder.list_trackers.call_count, 2)
        self.db.init()
        saved, = self.groups([], ["old"])["archived"]
        self.assertTrue(start <= saved["archived_at"] <= int(time.time()))
        history = json.loads(self.app.history_page_json("old", 0, 10))
        self.assertEqual([p["ts"] for p in history["points"]], [2, 1])
        self.finder.list_trackers.return_value = [("鍵", "new")]  # Same name, different ID.
        self.app.list_tags_json()
        self.assertEqual(self.groups(["new"], ["old"])["archived"], [saved])
        self.finder.list_trackers.return_value.append(("財布", "old"))
        self.app.list_tags_json()
        tags = self.groups(["new", "old"], [])["devices"]
        restored = next(d for d in tags if d["id"] == "old")
        self.assertEqual((restored["name"], restored["point_count"], restored["color"]),
                         ("財布", 2, "#112233"))

    def test_poll_and_guard_only_active(self):
        self.finder.list_trackers.return_value = [("財布", "new")]
        self.finder.locate.return_value = POINTS
        self.assertEqual(self.poller.poll_once(), 2)
        self.assertEqual(self.finder.list_trackers.call_count, 2)
        self.finder.locate.assert_called_once_with("new")
        self.groups(["new"], ["old"])
        self.assertEqual([m["id"] for m in json.loads(self.app.new_movements())], ["new"])

    def test_missing_credentials(self):
        self.finder.auth_state.return_value["signed_in"] = False
        with self.assertRaises(RuntimeError):
            self.app.list_tags_json()
        self.finder.auth_state.return_value["signed_in"] = True
        self.finder.is_connected.return_value = False
        self.poller.poll_once()
        self.finder.is_connected.return_value = True
        self.poller.GOOGLE_SECRETS_PATH.unlink()
        self.poller.poll_once()
        self.finder.list_trackers.assert_not_called()
        self.groups(["old"], [])

    def test_no_usable_list(self):
        for responses in ([TimeoutError("offline"), TimeoutError("offline")],
                          [[("財布", "")]], [["ab"]], [[None]], [[], TimeoutError("offline")]):
            with self.subTest(responses=responses):
                self.finder.list_trackers.reset_mock()
                self.finder.list_trackers.side_effect = responses
                with patch("time.sleep"):
                    self.assertEqual(self.app.poll(True), -1)
                self.assertIn(self.poller.status["error_code"], {"connection", "format"})
                self.finder.locate.assert_not_called()
                self.groups(["old"], [])

    def test_missing_id_does_not_block_locations_or_hide_devices(self):
        self.finder.list_trackers.return_value = [None, ("財布", "new"), ("不明", ""), ("財布", "new")]
        self.finder.locate.return_value = POINTS
        self.assertEqual(self.app.poll(True), 2)
        self.finder.locate.assert_called_once_with("new")
        state = self.groups(["old", "new"], [])["poller"]
        self.assertFalse(state["last_error"])
        self.assertTrue(state["archive_deferred"])
        self.assertIn("保留", self.app.refresh_tags_message())
        self.finder.list_trackers.return_value = [("財布", "new")]
        self.assertEqual(self.app.poll(True), 0)
        self.assertFalse(self.groups(["new"], ["old"])["poller"]["archive_deferred"])

    def test_confirmation_timeout_keeps_first_list(self):
        self.finder.list_trackers.side_effect = [[("財布", "new")], TimeoutError("offline")]
        self.finder.locate.return_value = POINTS
        self.assertEqual(self.app.poll(True), 2)
        self.finder.locate.assert_called_once_with("new")
        self.assertTrue(self.groups(["new", "old"], [])["poller"]["archive_deferred"])

    def test_unstable_list_does_not_archive(self):
        self.finder.list_trackers.side_effect = [[], [("鍵", "old")]]
        self.assertEqual(self.app.poll(True), 0)
        self.finder.locate.assert_called_once_with("old")
        self.assertFalse(self.groups(["old"], [])["poller"]["last_error"])

    def test_status_recovery_and_safe_messages(self):
        self.app._save_status(last_error="Find Hub のタグ ID を確認できませんでした。")
        self.finder.list_trackers.return_value = [("鍵", "old"), None]
        self.assertIn("1 個", self.app.refresh_tags_message())
        state = self.groups(["old"], [])["poller"]
        self.assertFalse(state["last_error"])
        self.assertTrue(state["roster_only"])
        self.assertFalse(state["archive_deferred"])
        self.finder.list_trackers.side_effect = [RuntimeError("HTTP 401: private-test-marker"),
                                                 RuntimeError("HTTP 429: private-test-marker")]
        self.assertEqual(self.app.poll(True), -1)
        self.assertFalse(json.loads(self.app.battery_log())["checks"][0]["ok"])
        self.assertEqual(self.groups(["old"], [])["poller"]["error_code"], "auth")
        self.assertIn("制限", self.app.refresh_tags_message())
        self.assertNotIn("private-test-marker", self.app._status_path().read_text())
        self.finder.list_trackers.side_effect = [TimeoutError("offline"), [("鍵", "old")]]
        with patch("time.sleep") as sleep:
            self.assertEqual(self.app.poll(True), 0)
            sleep.assert_called_once()
        state = self.groups(["old"], [])["poller"]
        self.assertFalse(state["last_error"])
        self.assertFalse(state["roster_only"])
        self.assertTrue(json.loads(self.app.battery_log())["checks"][0]["ok"])

    def test_list_refresh_cannot_mask_failed_location(self):
        self.finder.list_trackers.return_value = [("鍵", "old")]
        self.finder.locate.side_effect = RuntimeError("unavailable")
        self.assertEqual(self.app.poll(True), -1)
        self.app.list_tags_json()
        self.assertEqual(self.groups(["old"], [])["poller"]["error_code"], "location")

    def test_missing_report_is_not_removal(self):
        self.finder.list_trackers.return_value = [("鍵", "old")]
        for result in ([], TimeoutError("offline")):
            self.finder.locate.side_effect = [result]
            self.poller.poll_once()
            old, = self.groups(["old"], [])["devices"]
            self.assertEqual(old["point_count"], 2)
        self.assertEqual(self.finder.list_trackers.call_count, 2)

    def test_list_decoder(self):
        # Exercise the actual adapter, without importing the Google client or contacting it.
        response = SimpleNamespace(request_device_list=lambda: payload)
        decoder = SimpleNamespace(
            parse_device_list_protobuf=lambda raw: SimpleNamespace(deviceMetadata=entries),
            get_canonic_ids=lambda wrapper: wrapper.deviceMetadata[0])
        modules = {"NovaApi.ListDevices.nbe_list_devices": response, "ProtoDecoders.decoder": decoder}
        with patch.dict(sys.modules, modules), patch.object(self.finder, "_ensure_imported"):
            for payload, entries in ((None, []), (" ", []), ("ff", [])):
                with self.assertRaises(RuntimeError):
                    self.decode_list()
            payload, entries = "", []
            self.assertEqual(self.decode_list(), [])
            payload, entries = "ab", [[("鍵", "old")], [("財布", "new")]]
            self.assertEqual(self.decode_list(), [("鍵", "old"), ("財布", "new")])
            entries = [[], [("鍵", "old")], []]
            self.assertEqual(self.decode_list(), [None, ("鍵", "old"), None])
            self.finder.list_trackers.side_effect = self.decode_list
            self.finder.locate.return_value = [{"ts": 4, "lat": 3, "lon": 1}]
            self.assertEqual(self.app.poll(True), 1)
            self.assertEqual(self.groups(["old"], [])["devices"][0]["last_ts"], 4)
            fallback = SimpleNamespace(canonicId=[SimpleNamespace(id="new")])
            info = SimpleNamespace(canonicIds=SimpleNamespace(canonicId=[]),
                                   phoneInformation=SimpleNamespace(canonicIds=fallback))
            entries = [SimpleNamespace(identifierInformation=info, userDefinedDeviceName="財布")]
            decoder.get_canonic_ids = lambda wrapper: []
            self.assertEqual(self.decode_list(), [("財布", "new")])

    def test_archived_is_read_only_but_can_import_history(self):
        self.app.list_tags_json()
        for action in (self.app.locate_now, self.app.play_sound):
            with self.assertRaises(RuntimeError):
                action("old")
        self.finder.locate.assert_not_called()
        self.finder.play_sound.assert_not_called()
        self.assertEqual(self.db.insert_locations("old", [{"ts": 3}], live=True), 0)
        path = self.root / "backup.csv"
        path.write_text("tag_id,tag,unix,place\nold,別名,4,駅\nother,鞄,5,駅\n", encoding="utf-8")
        self.assertEqual(self.app.import_csv(str(path)), 2)
        tags = self.groups([], ["old", "other"])["archived"]
        self.assertIn(("old", "鍵", 3), [(t["id"], t["name"], t["point_count"]) for t in tags])

    @unittest.skipUnless(all(find_spec(m) for m in ("fastapi", "httpx", "itsdangerous")),
                         "Web test requires FastAPI, HTTPX and ItsDangerous")
    def test_web(self):
        from fastapi.testclient import TestClient
        from server.app import app
        self.app.list_tags_json()
        self.db.upsert_user("tester", "test-only")
        with TestClient(app) as client:
            client.post("/api/login", json={"username": "tester", "password": "test-only"}).raise_for_status()
            result = client.get("/api/devices").json()
            self.assertEqual(result["devices"], [])
            self.assertEqual(result["archived"], self.groups([], ["old"])["archived"])
            self.assertEqual(client.post("/api/locate/old").status_code, 409)
            self.assertEqual(client.post("/api/sound/old").status_code, 409)
            self.assertEqual(client.put("/api/devices/old", json={"name": "new"}).status_code, 409)
            page = client.get("/api/history-page/old", params={"start": 0, "end": 10}).json()
            self.assertEqual(page["total"], 2)
        self.finder.locate.assert_not_called()
        self.finder.play_sound.assert_not_called()


if __name__ == "__main__":
    unittest.main(argv=[sys.argv[0]] if sys.argv[1:] == ["."] else None)
