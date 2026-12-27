"""
Microsoft Neural TTS Engine using edge-tts with local SHA256 MP3 caching.
"""
import hashlib
import os

CACHE_DIR = os.path.join(os.path.dirname(__file__), "..", ".tts_cache")

VOICE_MAP = {
    "en-US": "en-US-AvaMultilingualNeural",
    "en-GB": "en-GB-SoniaNeural",
}


def _rate_to_edge_str(rate: float) -> str:
    pct = int(round((rate - 1.0) * 100))
    pct = max(-40, min(60, pct))
    return f"+{pct}%" if pct >= 0 else f"{pct}%"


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

    import edge_tts
    comm = edge_tts.Communicate(clean, voice=voice, rate=rate_str)
    await comm.save(out_path)
    return out_path
