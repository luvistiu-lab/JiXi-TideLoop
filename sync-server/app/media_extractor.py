"""
Multi-Platform Media, Subtitle (.srt/.vtt/.ass) & Web Article Extractor:
- YouTube transcripts via youtube-transcript-api v1.2+ + yt-dlp fallback + oEmbed metadata
- Bilibili & general video platforms via yt-dlp / Bilibili API
- Clean webpage article text via BeautifulSoup
- Auto-detects system HTTP/HTTPS proxy for smooth access in China
"""
import html
import json
import re
import urllib.request
from typing import Any, Dict, List, Optional, Tuple
import requests
from bs4 import BeautifulSoup


def get_system_proxies() -> Optional[dict]:
    proxies = urllib.request.getproxies()
    if not proxies:
        return None
    cleaned = {}
    for k, v in proxies.items():
        if k in ("http", "https") and v:
            cleaned[k] = v
    return cleaned or None


def extract_youtube_video_id(url: str) -> Optional[str]:
    patterns = [
        r"(?:v=|/v/|youtu\.be/|/shorts/|/embed/|/live/)([A-Za-z0-9_-]{11})",
    ]
    for pat in patterns:
        m = re.search(pat, url or "")
        if m:
            return m.group(1)
    return None


def _fetch_youtube_oembed(video_id: str, proxies: Optional[dict]) -> Tuple[str, str]:
    try:
        r = requests.get(
            "https://www.youtube.com/oembed",
            params={"url": f"https://www.youtube.com/watch?v={video_id}", "format": "json"},
            proxies=proxies,
            timeout=6,
        )
        if r.status_code == 200:
            d = r.json()
            return d.get("title") or "YouTube 视频", d.get("thumbnail_url") or ""
    except Exception:
        pass
    return f"YouTube ({video_id})", f"https://i.ytimg.com/vi/{video_id}/hqdefault.jpg"


def _merge_short_segments(segments: List[Dict[str, Any]], max_chars: int = 160) -> List[Dict[str, Any]]:
    """Merge fragmented 2-3 word caption lines into readable sentences while keeping timestamps."""
    merged: List[Dict[str, Any]] = []
    buf_text: List[str] = []
    buf_start: Optional[float] = None
    buf_end: float = 0.0

    for seg in segments:
        txt = html.unescape(re.sub(r"<[^>]+>", "", seg.get("en") or seg.get("text") or "")).replace("\n", " ").strip()
        if not txt:
            continue
        start = float(seg.get("start") or 0.0)
        dur = float(seg.get("duration") or 2.5)
        end = float(seg.get("end") or (start + dur))

        if buf_start is None:
            buf_start = start
        buf_text.append(txt)
        buf_end = max(buf_end, end)

        joined = " ".join(buf_text)
        if joined.endswith((".", "!", "?")) or len(joined) >= max_chars:
            merged.append({"start": round(buf_start, 2), "end": round(buf_end, 2), "en": joined, "zh": ""})
            buf_text = []
            buf_start = None
            buf_end = 0.0

    if buf_text and buf_start is not None:
        merged.append({"start": round(buf_start, 2), "end": round(buf_end, 2), "en": " ".join(buf_text), "zh": ""})
    return merged


