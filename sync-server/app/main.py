import json
import os
import secrets
from typing import Any, Dict, List, Optional
import requests
from fastapi import Depends, FastAPI, HTTPException, Query, WebSocket, WebSocketDisconnect
from fastapi.middleware.cors import CORSMiddleware
from fastapi.responses import FileResponse, HTMLResponse
from fastapi.staticfiles import StaticFiles
from pydantic import BaseModel, Field

from .assessment import evaluate_responses
from .auth import create_token, decode_token, get_current_user_id, hash_password, verify_password
from .cloud_sync import get_lan_ips, sync_github_gist, sync_hub, sync_webdav
from .db import current_cursor, get_conn, init_db, next_cursor, now_ms
from .fsrs import preview_intervals, schedule_card
from .lexicon import lookup_word, search_dictionary
from .media_extractor import (
    fetch_generic_video_media,
    fetch_webpage_article,
    fetch_youtube_media,
    parse_subtitle_text,
)
from .ocr_engine import capture_desktop_screen, is_rapidocr_available, recognize_image_data_url
from .tts_engine import synthesize_speech
from .wordbooks_data import ASSESSMENT_BANK, BUILTIN_MEDIA, WORDBOOKS
from .worthiness import extract_worthy_vocabulary

app = FastAPI(title="LexiFlow v2.0 Studio & Sync Server", version="2.0.0")

app.add_middleware(
    CORSMiddleware,
    allow_origins=["*"],
    allow_credentials=True,
    allow_methods=["*"],
    allow_headers=["*"],
)

WEB_DIST_DIR = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "web-app", "dist"))
WEB_FALLBACK_HTML = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", "..", "web-app", "LexiFlow-Web.html"))

if os.path.isdir(os.path.join(WEB_DIST_DIR, "assets")):
    app.mount("/assets", StaticFiles(directory=os.path.join(WEB_DIST_DIR, "assets")), name="assets")


@app.on_event("startup")
def _startup():
    init_db()


# ===== Pydantic Schemas =====
class AuthRequest(BaseModel):
    username: str = Field(min_length=2, max_length=64)
    password: str = Field(min_length=4, max_length=128)


class ByokConfig(BaseModel):
    baseUrl: str = ""
    apiKey: str = ""
    model: str = "gpt-4o-mini"


class VocabCardDTO(BaseModel):
    id: str
    word: str
    lemma: str = ""
    phonetic: str = ""
    phoneticUk: str = ""
    pos: str = ""
    meaning: str
    meaningEn: str = ""
    sentence: str = ""
    sentenceZh: str = ""
    etymology: str = ""
    collocations: List[str] = []
    synonyms: List[str] = []
    examTags: List[str] = []
    cefrLevel: str = "B2"
    deckId: str = "custom"
    sourceType: str = "manual"
    sourceLabel: str = ""
    sourceUrl: str = ""
    timestampSec: float = 0.0
    fsrsState: str = "new"
    stability: float = 1.0
    difficulty: float = 5.0
    reps: int = 0
    lapses: int = 0
    elapsedDays: float = 0.0
    scheduledDays: float = 0.0
    dueAtMs: int
    lastReviewedAtMs: int
    createdAtMs: Optional[int] = None
    updatedAtMs: int
    version: int = 1
    deletedAtMs: Optional[int] = None
    starred: bool = False
    notes: str = ""
    originDeviceId: str = "web"


class ReviewLogDTO(BaseModel):
    id: str
    cardId: str
    rating: int
    mode: str = "card"
    elapsedMs: int = 0
    stabilityBefore: float = 1.0
    stabilityAfter: float = 1.0
    difficultyAfter: float = 5.0
    retrievability: float = 0.9
    reviewedAtMs: int
    originDeviceId: str = "web"


class UserProfileDTO(BaseModel):
    cefrLevel: str = "B1"
    abilityTheta: float = 0.0
    estimatedVocab: int = 3500
    targetExam: str = "IELTS"
    dailyNewGoal: int = 10
    dailyReviewGoal: int = 30
    desiredRetention: float = 0.9
    knownWords: List[str] = []
    subscribedDecks: List[str] = []
    updatedAtMs: int
    version: int = 1


class AssessmentDTO(BaseModel):
    id: str
    theta: float
    se: float
    cefrLevel: str
    estimatedVocab: int
    dimensions: Dict[str, Any] = {}
    examReadiness: Dict[str, Any] = {}
    totalQuestions: int = 0
    correctCount: int = 0
    createdAtMs: int
    updatedAtMs: int
    originDeviceId: str = "web"


class MediaSourceDTO(BaseModel):
    id: str
    title: str
    sourceType: str = "web"
    sourceUrl: str = ""
    thumbnailUrl: str = ""
    fullText: str = ""
    segments: List[Dict[str, Any]] = []
    worthyWords: List[Dict[str, Any]] = []
    cefrAvg: str = "B2"
    createdAtMs: int
    updatedAtMs: int
    deletedAtMs: Optional[int] = None
    originDeviceId: str = "web"


