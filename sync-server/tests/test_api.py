import os
import tempfile
import time
import unittest
from fastapi.testclient import TestClient

_tmp = tempfile.NamedTemporaryFile(suffix=".sqlite3", delete=False)
_tmp.close()
os.environ["LEXIFLOW_DB_PATH"] = _tmp.name

from app.main import app  # noqa: E402

class LexiFlowServerTests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.client = TestClient(app)

    def test_01_health(self):
        r = self.client.get("/health")
        self.assertEqual(r.status_code, 200)
        self.assertEqual(r.json()["status"], "ok")

    def test_02_auth_and_multi_device_sync_and_conflict(self):
        reg = self.client.post("/v1/auth/register", json={"username": "ziyang", "password": "strongpassword"})
        self.assertEqual(reg.status_code, 200)
        token = reg.json()["accessToken"]
        headers = {"Authorization": f"Bearer {token}"}
        t_fresh = int(time.time() * 1000) + 10_000

        push_a = self.client.post("/v1/sync/push", headers=headers, json={
            "deviceId": "windows-pc",
            "clientCursor": 0,
            "dirtyCards": [
                {
                    "id": "card-1", "word": "frictionless", "phonetic": "/ˈfrɪk.ʃən.ləs/",
                    "meaning": "无摩擦的", "sentence": "Frictionless sync across devices.",
                    "sourceType": "youtube", "sourceLabel": "YouTube", "stability": 2.0,
                    "difficulty": 4.5, "reps": 2, "lapses": 0, "dueAtMs": t_fresh + 86400000,
                    "lastReviewedAtMs": t_fresh, "updatedAtMs": t_fresh, "version": 2
                },
                {
                    "id": "card-2", "word": "nuance", "meaning": "细微差别",
                    "dueAtMs": t_fresh + 86400000, "lastReviewedAtMs": t_fresh, "updatedAtMs": t_fresh, "version": 1
                }
            ],
            "discipline": {
                "hp": 90, "maxHp": 100, "streak": 8, "coins": 310, "shields": 2,
                "contract": "strict", "dailyGoal": 15, "reviewedToday": 5,
                "updatedAtMs": t_fresh, "version": 2
            }
        })
        self.assertEqual(push_a.status_code, 200)
        body_a = push_a.json()
        self.assertEqual(set(body_a["acceptedIds"]), {"card-1", "card-2"})
        self.assertEqual(len(body_a["conflicts"]), 0)

        pull_b = self.client.get("/v1/sync/pull?cursor=0", headers=headers)
        self.assertEqual(pull_b.status_code, 200)
        pb = pull_b.json()
        self.assertEqual(len(pb["cards"]), 2)
        self.assertEqual(pb["discipline"]["streak"], 8)
        self.assertEqual(pb["discipline"]["contract"], "strict")

        # Stale device push -> triggers LWW conflict and returns authoritative server card
        stale_push = self.client.post("/v1/sync/push", headers=headers, json={
            "deviceId": "android-pixel",
            "clientCursor": 0,
            "dirtyCards": [{
                "id": "card-1", "word": "frictionless", "meaning": "旧释义",
                "dueAtMs": t_fresh - 5000, "lastReviewedAtMs": t_fresh - 5000, "updatedAtMs": t_fresh - 5000, "version": 1
            }]
        })
        self.assertEqual(stale_push.status_code, 200)
        self.assertEqual(len(stale_push.json()["conflicts"]), 1)
        self.assertEqual(stale_push.json()["conflicts"][0]["meaning"], "无摩擦的")

        # Incremental pull with cursor & tombstone deletion propagation
        cur_before_del = stale_push.json()["serverCursor"]
        t_del = t_fresh + 20_000
        del_push = self.client.post("/v1/sync/push", headers=headers, json={
            "deviceId": "windows-pc",
            "clientCursor": cur_before_del,
            "dirtyCards": [{
                "id": "card-2", "word": "nuance", "meaning": "细微差别",
                "dueAtMs": t_fresh + 86400000, "lastReviewedAtMs": t_fresh,
                "updatedAtMs": t_del, "version": 2, "deletedAtMs": t_del
            }]
        })
        self.assertEqual(del_push.status_code, 200)
        self.assertIn("card-2", del_push.json()["acceptedIds"])
        delta_pull = self.client.get(f"/v1/sync/pull?cursor={cur_before_del}", headers=headers).json()
        self.assertEqual(len(delta_pull["cards"]), 1)
        self.assertEqual(delta_pull["cards"][0]["id"], "card-2")
        self.assertEqual(delta_pull["cards"][0]["deletedAtMs"], t_del)

    def test_03_capture_extract_local(self):
        r = self.client.post("/v1/capture/extract", json={
            "sourceType": "youtube",
            "title": "Design Talk",
            "rawText": "Building a cohesive and resilient architecture eliminates cognitive latency in daily iteration."
        })
        self.assertEqual(r.status_code, 200)
        words = [c["word"] for c in r.json()["candidates"]]
        self.assertIn("cohesive", words)
        self.assertIn("resilient", words)
        self.assertIn("latency", words)

if __name__ == "__main__":
    unittest.main()