def fetch_youtube_media(url: str) -> Dict[str, Any]:
    vid = extract_youtube_video_id(url)
    if not vid:
        return {"title": "YouTube 视频", "segments": [], "text": "", "thumbnailUrl": ""}

    proxies = get_system_proxies()
    title, thumb = _fetch_youtube_oembed(vid, proxies)
    raw_segments: List[Dict[str, Any]] = []

    # Tier 1: youtube-transcript-api v1.2+
    try:
        from youtube_transcript_api import YouTubeTranscriptApi
        ytt = YouTubeTranscriptApi()
        if hasattr(ytt, "fetch"):
            fetched = ytt.fetch(vid, languages=["en", "en-US", "en-GB", "a.en"])
            if hasattr(fetched, "to_raw_data"):
                raw_segments = fetched.to_raw_data()
            else:
                raw_segments = [
                    {"text": getattr(s, "text", ""), "start": getattr(s, "start", 0.0), "duration": getattr(s, "duration", 2.0)}
                    for s in fetched
                ]
        elif hasattr(YouTubeTranscriptApi, "get_transcript"):
            raw_segments = YouTubeTranscriptApi.get_transcript(vid, languages=["en", "en-US", "en-GB"])
    except Exception:
        raw_segments = []

    # Tier 2: yt-dlp subtitle extraction fallback
    if not raw_segments:
        try:
            import yt_dlp
            ydl_opts = {"quiet": True, "no_warnings": True, "skip_download": True, "writesubtitles": True, "writeautomaticsub": True}
            if proxies and proxies.get("https"):
                ydl_opts["proxy"] = proxies["https"]
            with yt_dlp.YoutubeDL(ydl_opts) as ydl:
                info = ydl.extract_info(f"https://www.youtube.com/watch?v={vid}", download=False)
                title = info.get("title") or title
                thumb = info.get("thumbnail") or thumb
                subs = info.get("subtitles") or info.get("automatic_captions") or {}
                for lang_key in ("en", "en-US", "en-GB", "en-orig"):
                    tracks = subs.get(lang_key)
                    if tracks:
                        vtt_url = next((t["url"] for t in tracks if t.get("ext") in ("vtt", "srt")), tracks[0].get("url"))
                        if vtt_url:
                            r = requests.get(vtt_url, proxies=proxies, timeout=8)
                            if r.status_code == 200:
                                parsed = parse_subtitle_text(r.text)
                                if parsed:
                                    return {
                                        "title": title,
                                        "thumbnailUrl": thumb,
                                        "segments": parsed,
                                        "text": " ".join(s["en"] for s in parsed),
                                    }
        except Exception:
            pass

    merged = _merge_short_segments(raw_segments)
    return {
        "title": title,
        "thumbnailUrl": thumb,
        "segments": merged,
        "text": " ".join(s["en"] for s in merged),
    }


def fetch_generic_video_media(url: str) -> Dict[str, Any]:
    """Support Bilibili, TED, Vimeo, etc. via yt-dlp + Bilibili API."""
    proxies = get_system_proxies()
    title = "视频内容"
    thumb = ""
    segments: List[Dict[str, Any]] = []

    if "bilibili.com" in url.lower():
        m = re.search(r"(BV[0-9A-Za-z]+)", url)
        if m:
            try:
                r = requests.get(
                    "https://api.bilibili.com/x/web-interface/view",
                    params={"bvid": m.group(1)},
                    headers={"User-Agent": "Mozilla/5.0"},
                    timeout=6,
                )
                if r.status_code == 200:
                    data = r.json().get("data") or {}
                    title = data.get("title") or title
                    thumb = data.get("pic") or thumb
                    desc = (data.get("desc") or "").strip()
                    if desc and re.search(r"[A-Za-z]{4,}", desc):
                        segments = [{"start": 0.0, "end": 5.0, "en": desc, "zh": ""}]
            except Exception:
                pass

    try:
        import yt_dlp
        ydl_opts = {"quiet": True, "no_warnings": True, "skip_download": True}
        if proxies and proxies.get("https"):
            ydl_opts["proxy"] = proxies["https"]
        with yt_dlp.YoutubeDL(ydl_opts) as ydl:
            info = ydl.extract_info(url, download=False)
            title = info.get("title") or title
            thumb = info.get("thumbnail") or thumb
            subs = info.get("subtitles") or info.get("automatic_captions") or {}
            for lang_key in ("en", "en-US", "en-GB", "ai-en"):
                tracks = subs.get(lang_key)
                if tracks:
                    sub_url = next((t["url"] for t in tracks if t.get("ext") in ("vtt", "srt")), tracks[0].get("url"))
                    if sub_url:
                        r = requests.get(sub_url, proxies=proxies, timeout=8)
                        if r.status_code == 200:
                            segments = parse_subtitle_text(r.text)
                            break
            if not segments and info.get("description"):
                desc = info["description"].strip()
                if re.search(r"[A-Za-z]{4,}", desc):
                    segments = [{"start": 0.0, "end": 5.0, "en": desc[:3000], "zh": ""}]
    except Exception:
        pass

    return {
        "title": title,
        "thumbnailUrl": thumb,
        "segments": segments,
        "text": " ".join(s["en"] for s in segments),
    }