class DisciplineDTO(BaseModel):
    hp: int = 100
    maxHp: int = 100
    streak: int = 1
    coins: int = 200
    shields: int = 1
    contract: str = "standard"
    dailyGoal: int = 10
    reviewedToday: int = 0
    consecutiveGood: int = 0
    penaltyActive: bool = False
    penaltyDone: int = 0
    theme: str = "default"
    unlockedThemes: List[str] = ["default"]
    achievements: List[str] = []
    totalStudyMinutes: int = 0
    updatedAtMs: int
    version: int = 1


class SyncPushRequest(BaseModel):
    deviceId: str = "unknown"
    clientCursor: int = 0
    dirtyCards: List[VocabCardDTO] = []
    reviewLogs: List[ReviewLogDTO] = []
    profile: Optional[UserProfileDTO] = None
    assessments: List[AssessmentDTO] = []
    mediaSources: List[MediaSourceDTO] = []
    discipline: Optional[DisciplineDTO] = None


class CaptureTextRequest(BaseModel):
    url: str = ""
    title: str = ""
    rawText: str = ""
    subtitleText: str = ""
    sourceType: str = "web"
    userCefr: str = "B1"
    targetExam: str = "IELTS"
    knownWords: List[str] = []
    existingWords: List[str] = []
    filterMode: str = "i1"
    maxItems: int = 20
    byok: Optional[ByokConfig] = None


class CaptureOcrRequest(BaseModel):
    imageDataUrl: str
    sourceLabel: str = "截图 OCR"
    userCefr: str = "B1"
    targetExam: str = "IELTS"
    knownWords: List[str] = []
    existingWords: List[str] = []
    filterMode: str = "i1"
    maxItems: int = 18
    byok: Optional[ByokConfig] = None


class FsrsScheduleRequest(BaseModel):
    card: Dict[str, Any]
    rating: int = Field(ge=1, le=4)
    desiredRetention: float = 0.9


class AssessmentEvaluateRequest(BaseModel):
    responses: List[Dict[str, Any]]


class AiChatRequest(BaseModel):
    byok: ByokConfig
    messages: List[Dict[str, Any]]
    temperature: float = 0.3


class CloudGistRequest(BaseModel):
    token: str
    gistId: str = ""
    snapshot: Dict[str, Any]


class CloudWebDavRequest(BaseModel):
    url: str
    username: str
    password: str
    snapshot: Dict[str, Any]


# ===== Health, System & Static PWA =====
@app.get("/health")
def health():
    return {"status": "ok", "service": "lexiflow-sync-server", "version": "2.0.0"}


def _find_android_apk() -> Optional[str]:
    base = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
    root_dir = os.path.abspath(os.path.join(base, ".."))
    candidates = [
        os.path.join(base, "android-app", "build", "outputs", "apk", "debug", "android-app-debug.apk"),
        os.path.join(root_dir, "记汐-TideLoop-Android-v1.0.0.apk"),
        os.path.join(base, "android-app", "build", "outputs", "apk", "release", "android-app-release.apk"),
    ]
    for p in candidates:
        if os.path.isfile(p):
            return p
    return None


@app.get("/v1/system/info")
def system_info():
    ips = get_lan_ips()
    apk_path = _find_android_apk()
    return {
        "version": "2.0.0",
        "lanIps": ips,
        "lanUrls": [f"http://{ip}:8787" for ip in ips],
        "apkAvailable": apk_path is not None,
        "apkSizeBytes": os.path.getsize(apk_path) if apk_path else 0,
        "apkUrls": [f"http://{ip}:8787/download/android.apk" for ip in ips] if apk_path else [],
        "rapidocrReady": is_rapidocr_available(),
        "ttsReady": True,
    }


@app.api_route("/download/android.apk", methods=["GET", "HEAD"])
def download_android_apk():
    apk_path = _find_android_apk()
    if not apk_path:
        raise HTTPException(status_code=404, detail="Android APK not built yet")
    return FileResponse(
        apk_path,
        media_type="application/vnd.android.package-archive",
        filename="JiXi-TideLoop-v1.0.2.apk",
        headers={"Content-Disposition": 'attachment; filename="JiXi-TideLoop-v1.0.2.apk"'},
    )


@app.get("/manifest.webmanifest")
def serve_manifest():
    p = os.path.join(WEB_DIST_DIR, "manifest.webmanifest")
    if os.path.exists(p):
        return FileResponse(p, media_type="application/manifest+json")
    raise HTTPException(status_code=404, detail="Manifest not found")


@app.get("/sw.js")
def serve_sw():
    p = os.path.join(WEB_DIST_DIR, "sw.js")
    if os.path.exists(p):
        return FileResponse(p, media_type="application/javascript", headers={"Cache-Control": "no-cache, no-store, must-revalidate"})
    raise HTTPException(status_code=404, detail="SW not found")


@app.get("/icon.svg")
def serve_icon():
    p = os.path.join(WEB_DIST_DIR, "icon.svg")
    if os.path.exists(p):
        return FileResponse(p, media_type="image/svg+xml")
    raise HTTPException(status_code=404, detail="Icon not found")


@app.get("/favicon.ico")
def serve_favicon_ico():
    p = os.path.join(WEB_DIST_DIR, "favicon.ico")
    if os.path.exists(p):
        return FileResponse(p, media_type="image/x-icon")
    raise HTTPException(status_code=404, detail="Favicon not found")


