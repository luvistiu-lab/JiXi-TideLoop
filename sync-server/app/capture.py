import html
import json
import re
from typing import List, Optional
import requests

STOP_WORDS = {
    "the","be","to","of","and","a","in","that","have","i","it","for","not","on","with","he","as","you","do","at",
    "this","but","his","by","from","they","we","say","her","she","or","an","will","my","one","all","would","there",
    "their","what","so","up","out","if","about","who","get","which","go","me","when","make","can","like","time","no",
    "just","him","know","take","into","year","your","good","some","could","them","see","other","than","then","now",
    "look","only","come","its","over","think","also","back","after","use","two","how","our","work","first","well",
    "way","even","new","want","because","any","these","give","day","most","us","are","was","were","is","been","has",
    "had","very","much","more","really","here","where","why","should","still","being","many","such","those","through",
    "about","before","between","under","while","where","after","every","never","always","might","without","within"
}

MINI_LEXICON = {
    "frictionless": ("/ˈfrɪk.ʃən.ləs/", "无摩擦的；顺畅无阻的"),
    "ergonomic": ("/ˌɜː.ɡəˈnɒm.ɪk/", "符合人体工学的"),
    "ubiquitous": ("/juːˈbɪk.wɪ.təs/", "无处不在的"),
    "ephemeral": ("/ɪˈfem.ər.əl/", "短暂的；转瞬即逝的"),
    "nuance": ("/ˈnjuː.ɑːns/", "细微差别；微妙之处"),
    "bottleneck": ("/ˈbɒt.əl.nek/", "瓶颈；制约环节"),
    "pragmatic": ("/præɡˈmæt.ɪk/", "务实的；实用主义的"),
    "compelling": ("/kəmˈpel.ɪŋ/", "引人入胜的；极具说服力的"),
    "cohesive": ("/kəʊˈhiː.sɪv/", "有凝聚力的；连贯统一的"),
    "iteration": ("/ˌɪt.əˈreɪ.ʃən/", "迭代；反复优化"),
    "latency": ("/ˈleɪ.tən.si/", "延迟；潜伏期"),
    "resilient": ("/rɪˈzɪl.i.ənt/", "有韧性的；抗压的"),
    "deliberate": ("/dɪˈlɪb.ər.ət/", "刻意的；深思熟虑的"),
    "intuitive": ("/ɪnˈtjuː.ɪ.tɪv/", "直观的；凭直觉的"),
    "paradigm": ("/ˈpær.ə.daɪm/", "范式；典范模式"),
    "autonomous": ("/ɔːˈtɒn.ə.məs/", "自主的；自治的"),
    "subtle": ("/ˈsʌt.əl/", "微妙的；不易察觉的"),
    "leverage": ("/ˈlev.ər.ɪdʒ/", "充分利用；杠杆效应"),
    "architecture": ("/ˈɑː.kɪ.tek.tʃər/", "架构；体系结构"),
    "sustainable": ("/səˈsteɪ.nə.bəl/", "可持续的"),
    "cognitive": ("/ˈkɒɡ.nə.tɪv/", "认知的"),
    "retention": ("/rɪˈten.ʃən/", "记忆保持；留存")
}

def extract_youtube_video_id(url: str) -> Optional[str]:
    patterns = [
        r"(?:v=|/v/|youtu\.be/|/shorts/|/embed/)([A-Za-z0-9_-]{11})"
    ]
    for pat in patterns:
        m = re.search(pat, url)
        if m:
            return m.group(1)
    return None

def fetch_youtube_captions(url: str, timeout: int = 8) -> str:
    vid = extract_youtube_video_id(url)
    if not vid:
        return ""
    try:
        r = requests.get(
            f"https://www.youtube.com/api/timedtext?lang=en&v={vid}",
            headers={"User-Agent": "Mozilla/5.0"},
            timeout=timeout,
        )
        if r.status_code == 200 and "<text" in r.text:
            pieces = re.findall(r"<text[^>]*>(.*?)</text>", r.text, flags=re.S)
            cleaned = [html.unescape(re.sub(r"<[^>]+>", "", p)).replace("\n", " ").strip() for p in pieces]
            return " ".join(c for c in cleaned if c)
    except Exception:
        pass
    return ""

def fetch_webpage_text(url: str, timeout: int = 8) -> tuple[str, str]:
    try:
        r = requests.get(url, headers={"User-Agent": "Mozilla/5.0"}, timeout=timeout)
        r.raise_for_status()
        raw = r.text
        title_m = re.search(r"<title[^>]*>(.*?)</title>", raw, flags=re.I | re.S)
        title = html.unescape(title_m.group(1)).strip() if title_m else url
        body = re.sub(r"<(script|style|noscript|svg|header|footer|nav)[^>]*>.*?</\1>", " ", raw, flags=re.I | re.S)
        body = re.sub(r"<[^>]+>", " ", body)
        body = html.unescape(re.sub(r"\s+", " ", body)).strip()
        return title[:80], body[:12000]
    except Exception:
        return url, ""

def extract_candidates_local(text: str, source_type: str, source_label: str, source_url: str = "", max_items: int = 12) -> List[dict]:
    sentences = [s.strip() for s in re.split(r"(?<=[.!?])\s+|\n+", text) if s.strip()]
    seen = set()
    results = []
    for sent in sentences:
        for raw in re.findall(r"[A-Za-z][A-Za-z'-]{4,}", sent):
            w = raw.lower().strip("'")
            if len(w) < 5 or w in STOP_WORDS or w in seen:
                continue
            seen.add(w)
            phonetic, meaning = MINI_LEXICON.get(w, ("", "（已提取原句语境，可配置 BYOK 自动补全中文释义）"))
            score = 20 if w in MINI_LEXICON else len(w)
            results.append({
                "word": w,
                "phonetic": phonetic,
                "meaning": meaning,
                "sentence": sent[:220],
                "sentenceZh": "",
                "sourceType": source_type,
                "sourceLabel": source_label,
                "sourceUrl": source_url,
                "_score": score,
            })
    results.sort(key=lambda x: x["_score"], reverse=True)
    for item in results:
        item.pop("_score", None)
    return results[:max_items]

def call_byok_llm(base_url: str, api_key: str, model: str, messages: list, timeout: int = 25) -> Optional[List[dict]]:
    if not base_url or not api_key:
        return None
    endpoint = base_url.rstrip("/") + "/chat/completions"
    r = requests.post(
        endpoint,
        headers={"Authorization": f"Bearer {api_key}", "Content-Type": "application/json"},
        json={"model": model or "gpt-4o-mini", "temperature": 0.2, "messages": messages},
        timeout=timeout,
    )
    r.raise_for_status()
    content = r.json().get("choices", [{}])[0].get("message", {}).get("content", "")
    m = re.search(r"\[[\s\S]*\]", content)
    if not m:
        return None
    return json.loads(m.group(0))
