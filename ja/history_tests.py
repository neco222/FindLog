"""Run from the checkout with python3 -B ja/history_tests.py. All locations are synthetic."""
from importlib.util import find_spec
import json
import os
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch


ROOT = Path(__file__).resolve().parents[1]
sys.path[:0] = [str(ROOT), str(ROOT / "android/app/src/main/python")]
ALL = 2**40


class History(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        tmp = tempfile.TemporaryDirectory()
        cls.addClassCleanup(tmp.cleanup)
        env = patch.dict(os.environ, TT_DATA_DIR=tmp.name, TT_POLLING="0", TT_RCLONE_REMOTE="",
                         TT_COOKIE_SECURE="0")
        env.start()
        cls.addClassCleanup(env.stop)
        from server import db
        import tagapp

        if db.DB_PATH.parent != Path(tmp.name).resolve():
            raise RuntimeError("Expected an isolated test database")
        cls.db, cls.tagapp = db, tagapp
        db.init()

    def setUp(self):
        self.device = self._testMethodName
        self.db.upsert_device(self.device, self.device)
        self.db.insert_locations(self.device, [
            {"ts": 2, "lat": 1.2, "lon": 2.3}, {"ts": 1, "semantic_name": "駅"},
            *({"ts": 3, "lat": float(n), "lon": 1.1, "accuracy": n, "is_own_report": True}
              for n in range(5)),
            {"ts": 9, "semantic_name": "自宅"},
        ])

    def page(self, start=0, end=ALL, limit=4, before_ts=0, before_id=0):
        return json.loads(self.tagapp.history_page_json(
            self.device, start, end, limit, before_ts, before_id))

    def test_recent_and_older(self):
        self.db.upsert_device("other", "other")
        self.db.insert_locations("other", [{"ts": 10, "lat": -2, "lon": -1}])
        recent = self.page()
        self.assertEqual(recent["total"], 8)
        self.assertTrue(recent["more"])
        self.assertEqual([r["lat"] for r in recent["points"]], [None, 4, 3, 2])
        self.assertEqual(recent["points"][0]["semantic_name"], "自宅")
        self.assertEqual(recent["points"][1]["is_own_report"], 1)
        devices = json.loads(self.tagapp.devices_json(30, False))["devices"]
        selected = next(d for d in devices if d["id"] == self.device)
        self.assertEqual((selected["last_seen_ts"], selected["last_place"]), (9, "自宅"))
        self.assertEqual((selected["last_ts"], selected["last_lat"]), (3, 4))

        # A newer detection arriving between requests must not duplicate a row.
        self.db.insert_locations(self.device, [{"ts": 11, "lat": 11, "lon": 2}])
        cursor = recent["points"][-1]
        tail = self.page(before_ts=cursor["ts"], before_id=cursor["id"])
        self.assertEqual([r["lat"] for r in tail["points"]], [1, 0, 1.2, None])
        self.assertFalse(tail["more"])
        self.assertEqual(tail["total"], 9)
        self.assertEqual(len({p["id"] for p in recent["points"] + tail["points"]}), 8)

    def test_bounds_and_empty(self):
        self.assertEqual(self.page(4, 8), {"points": [], "more": False, "total": 0})
        self.assertEqual([r["ts"] for r in self.page(1, 2)["points"]], [2, 1])
        self.assertEqual(self.page(3, 3, 500)["total"], 5)
        for kwargs in ({"limit": 0}, {"limit": 501}, {"start": 4, "end": 3},
                       {"end": 2**63}, {"before_ts": 3}, {"before_id": -1}):
            with self.subTest(kwargs=kwargs), self.assertRaises(ValueError):
                self.page(**kwargs)

    def test_large_history(self):
        self.db.insert_locations(self.device,
                                 [{"ts": i // 8 + 100, "semantic_name": str(i)} for i in range(1500)])
        cursor = {"ts": 0, "id": 0}
        seen = []
        while True:
            batch = self.page(100, ALL, 500, cursor["ts"], cursor["id"])
            self.assertEqual(batch["total"], 1500)
            self.assertEqual(len(batch["points"]), 500)
            seen.extend(p["semantic_name"] for p in batch["points"])
            if not batch["more"]:
                break
            self.assertLess(len(seen), 1500)
            cursor = batch["points"][-1]
        self.assertEqual(seen, [str(n) for n in reversed(range(1500))])

    @unittest.skipUnless(all(find_spec(m) for m in ("fastapi", "httpx", "itsdangerous")),
                         "Web test requires FastAPI, HTTPX and ItsDangerous")
    def test_web(self):
        from fastapi.testclient import TestClient
        from server.app import app
        self.db.upsert_user("tester", "test-only")
        url = "/api/history-page/" + self.device
        params = {"start": 0, "end": ALL, "limit": 4}
        with TestClient(app) as client:
            self.assertEqual(client.get(url, params=params).status_code, 401)
            client.post("/api/login", json={"username": "tester", "password": "test-only"}).raise_for_status()
            self.assertEqual(client.get(url, params=params).json(), self.page())
            self.assertEqual(client.get(url, params={**params, "limit": 501}).status_code, 422)


if __name__ == "__main__":
    unittest.main(argv=[sys.argv[0]] if sys.argv[1:] == ["."] else None)