@app.get("/favicon-32x32.png")
def serve_favicon_32():
    p = os.path.join(WEB_DIST_DIR, "favicon-32x32.png")
    if os.path.exists(p):
        return FileResponse(p, media_type="image/png")
    raise HTTPException(status_code=404, detail="Icon not found")


@app.get("/apple-touch-icon.png")
def serve_apple_icon():
    p = os.path.join(WEB_DIST_DIR, "apple-touch-icon.png")
    if os.path.exists(p):
        return FileResponse(p, media_type="image/png")
    raise HTTPException(status_code=404, detail="Icon not found")


@app.get("/icon-192.png")
def serve_icon_192():
    p = os.path.join(WEB_DIST_DIR, "icon-192.png")
    if os.path.exists(p):
        return FileResponse(p, media_type="image/png")
    raise HTTPException(status_code=404, detail="Icon not found")


@app.get("/icon-512.png")
def serve_icon_512():
    p = os.path.join(WEB_DIST_DIR, "icon-512.png")
    if os.path.exists(p):
        return FileResponse(p, media_type="image/png")
    raise HTTPException(status_code=404, detail="Icon not found")


@app.get("/", response_class=HTMLResponse)
def serve_web_app():
    dist_idx = os.path.join(WEB_DIST_DIR, "index.html")
    if os.path.exists(dist_idx):
        return FileResponse(dist_idx, media_type="text/html", headers={"Cache-Control": "no-cache, no-store, must-revalidate"})
    if os.path.exists(WEB_FALLBACK_HTML):
        return FileResponse(WEB_FALLBACK_HTML, media_type="text/html")
    return HTMLResponse("<h1>JiXi TideLoop Sync Server Running</h1><p>Open /docs for API documentation.</p>")


# ===== Auth Endpoints =====
@app.post("/v1/auth/register")
def register(req: AuthRequest):
    init_db()
    uid = "usr_" + secrets.token_hex(8)
    ts = now_ms()
    with get_conn() as conn:
        exists = conn.execute("SELECT id FROM users WHERE username = ?", (req.username,)).fetchone()
        if exists:
            raise HTTPException(status_code=409, detail="Username already exists")
        conn.execute(
            "INSERT INTO users (id, username, password_hash, created_at_ms) VALUES (?, ?, ?, ?)",
            (uid, req.username, hash_password(req.password), ts),
        )
        cur1 = next_cursor(conn, uid)
        conn.execute(
            "INSERT INTO discipline_states (user_id, updated_at_ms, version, sync_cursor) VALUES (?, ?, 1, ?)",
            (uid, ts, cur1),
        )
        cur2 = next_cursor(conn, uid)
        conn.execute(
            "INSERT INTO user_profiles (user_id, updated_at_ms, version, sync_cursor) VALUES (?, ?, 1, ?)",
            (uid, ts, cur2),
        )
    return {"userId": uid, "username": req.username, "accessToken": create_token(uid, req.username)}


@app.post("/v1/auth/login")
def login(req: AuthRequest):
    init_db()
    with get_conn() as conn:
        row = conn.execute(
            "SELECT id, username, password_hash FROM users WHERE username = ?", (req.username,)
        ).fetchone()
        if not row or not verify_password(req.password, row["password_hash"]):
            raise HTTPException(status_code=401, detail="Invalid username or password")
    return {"userId": row["id"], "username": row["username"], "accessToken": create_token(row["id"], row["username"])}


# ===== Dictionary, Wordbooks & FSRS =====
@app.get("/v1/dictionary/lookup")
def api_lookup_word(word: str = Query(..., min_length=1)):
    return lookup_word(word, allow_online=True)


@app.get("/v1/dictionary/search")
def api_search_dictionary(q: str = Query(..., min_length=1), limit: int = Query(default=12, ge=1, le=30)):
    return {"results": search_dictionary(q, limit=limit)}


@app.get("/v1/wordbooks")
def api_list_wordbooks():
    return {
        "wordbooks": [
            {
                "id": b["id"],
                "title": b["title"],
                "subtitle": b["subtitle"],
                "targetExam": b["targetExam"],
                "cefrRange": b["cefrRange"],
                "color": b["color"],
                "count": len(b["words"]),
                "words": b["words"],
            }
            for b in WORDBOOKS
        ]
    }


@app.get("/v1/wordbooks/{deck_id}")
def api_get_wordbook(deck_id: str):
    for b in WORDBOOKS:
        if b["id"] == deck_id:
            return b
    raise HTTPException(status_code=404, detail="Wordbook not found")


@app.post("/v1/fsrs/schedule")
def api_fsrs_schedule(req: FsrsScheduleRequest):
    ts = now_ms()
    updated = schedule_card(req.card, req.rating, ts, req.desiredRetention)
    previews = preview_intervals(req.card, ts, req.desiredRetention)
    return {"scheduled": updated, "previews": previews}


# ===== Assessment & Built-in Media =====
@app.get("/v1/assessment/bank")
def api_assessment_bank():
    return {"items": ASSESSMENT_BANK}


@app.post("/v1/assessment/evaluate")
def api_assessment_evaluate(req: AssessmentEvaluateRequest):
    return evaluate_responses(req.responses)


