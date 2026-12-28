"""
Fast Neural TTS Engine using edge-tts with local SHA256 MP3 caching,
2.5s timeout guard, and Youdao human-voice fallback for words/short phrases.
"""
import asyncio
import hashlib
import os
import urllib.parse
import requests

CACHE_DIR = os.path.join(os.path.dirname(__file__), "..", ".tts_cache")

VOICE_MAP = {
    "en-US": "en-US-AvaMultilingualNeural",
    "en-GB": "en-GB-SoniaNeural",
}


def _rate_to_edge_str(rate: float) -> str:
    pct = int(round((rate - 1.0) * 100))
    pct = max(-40, min(60, pct))
    return f"+{pct}%" if pct >= 0 else f"{pct}%"


def _download_youdao_voice(clean: str, accent: str, out_path: str) -> bool:
    try:
        yd_type = 1 if accent == "en-GB" else 2
        url = f"https://dict.youdao.com/dictvoice?audio={urllib.parse.quote(clean)}&type={yd_type}"
        r = requests.get(url, timeout=(1.2, 2.0))
        if r.status_code == 200 and len(r.content) > 256:
            with open(out_path, "wb") as f:
                f.write(r.content)
            return True
    except Exception:
        pass
    return False


async def synthesize_speech(text: str, accent: str = "en-US", rate: float = 1.0) -> str:
    clean = (text or "").strip()[:450]
    if not clean:
        raise ValueError("Empty text")
    voice = VOICE_MAP.get(accent, VOICE_MAP["en-US"])
    rate_str = _rate_to_edge_str(rate)

    os.makedirs(CACHE_DIR, exist_ok=True)
    key = hashlib.sha256(f"{voice}|{rate_str}|{clean}".encode("utf-8")).hexdigest()[:24]
    out_path = os.path.join(CACHE_DIR, f"{key}.mp3")
    if os.path.exists(out_path) and os.path.getsize(out_path) > 256:
        return out_path

    try:
        import edge_tts
        comm = edge_tts.Communicate(clean, voice=voice, rate=rate_str)
        await asyncio.wait_for(comm.save(out_path), timeout=2.5)
        if os.path.exists(out_path) and os.path.getsize(out_path) > 256:
            return out_path
    except Exception:
        pass

    if len(clean.split()) <= 4:
        ok = await asyncio.to_thread(_download_youdao_voice, clean, accent, out_path)
        if ok:
            return out_path

    raise RuntimeError("TTS synthesis timed out")