def fetch_webpage_article(url: str, timeout: int = 10) -> Dict[str, Any]:
    proxies = get_system_proxies()
    try:
        r = requests.get(
            url,
            headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36"},
            proxies=proxies,
            timeout=timeout,
        )
        r.raise_for_status()
        soup = BeautifulSoup(r.text, "html.parser")
        title = (soup.title.string or url).strip() if soup.title and soup.title.string else url

        for tag in soup(["script", "style", "noscript", "svg", "header", "footer", "nav", "aside", "form"]):
            tag.decompose()

        root = soup.find("article") or soup.find("main") or soup.body or soup
        paragraphs = []
        for p in root.find_all(["p", "h1", "h2", "h3", "li"]):
            txt = re.sub(r"\s+", " ", p.get_text(" ", strip=True)).strip()
            if len(txt) >= 25 and re.search(r"[A-Za-z]{3,}", txt):
                paragraphs.append(txt)

        if not paragraphs:
            fallback = re.sub(r"\s+", " ", root.get_text(" ", strip=True)).strip()
            paragraphs = [fallback[:8000]] if fallback else []

        segments = [
            {"start": float(i * 5), "end": float((i + 1) * 5), "en": p, "zh": ""}
            for i, p in enumerate(paragraphs[:80])
        ]
        return {
            "title": title[:100],
            "thumbnailUrl": "",
            "segments": segments,
            "text": "\n".join(paragraphs[:80]),
        }
    except Exception as e:
        return {"title": url, "thumbnailUrl": "", "segments": [], "text": "", "error": str(e)}


def _parse_ts(ts: str) -> float:
    ts = ts.strip().replace(",", ".")
    parts = ts.split(":")
    try:
        if len(parts) == 3:
            return int(parts[0]) * 3600 + int(parts[1]) * 60 + float(parts[2])
        if len(parts) == 2:
            return int(parts[0]) * 60 + float(parts[1])
        return float(ts)
    except Exception:
        return 0.0


def parse_subtitle_text(raw: str) -> List[Dict[str, Any]]:
    """Parse .srt, .vtt, or .ass subtitle text into timestamped bilingual-ready segments."""
    text = (raw or "").replace("\r\n", "\n").strip()
    if not text:
        return []

    # ASS/SSA format
    if "[Events]" in text or "Dialogue:" in text:
        segs = []
        for line in text.splitlines():
            if line.startswith("Dialogue:"):
                parts = line.split(",", 9)
                if len(parts) >= 10:
                    start = _parse_ts(parts[1])
                    end = _parse_ts(parts[2])
                    clean = re.sub(r"\{[^}]+\}", "", parts[9]).replace("\\N", " ").strip()
                    if clean and re.search(r"[A-Za-z]{2,}", clean):
                        segs.append({"start": round(start, 2), "end": round(end, 2), "en": clean, "zh": ""})
        return _merge_short_segments(segs)

    # SRT / WebVTT format
    raw_segs: List[Dict[str, Any]] = []
    time_re = re.compile(r"(\d{1,2}:?\d{2}:\d{2}[.,]\d{1,3})\s*-->\s*(\d{1,2}:?\d{2}:\d{2}[.,]\d{1,3})")
    blocks = re.split(r"\n\s*\n", text)
    for blk in blocks:
        lines = [ln.strip() for ln in blk.splitlines() if ln.strip()]
        if not lines:
            continue
        ts_idx = next((i for i, ln in enumerate(lines) if time_re.search(ln)), None)
        if ts_idx is None:
            continue
        m = time_re.search(lines[ts_idx])
        start = _parse_ts(m.group(1))
        end = _parse_ts(m.group(2))
        body_lines = [re.sub(r"<[^>]+>", "", ln).strip() for ln in lines[ts_idx + 1 :]]
        en_lines = [ln for ln in body_lines if re.search(r"[A-Za-z]{2,}", ln)]
        zh_lines = [ln for ln in body_lines if re.search(r"[\u4e00-\u9fff]", ln) and ln not in en_lines]
        if en_lines:
            raw_segs.append({
                "start": round(start, 2),
                "end": round(end, 2),
                "en": " ".join(en_lines),
                "zh": " ".join(zh_lines),
            })

    if not raw_segs:
        return []
    # If bilingual lines were present, keep segments directly; otherwise merge fragments
    if any(s["zh"] for s in raw_segs):
        return raw_segs
    return _merge_short_segments(raw_segs)