@app.get("/v1/media/builtin")
def api_builtin_media():
    return {"items": BUILTIN_MEDIA}


# ===== Neural TTS =====
@app.get("/v1/tts/speak")
async def api_tts_speak(
    text: str = Query(..., min_length=1, max_length=450),
    accent: str = Query(default="en-US"),
    rate: float = Query(default=1.0, ge=0.6, le=1.6),
):
    try:
        mp3_path = await synthesize_speech(text, accent=accent, rate=rate)
        return FileResponse(mp3_path, media_type="audio/mpeg")
    except Exception as e:
        raise HTTPException(status_code=503, detail=f"TTS unavailable: {e}")


# ===== Capture & Smart Worthiness Extraction =====
def _call_byok_raw(byok: ByokConfig, messages: list, temperature: float = 0.2, timeout: int = 30) -> str:
    endpoint = byok.baseUrl.rstrip("/") + "/chat/completions"
    headers = {"Content-Type": "application/json"}
    if byok.apiKey:
        headers["Authorization"] = f"Bearer {byok.apiKey}"
    r = requests.post(
        endpoint,
        headers=headers,
        json={"model": byok.model or "gpt-4o-mini", "temperature": temperature, "messages": messages},
        timeout=timeout,
    )
    r.raise_for_status()
    return r.json().get("choices", [{}])[0].get("message", {}).get("content", "")


@app.post("/v1/ai/chat")
def api_ai_chat(req: AiChatRequest):
    if not req.byok.baseUrl:
        raise HTTPException(status_code=400, detail="Missing BYOK baseUrl")
    try:
        content = _call_byok_raw(req.byok, req.messages, temperature=req.temperature)
        return {"content": content}
    except Exception as e:
        raise HTTPException(status_code=502, detail=f"AI upstream error: {e}")


@app.get("/v1/capture/screen")
def api_capture_screen():
    try:
        return capture_desktop_screen(monitor_index=1)
    except Exception as e:
        raise HTTPException(status_code=500, detail=f"Screen capture failed: {e}")


@app.post("/v1/capture/ocr")
def capture_ocr(req: CaptureOcrRequest):
    recognized_text = ""
    engine_used = "rapidocr-local"

    # Optional BYOK Multimodal Vision if user explicitly configured Vision API key
    if req.byok and req.byok.apiKey and req.byok.baseUrl:
        try:
            content = _call_byok_raw(
                req.byok,
                [{
                    "role": "user",
                    "content": [
                        {"type": "text", "text": "Transcribe ALL English text visible in this image accurately, preserving line breaks. Return only the raw English text."},
                        {"type": "image_url", "image_url": {"url": req.imageDataUrl}},
                    ],
                }],
            )
            if content and len(content.strip()) > 3:
                recognized_text = content.strip()
                engine_used = "byok-vision"
        except Exception:
            pass

    if not recognized_text:
        ocr_res = recognize_image_data_url(req.imageDataUrl)
        recognized_text = ocr_res.get("text", "")
        engine_used = ocr_res.get("engine", "rapidocr-local")

    if not recognized_text.strip():
        return {
            "recognizedText": "",
            "candidates": [],
            "engine": engine_used,
            "warning": "未在图片中识别到清晰英文文字，请尝试裁切文字区域后重试",
        }

    candidates = extract_worthy_vocabulary(
        text=recognized_text,
        user_cefr=req.userCefr,
        target_exam=req.targetExam,
        known_words=set(req.knownWords),
        existing_words=set(req.existingWords),
        source_type="screenshot",
        source_label=req.sourceLabel,
        max_items=req.maxItems,
        filter_mode=req.filterMode,
        allow_online=True,
    )
    return {
        "recognizedText": recognized_text,
        "candidates": candidates,
        "engine": engine_used,
    }


