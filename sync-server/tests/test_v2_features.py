import base64
import io
import os
import tempfile
import time
import unittest
from PIL import Image, ImageDraw, ImageFont
from fastapi.testclient import TestClient

_tmp = tempfile.NamedTemporaryFile(suffix=".sqlite3", delete=False)
_tmp.close()
os.environ["LEXIFLOW_DB_PATH"] = _tmp.name

from app.main import app  # noqa: E402
from app.fsrs import retrievability, schedule_card  # noqa: E402
from app.media_extractor import parse_subtitle_text  # noqa: E402


class LexiFlowV2Tests(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        cls.client = TestClient(app)

    def test_01_real_local_ocr_from_png(self):
        img = Image.new("RGB", (920, 220), color=(255, 255, 255))
        draw = ImageDraw.Draw(img)
        font = ImageFont.load_default(size=30)
        draw.text((30, 40), "Deliberate iteration eliminates subtle", fill=(15, 23, 42), font=font)
        draw.text((30, 105), "bottlenecks in cognitive retention.", fill=(15, 23, 42), font=font)

        buf = io.BytesIO()
        img.save(buf, format="PNG")
        data_url = "data:image/png;base64," + base64.b64encode(buf.getvalue()).decode("ascii")

        r = self.client.post(
            "/v1/capture/ocr",
            json={
                "imageDataUrl": data_url,
                "sourceLabel": "OCR Unit Test",
                "userCefr": "B1",
                "targetExam": "IELTS",
                "filterMode": "all",
            },
        )
        self.assertEqual(r.status_code, 200)
        body = r.json()
        recognized = body.get("recognizedText", "").lower()
        self.assertTrue(len(recognized) > 10, f"OCR recognized too little: {body}")
        self.assertIn("iteration", recognized)
        words = [c["word"] for c in body.get("candidates", [])]
        self.assertTrue(any(w in words for w in ("deliberate", "iteration", "bottleneck", "cognitive", "retention")), words)

    def test_02_personalized_i1_worthiness_and_idioms(self):
        sample_text = (
            "Many happy students take for granted that simple water and morning habits "
            "can mitigate cognitive fatigue and prevent teams from cutting corners."
        )
        # Beginner A1 should get B1/B2 words, excluding knownWords
        r_a1 = self.client.post(
            "/v1/capture/extract",
            json={
                "rawText": sample_text,
                "userCefr": "A1",
                "knownWords": ["happy", "water", "morning", "student"],
                "filterMode": "i1",
            },
        )
        self.assertEqual(r_a1.status_code, 200)
        words_a1 = [c["word"] for c in r_a1.json()["candidates"]]
        self.assertNotIn("happy", words_a1)
        self.assertNotIn("water", words_a1)
        self.assertIn("take for granted", words_a1)

        # Advanced C1 user should not be recommended basic A1/A2 words
        r_c1 = self.client.post(
            "/v1/capture/extract",
            json={
                "rawText": sample_text,
                "userCefr": "C1",
                "filterMode": "i1",
            },
        )
        self.assertEqual(r_c1.status_code, 200)
        words_c1 = [c["word"] for c in r_c1.json()["candidates"]]
        self.assertIn("mitigate", words_c1)
        self.assertNotIn("happy", words_c1)

    def test_03_srt_subtitle_parsing_and_timestamps(self):
        srt = (
            "1\n00:00:04,500 --> 00:00:09,000\n"
            "Pragmatic engineers pinpoint the real bottleneck first.\n"
            "务实的工程师先精确定位真正的瓶颈。\n\n"
            "2\n00:00:10,000 --> 00:00:14,500\n"
            "Rapid iteration beats waiting for a paradigm shift.\n"
            "快速迭代胜过等待范式转变。\n"
        )
        segs = parse_subtitle_text(srt)
        self.assertEqual(len(segs), 2)
        self.assertAlmostEqual(segs[0]["start"], 4.5, places=1)
        self.assertIn("bottleneck", segs[0]["en"])
        self.assertIn("瓶颈", segs[0]["zh"])

    def test_04_fsrs5_scheduler_and_retention(self):
        now = int(time.time() * 1000)
        card = {"fsrsState": "new", "reps": 0, "lapses": 0, "stability": 1.0, "difficulty": 5.0, "lastReviewedAtMs": now}
        res_good = schedule_card(card, rating=3, now_ms=now, desired_retention=0.9)
        self.assertEqual(res_good["fsrsState"], "review")
        self.assertGreater(res_good["scheduledDays"], 1.0)

        # Higher desired retention -> shorter interval
        res_strict = schedule_card(card, rating=3, now_ms=now, desired_retention=0.96)
        self.assertLess(res_strict["scheduledDays"], res_good["scheduledDays"])

        # Lapse -> relearning in 10 minutes
        card_rev = {
            "fsrsState": "review",
            "reps": 4,
            "lapses": 0,
            "stability": 10.0,
            "difficulty": 5.0,
            "lastReviewedAtMs": now - 8 * 86_400_000,
        }
        res_lapse = schedule_card(card_rev, rating=1, now_ms=now, desired_retention=0.9)
        self.assertEqual(res_lapse["fsrsState"], "relearning")
        self.assertEqual(res_lapse["lapses"], 1)
        self.assertLess(res_lapse["scheduledDays"], 0.02)
        self.assertLess(retrievability(10.0, 10.0), 0.95)

    def test_05_adaptive_assessment_and_wordbooks(self):
        wb = self.client.get("/v1/wordbooks")
        self.assertEqual(wb.status_code, 200)
        self.assertGreaterEqual(len(wb.json()["wordbooks"]), 6)

        bank = self.client.get("/v1/assessment/bank").json()["items"]
        # High-ability simulation: all C1/C2 items correct
        high_res = self.client.post(
            "/v1/assessment/evaluate",
            json={"responses": [{"questionId": q["id"], "isCorrect": True} for q in bank]},
        ).json()
        self.assertIn(high_res["cefrLevel"], ("C1+", "C2"))
        self.assertGreater(high_res["estimatedVocab"], 12000)

        # Beginner simulation: only A1 correct
        low_res = self.client.post(
            "/v1/assessment/evaluate",
            json={
                "responses": [
                    {"questionId": q["id"], "isCorrect": q["cefr"] == "A1"}
                    for q in bank[:24]
                ]
            },
        ).json()
        self.assertIn(low_res["cefrLevel"], ("A1", "A2"))
        self.assertLess(low_res["estimatedVocab"], 4000)

    def test_06_v2_full_entity_sync(self):
        reg = self.client.post("/v1/auth/register", json={"username": "v2user", "password": "password123"})
        self.assertEqual(reg.status_code, 200)
        headers = {"Authorization": f"Bearer {reg.json()['accessToken']}"}
        now = int(time.time() * 1000)

        push = self.client.post(
            "/v1/sync/push",
            headers=headers,
            json={
                "deviceId": "desktop-win",
                "clientCursor": 0,
                "profile": {
                    "cefrLevel": "B2+",
                    "abilityTheta": 0.65,
                    "estimatedVocab": 6800,
                    "targetExam": "IELTS",
                    "knownWords": ["happy", "water"],
                    "subscribedDecks": ["ielts"],
                    "updatedAtMs": now,
                    "version": 2,
                },
                "assessments": [
                    {
                        "id": "assess_1",
                        "theta": 0.65,
                        "se": 0.31,
                        "cefrLevel": "B2+",
                        "estimatedVocab": 6800,
                        "dimensions": {"breadth": 76, "context": 72},
                        "examReadiness": {"IELTS": "Band 6.5"},
                        "totalQuestions": 15,
                        "correctCount": 11,
                        "createdAtMs": now,
                        "updatedAtMs": now,
                    }
                ],
                "mediaSources": [
                    {
                        "id": "media_test_1",
                        "title": "Test Video",
                        "sourceType": "youtube",
                        "fullText": "Deliberate iteration.",
                        "segments": [{"start": 0.0, "end": 3.0, "en": "Deliberate iteration.", "zh": ""}],
                        "worthyWords": [],
                        "createdAtMs": now,
                        "updatedAtMs": now,
                    }
                ],
                "reviewLogs": [
                    {
                        "id": "log_1",
                        "cardId": "c_1",
                        "rating": 3,
                        "mode": "card",
                        "elapsedMs": 1200,
                        "stabilityBefore": 1.0,
                        "stabilityAfter": 3.17,
                        "difficultyAfter": 5.0,
                        "retrievability": 0.9,
                        "reviewedAtMs": now,
                    }
                ],
            },
        )
        self.assertEqual(push.status_code, 200)

        pull = self.client.get("/v1/sync/pull?cursor=0", headers=headers).json()
        self.assertEqual(pull["profile"]["cefrLevel"], "B2+")
        self.assertEqual(len(pull["assessments"]), 1)
        self.assertEqual(len(pull["mediaSources"]), 1)
        self.assertEqual(len(pull["reviewLogs"]), 1)


if __name__ == "__main__":
    unittest.main()