@app.post("/v1/capture/extract")
def capture_extract(req: CaptureTextRequest):
    text = (req.rawText or "").strip()
    title = (req.title or "").strip()
    src_type = req.sourceType
    thumb = ""
    segments: List[Dict[str, Any]] = []

    if req.subtitleText.strip():
        segments = parse_subtitle_text(req.subtitleText)
        text = " ".join(s["en"] for s in segments)
        title = title or "导入字幕文稿"
        src_type = src_type if src_type != "web" else "youtube"
    elif not text and req.url:
        lower_url = req.url.lower()
        if "youtu" in lower_url:
            src_type = "youtube"
            media = fetch_youtube_media(req.url)
            title = title or media.get("title") or "YouTube 视频"
            thumb = media.get("thumbnailUrl") or ""
            segments = media.get("segments") or []
            text = media.get("text") or ""
        elif any(host in lower_url for host in ("bilibili.com", "ted.com", "vimeo.com")):
            src_type = "video"
            media = fetch_generic_video_media(req.url)
            title = title or media.get("title") or "视频内容"
            thumb = media.get("thumbnailUrl") or ""
            segments = media.get("segments") or []
            text = media.get("text") or ""
        else:
            src_type = "web"
            page = fetch_webpage_article(req.url)
            title = title or page.get("title") or req.url
            segments = page.get("segments") or []
            text = page.get("text") or ""
    elif text and not segments:
        # Check if user pasted SRT/VTT content into rawText
        if "-->" in text and re_has_ts(text):
            segments = parse_subtitle_text(text)
            text = " ".join(s["en"] for s in segments)
        else:
            import re
            sents = [s.strip() for s in re.split(r"(?<=[.!?])\s+|\n+", text) if s.strip()]
            segments = [{"start": float(i * 5), "end": float((i + 1) * 5), "en": s, "zh": ""} for i, s in enumerate(sents[:120])]

    if not text.strip():
        return {
            "title": title or "未获取到内容",
            "thumbnailUrl": thumb,
            "segments": [],
            "candidates": [],
            "warning": "未能抓取到正文或英文字幕（部分站点有反爬或视频无英文字幕），请直接粘贴文本/字幕文件后重试",
        }

    candidates = extract_worthy_vocabulary(
        text=text,
        segments=segments,
        user_cefr=req.userCefr,
        target_exam=req.targetExam,
        known_words=set(req.knownWords),
        existing_words=set(req.existingWords),
        source_type=src_type,
        source_label=title or src_type,
        source_url=req.url,
        max_items=req.maxItems,
        filter_mode=req.filterMode,
        allow_online=True,
    )

    return {
        "title": title or src_type,
        "sourceType": src_type,
        "sourceUrl": req.url,
        "thumbnailUrl": thumb,
        "fullText": text[:20000],
        "segments": segments[:150],
        "candidates": candidates,
        "engine": "lexiflow-i1-engine",
    }


def re_has_ts(text: str) -> bool:
    import re
    return bool(re.search(r"\d{1,2}:?\d{2}:\d{2}[.,]\d{1,3}\s*-->", text))


# ===== Multi-Device Delta Sync + WebSocket + Cloud Adapters =====
def _card_row_to_dto(r) -> dict:
    return {
        "id": r["id"],
        "word": r["word"],
        "lemma": r["lemma"] or "",
        "phonetic": r["phonetic"] or "",
        "phoneticUk": r["phonetic_uk"] or "",
        "pos": r["pos"] or "",
        "meaning": r["meaning"],
        "meaningEn": r["meaning_en"] or "",
        "sentence": r["sentence"] or "",
        "sentenceZh": r["sentence_zh"] or "",
        "etymology": r["etymology"] or "",
        "collocations": json.loads(r["collocations_json"] or "[]"),
        "synonyms": json.loads(r["synonyms_json"] or "[]"),
        "examTags": json.loads(r["exam_tags_json"] or "[]"),
        "cefrLevel": r["cefr_level"] or "B2",
        "deckId": r["deck_id"] or "custom",
        "sourceType": r["source_type"] or "manual",
        "sourceLabel": r["source_label"] or "",
        "sourceUrl": r["source_url"] or "",
        "timestampSec": float(r["timestamp_sec"] or 0.0),
        "fsrsState": r["fsrs_state"] or "new",
        "stability": float(r["stability"]),
        "difficulty": float(r["difficulty"]),
        "reps": int(r["reps"]),
        "lapses": int(r["lapses"]),
        "elapsedDays": float(r["elapsed_days"] or 0.0),
        "scheduledDays": float(r["scheduled_days"] or 0.0),
        "dueAtMs": r["due_at_ms"],
        "lastReviewedAtMs": r["last_reviewed_at_ms"],
        "createdAtMs": r["created_at_ms"],
        "updatedAtMs": r["updated_at_ms"],
        "version": r["version"],
        "deletedAtMs": r["deleted_at_ms"],
        "starred": bool(r["starred"]),
        "notes": r["notes"] or "",
        "originDeviceId": r["origin_device_id"],
    }


@app.get("/v1/sync/pull")
def sync_pull(cursor: int = Query(default=0, ge=0), user_id: str = Depends(get_current_user_id)):
    with get_conn() as conn:
        rows = conn.execute(
            "SELECT * FROM vocab_cards WHERE user_id = ? AND sync_cursor > ? ORDER BY sync_cursor ASC",
            (user_id, cursor),
        ).fetchall()
        cards = [_card_row_to_dto(r) for r in rows]

        log_rows = conn.execute(
            "SELECT * FROM review_logs WHERE user_id = ? AND sync_cursor > ? ORDER BY sync_cursor ASC",
            (user_id, cursor),
        ).fetchall()
        review_logs = [
            {
                "id": lr["id"],
                "cardId": lr["card_id"],
                "rating": lr["rating"],
                "mode": lr["mode"],
                "elapsedMs": lr["elapsed_ms"],
                "stabilityBefore": lr["stability_before"],
                "stabilityAfter": lr["stability_after"],
                "difficultyAfter": lr["difficulty_after"],
                "retrievability": lr["retrievability"],
                "reviewedAtMs": lr["reviewed_at_ms"],
                "originDeviceId": lr["origin_device_id"],
            }
            for lr in log_rows
        ]

        prow = conn.execute(
            "SELECT * FROM user_profiles WHERE user_id = ? AND sync_cursor > ?",
            (user_id, cursor),
        ).fetchone()
        profile = None
        if prow:
            profile = {
                "cefrLevel": prow["cefr_level"],
                "abilityTheta": prow["ability_theta"],
                "estimatedVocab": prow["estimated_vocab"],
                "targetExam": prow["target_exam"],
                "dailyNewGoal": prow["daily_new_goal"],
                "dailyReviewGoal": prow["daily_review_goal"],
                "desiredRetention": prow["desired_retention"],
                "knownWords": json.loads(prow["known_words_json"] or "[]"),
                "subscribedDecks": json.loads(prow["subscribed_decks_json"] or "[]"),
                "updatedAtMs": prow["updated_at_ms"],
                "version": prow["version"],
            }

        arows = conn.execute(
            "SELECT * FROM assessments WHERE user_id = ? AND sync_cursor > ? ORDER BY sync_cursor ASC",
            (user_id, cursor),
        ).fetchall()
        assessments = [
            {
                "id": ar["id"],
                "theta": ar["theta"],
                "se": ar["se"],
                "cefrLevel": ar["cefr_level"],
                "estimatedVocab": ar["estimated_vocab"],
                "dimensions": json.loads(ar["dimensions_json"] or "{}"),
                "examReadiness": json.loads(ar["exam_readiness_json"] or "{}"),
                "totalQuestions": ar["total_questions"],
                "correctCount": ar["correct_count"],
                "createdAtMs": ar["created_at_ms"],
                "updatedAtMs": ar["updated_at_ms"],
                "originDeviceId": ar["origin_device_id"],
            }
            for ar in arows
        ]

        mrows = conn.execute(
            "SELECT * FROM media_sources WHERE user_id = ? AND sync_cursor > ? ORDER BY sync_cursor ASC",
            (user_id, cursor),
        ).fetchall()
        media_sources = [
            {
                "id": mr["id"],
                "title": mr["title"],
                "sourceType": mr["source_type"],
                "sourceUrl": mr["source_url"],
                "thumbnailUrl": mr["thumbnail_url"],
                "fullText": mr["full_text"],
                "segments": json.loads(mr["segments_json"] or "[]"),
                "worthyWords": json.loads(mr["worthy_words_json"] or "[]"),
                "cefrAvg": mr["cefr_avg"],
                "createdAtMs": mr["created_at_ms"],
                "updatedAtMs": mr["updated_at_ms"],
                "deletedAtMs": mr["deleted_at_ms"],
                "originDeviceId": mr["origin_device_id"],
            }
            for mr in mrows
        ]

        drow = conn.execute(
            "SELECT * FROM discipline_states WHERE user_id = ? AND sync_cursor > ?",
            (user_id, cursor),
        ).fetchone()
        discipline = None
        if drow:
            discipline = {
                "hp": drow["hp"],
                "maxHp": drow["max_hp"],
                "streak": drow["streak"],
                "coins": drow["coins"],
                "shields": drow["shields"],
                "contract": drow["contract"],
                "dailyGoal": drow["daily_goal"],
                "reviewedToday": drow["reviewed_today"],
                "consecutiveGood": drow["consecutive_good"],
                "penaltyActive": bool(drow["penalty_active"]),
                "penaltyDone": drow["penalty_done"],
                "theme": drow["theme"],
                "unlockedThemes": json.loads(drow["unlocked_themes"] or '["default"]'),
                "achievements": json.loads(drow["achievements_json"] or "[]"),
                "totalStudyMinutes": drow["total_study_minutes"],
                "updatedAtMs": drow["updated_at_ms"],
                "version": drow["version"],
            }

        srv_cursor = current_cursor(conn, user_id)

    return {
        "serverCursor": srv_cursor,
        "cards": cards,
        "reviewLogs": review_logs,
        "profile": profile,
        "assessments": assessments,
        "mediaSources": media_sources,
        "discipline": discipline,
    }


@app.post("/v1/sync/push")
async def sync_push(req: SyncPushRequest, user_id: str = Depends(get_current_user_id)):
    accepted_ids = []
    conflicts = []
    with get_conn() as conn:
        for c in req.dirtyCards:
            existing = conn.execute(
                "SELECT * FROM vocab_cards WHERE user_id = ? AND id = ?", (user_id, c.id)
            ).fetchone()
            if existing and (
                existing["updated_at_ms"] > c.updatedAtMs
                or (existing["updated_at_ms"] == c.updatedAtMs and existing["version"] > c.version)
            ):
                conflicts.append(_card_row_to_dto(existing))
                continue

            cur = next_cursor(conn, user_id)
            conn.execute(
                """
                INSERT INTO vocab_cards (
                    id, user_id, word, lemma, phonetic, phonetic_uk, pos, meaning, meaning_en,
                    sentence, sentence_zh, etymology, collocations_json, synonyms_json, exam_tags_json,
                    cefr_level, deck_id, source_type, source_label, source_url, timestamp_sec,
                    fsrs_state, stability, difficulty, reps, lapses, elapsed_days, scheduled_days,
                    due_at_ms, last_reviewed_at_ms, created_at_ms, updated_at_ms, version, deleted_at_ms,
                    starred, notes, origin_device_id, sync_cursor
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(user_id, id) DO UPDATE SET
                    word=excluded.word, lemma=excluded.lemma, phonetic=excluded.phonetic,
                    phonetic_uk=excluded.phonetic_uk, pos=excluded.pos, meaning=excluded.meaning,
                    meaning_en=excluded.meaning_en, sentence=excluded.sentence, sentence_zh=excluded.sentence_zh,
                    etymology=excluded.etymology, collocations_json=excluded.collocations_json,
                    synonyms_json=excluded.synonyms_json, exam_tags_json=excluded.exam_tags_json,
                    cefr_level=excluded.cefr_level, deck_id=excluded.deck_id,
                    source_type=excluded.source_type, source_label=excluded.source_label,
                    source_url=excluded.source_url, timestamp_sec=excluded.timestamp_sec,
                    fsrs_state=excluded.fsrs_state, stability=excluded.stability, difficulty=excluded.difficulty,
                    reps=excluded.reps, lapses=excluded.lapses, elapsed_days=excluded.elapsed_days,
                    scheduled_days=excluded.scheduled_days, due_at_ms=excluded.due_at_ms,
                    last_reviewed_at_ms=excluded.last_reviewed_at_ms, updated_at_ms=excluded.updated_at_ms,
                    version=excluded.version, deleted_at_ms=excluded.deleted_at_ms,
                    starred=excluded.starred, notes=excluded.notes,
                    origin_device_id=excluded.origin_device_id, sync_cursor=excluded.sync_cursor
                """,
                (
                    c.id, user_id, c.word, c.lemma, c.phonetic, c.phoneticUk, c.pos, c.meaning, c.meaningEn,
                    c.sentence, c.sentenceZh, c.etymology, json.dumps(c.collocations, ensure_ascii=False),
                    json.dumps(c.synonyms, ensure_ascii=False), json.dumps(c.examTags, ensure_ascii=False),
                    c.cefrLevel, c.deckId, c.sourceType, c.sourceLabel, c.sourceUrl, c.timestampSec,
                    c.fsrsState, c.stability, c.difficulty, c.reps, c.lapses, c.elapsedDays, c.scheduledDays,
                    c.dueAtMs, c.lastReviewedAtMs, c.createdAtMs or c.updatedAtMs, c.updatedAtMs,
                    c.version, c.deletedAtMs, int(c.starred), c.notes, req.deviceId, cur,
                ),
            )
            accepted_ids.append(c.id)

        for lg in req.reviewLogs:
            cur = next_cursor(conn, user_id)
            conn.execute(
                """
                INSERT OR IGNORE INTO review_logs (
                    id, user_id, card_id, rating, mode, elapsed_ms, stability_before, stability_after,
                    difficulty_after, retrievability, reviewed_at_ms, origin_device_id, sync_cursor
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                (
                    lg.id, user_id, lg.cardId, lg.rating, lg.mode, lg.elapsedMs, lg.stabilityBefore,
                    lg.stabilityAfter, lg.difficultyAfter, lg.retrievability, lg.reviewedAtMs,
                    req.deviceId, cur,
                ),
            )

        if req.profile:
            p = req.profile
            existing_p = conn.execute(
                "SELECT updated_at_ms FROM user_profiles WHERE user_id = ?", (user_id,)
            ).fetchone()
            if not existing_p or p.updatedAtMs >= existing_p["updated_at_ms"]:
                cur = next_cursor(conn, user_id)
                conn.execute(
                    """
                    INSERT INTO user_profiles (
                        user_id, cefr_level, ability_theta, estimated_vocab, target_exam,
                        daily_new_goal, daily_review_goal, desired_retention, known_words_json,
                        subscribed_decks_json, updated_at_ms, version, sync_cursor
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(user_id) DO UPDATE SET
                        cefr_level=excluded.cefr_level, ability_theta=excluded.ability_theta,
                        estimated_vocab=excluded.estimated_vocab, target_exam=excluded.target_exam,
                        daily_new_goal=excluded.daily_new_goal, daily_review_goal=excluded.daily_review_goal,
                        desired_retention=excluded.desired_retention, known_words_json=excluded.known_words_json,
                        subscribed_decks_json=excluded.subscribed_decks_json, updated_at_ms=excluded.updated_at_ms,
                        version=excluded.version, sync_cursor=excluded.sync_cursor
                    """,
                    (
                        user_id, p.cefrLevel, p.abilityTheta, p.estimatedVocab, p.targetExam,
                        p.dailyNewGoal, p.dailyReviewGoal, p.desiredRetention,
                        json.dumps(p.knownWords, ensure_ascii=False),
                        json.dumps(p.subscribedDecks, ensure_ascii=False),
                        p.updatedAtMs, p.version, cur,
                    ),
                )

        for a in req.assessments:
            cur = next_cursor(conn, user_id)
            conn.execute(
                """
                INSERT INTO assessments (
                    id, user_id, theta, se, cefr_level, estimated_vocab, dimensions_json,
                    exam_readiness_json, total_questions, correct_count, created_at_ms,
                    updated_at_ms, origin_device_id, sync_cursor
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(user_id, id) DO UPDATE SET
                    theta=excluded.theta, se=excluded.se, cefr_level=excluded.cefr_level,
                    estimated_vocab=excluded.estimated_vocab, dimensions_json=excluded.dimensions_json,
                    exam_readiness_json=excluded.exam_readiness_json, updated_at_ms=excluded.updated_at_ms,
                    sync_cursor=excluded.sync_cursor
                """,
                (
                    a.id, user_id, a.theta, a.se, a.cefrLevel, a.estimatedVocab,
                    json.dumps(a.dimensions, ensure_ascii=False),
                    json.dumps(a.examReadiness, ensure_ascii=False),
                    a.totalQuestions, a.correctCount, a.createdAtMs, a.updatedAtMs, req.deviceId, cur,
                ),
            )

        for m in req.mediaSources:
            existing_m = conn.execute(
                "SELECT updated_at_ms FROM media_sources WHERE user_id = ? AND id = ?", (user_id, m.id)
            ).fetchone()
            if existing_m and existing_m["updated_at_ms"] > m.updatedAtMs:
                continue
            cur = next_cursor(conn, user_id)
            conn.execute(
                """
                INSERT INTO media_sources (
                    id, user_id, title, source_type, source_url, thumbnail_url, full_text,
                    segments_json, worthy_words_json, cefr_avg, created_at_ms, updated_at_ms,
                    deleted_at_ms, origin_device_id, sync_cursor
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(user_id, id) DO UPDATE SET
                    title=excluded.title, full_text=excluded.full_text, segments_json=excluded.segments_json,
                    worthy_words_json=excluded.worthy_words_json, cefr_avg=excluded.cefr_avg,
                    updated_at_ms=excluded.updated_at_ms, deleted_at_ms=excluded.deleted_at_ms,
                    sync_cursor=excluded.sync_cursor
                """,
                (
                    m.id, user_id, m.title, m.sourceType, m.sourceUrl, m.thumbnailUrl, m.fullText,
                    json.dumps(m.segments, ensure_ascii=False),
                    json.dumps(m.worthyWords, ensure_ascii=False),
                    m.cefrAvg, m.createdAtMs, m.updatedAtMs, m.deletedAtMs, req.deviceId, cur,
                ),
            )

        if req.discipline:
            d = req.discipline
            existing_d = conn.execute(
                "SELECT updated_at_ms FROM discipline_states WHERE user_id = ?", (user_id,)
            ).fetchone()
            if not existing_d or d.updatedAtMs >= existing_d["updated_at_ms"]:
                cur = next_cursor(conn, user_id)
                conn.execute(
                    """
                    INSERT INTO discipline_states (
                        user_id, hp, max_hp, streak, coins, shields, contract, daily_goal,
                        reviewed_today, consecutive_good, penalty_active, penalty_done,
                        theme, unlocked_themes, achievements_json, total_study_minutes,
                        updated_at_ms, version, sync_cursor
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    ON CONFLICT(user_id) DO UPDATE SET
                        hp=excluded.hp, max_hp=excluded.max_hp, streak=excluded.streak,
                        coins=excluded.coins, shields=excluded.shields, contract=excluded.contract,
                        daily_goal=excluded.daily_goal, reviewed_today=excluded.reviewed_today,
                        consecutive_good=excluded.consecutive_good, penalty_active=excluded.penalty_active,
                        penalty_done=excluded.penalty_done, theme=excluded.theme,
                        unlocked_themes=excluded.unlocked_themes, achievements_json=excluded.achievements_json,
                        total_study_minutes=excluded.total_study_minutes, updated_at_ms=excluded.updated_at_ms,
                        version=excluded.version, sync_cursor=excluded.sync_cursor
                    """,
                    (
                        user_id, d.hp, d.maxHp, d.streak, d.coins, d.shields, d.contract, d.dailyGoal,
                        d.reviewedToday, d.consecutiveGood, int(d.penaltyActive), d.penaltyDone,
                        d.theme, json.dumps(d.unlockedThemes), json.dumps(d.achievements),
                        d.totalStudyMinutes, d.updatedAtMs, d.version, cur,
                    ),
                )

        srv_cursor = current_cursor(conn, user_id)

    await sync_hub.broadcast_sync(user_id, srv_cursor, req.deviceId)
    return {"serverCursor": srv_cursor, "acceptedIds": accepted_ids, "conflicts": conflicts}


@app.websocket("/v1/sync/ws")
async def sync_websocket(ws: WebSocket, token: str = Query(...)):
    data = decode_token(token)
    if not data or not data.get("sub"):
        await ws.close(code=4401)
        return
    user_id = str(data["sub"])
    await sync_hub.connect(user_id, ws)
    try:
        while True:
            msg = await ws.receive_text()
            if msg == "ping":
                await ws.send_text("pong")
    except WebSocketDisconnect:
        sync_hub.disconnect(user_id, ws)
    except Exception:
        sync_hub.disconnect(user_id, ws)


@app.post("/v1/cloud/gist")
def api_cloud_gist(req: CloudGistRequest):
    try:
        return sync_github_gist(req.token, req.gistId, req.snapshot)
    except Exception as e:
        raise HTTPException(status_code=502, detail=f"GitHub Gist sync failed: {e}")


@app.post("/v1/cloud/webdav")
def api_cloud_webdav(req: CloudWebDavRequest):
    try:
        return sync_webdav(req.url, req.username, req.password, req.snapshot)
    except Exception as e:
        raise HTTPException(status_code=502, detail=f"WebDAV sync failed: {e}")
