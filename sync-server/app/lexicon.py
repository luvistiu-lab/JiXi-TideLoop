import concurrent.futures
import json
import re
from typing import Any, Dict, List, Optional
import requests
from wordfreq import zipf_frequency

from .db import get_conn, now_ms
from .wordbooks_data import PHRASAL_IDIOMS, WORDBOOKS

IRREGULAR_LEMMAS = {
    "went": "go", "gone": "go", "saw": "see", "seen": "see", "took": "take", "taken": "take",
    "made": "make", "came": "come", "gave": "give", "given": "give", "got": "get", "gotten": "get",
    "knew": "know", "known": "know", "thought": "think", "found": "find", "told": "tell",
    "felt": "feel", "kept": "keep", "left": "leave", "brought": "bring", "began": "begin",
    "begun": "begin", "wrote": "write", "written": "write", "spoke": "speak", "spoken": "speak",
    "broke": "break", "broken": "break", "chose": "choose", "chosen": "choose", "driven": "drive",
    "drove": "drive", "fell": "fall", "fallen": "fall", "flew": "fly", "flown": "fly",
    "forgot": "forget", "forgotten": "forget", "grew": "grow", "grown": "grow", "held": "hold",
    "led": "lead", "lost": "lose", "met": "meet", "paid": "pay", "ran": "run", "said": "say",
    "sent": "send", "spent": "spend", "stood": "stand", "taught": "teach", "understood": "understand",
    "won": "win", "wore": "wear", "worn": "wear", "children": "child", "men": "man",
    "women": "woman", "people": "person", "mice": "mouse", "teeth": "tooth", "feet": "foot",
    "better": "good", "best": "good", "worse": "bad", "worst": "bad", "criteria": "criterion",
    "phenomena": "phenomenon", "analyses": "analysis", "hypotheses": "hypothesis",
}

# Build fast offline lookup table from curated wordbooks + idioms
OFFLINE_LEXICON: Dict[str, Dict[str, Any]] = {}
for _book in WORDBOOKS:
    for _item in _book["words"]:
        _k = _item["word"].lower()
        existing = OFFLINE_LEXICON.get(_k)
        tags = list(existing.get("examTags", [])) if existing else []
        if _book["targetExam"] not in tags:
            tags.append(_book["targetExam"])
        OFFLINE_LEXICON[_k] = {
            "word": _k,
            "lemma": _k,
            "phonetic": _item.get("phonetic", ""),
            "phoneticUk": _item.get("phoneticUk", _item.get("phonetic", "")),
            "pos": _item.get("pos", ""),
            "meaning": _item.get("meaning", ""),
            "meaningEn": _item.get("meaningEn", ""),
            "cefrLevel": _item.get("cefrLevel", "B2"),
            "etymology": _item.get("etymology", ""),
            "collocations": _item.get("collocations", []),
            "synonyms": [],
            "examTags": tags,
            "sentence": _item.get("sentence", ""),
            "sentenceZh": _item.get("sentenceZh", ""),
            "collins": 3,
        }

for _phrase, _meta in PHRASAL_IDIOMS.items():
    if _phrase not in OFFLINE_LEXICON:
        OFFLINE_LEXICON[_phrase] = {
            "word": _phrase,
            "lemma": _phrase,
            "phonetic": "",
            "phoneticUk": "",
            "pos": _meta.get("pos", "phrase"),
            "meaning": _meta.get("meaning", ""),
            "meaningEn": "",
            "cefrLevel": _meta.get("cefr", "B2"),
            "etymology": "",
            "collocations": [],
            "synonyms": [],
            "examTags": ["IELTS", "CET6"],
            "sentence": "",
            "sentenceZh": "",
            "collins": 3,
        }


def zipf_to_cefr(zipf: float) -> str:
    if zipf >= 5.3:
        return "A1"
    if zipf >= 4.7:
        return "A2"
    if zipf >= 4.1:
        return "B1"
    if zipf >= 3.4:
        return "B2"
    if zipf >= 2.6:
        return "C1"
    return "C2"


def estimate_cefr(word: str) -> str:
    w = word.lower().strip()
    if w in OFFLINE_LEXICON and OFFLINE_LEXICON[w].get("cefrLevel"):
        return OFFLINE_LEXICON[w]["cefrLevel"]
    z = zipf_frequency(w, "en")
    if z <= 0 and " " in w:
        return "B2"
    return zipf_to_cefr(z)


def lemmatize(word: str) -> str:
    w = re.sub(r"[^a-zA-Z'-]", "", word.lower()).strip("'-")
    if not w:
        return ""
    if w in IRREGULAR_LEMMAS:
        return IRREGULAR_LEMMAS[w]
    if w in OFFLINE_LEXICON:
        return w

    base_zipf = zipf_frequency(w, "en")
    candidates = []
    if len(w) > 4 and w.endswith("ies"):
        candidates.append(w[:-3] + "y")
    if len(w) > 4 and w.endswith("ied"):
        candidates.append(w[:-3] + "y")
    if len(w) > 5 and w.endswith("ing"):
        stem = w[:-3]
        candidates.extend([stem, stem + "e"])
        if len(stem) >= 2 and stem[-1] == stem[-2]:
            candidates.append(stem[:-1])
    if len(w) > 4 and w.endswith("ed"):
        stem = w[:-2]
        candidates.extend([stem, stem + "e"])
        if len(stem) >= 2 and stem[-1] == stem[-2]:
            candidates.append(stem[:-1])
    if len(w) > 4 and w.endswith("es"):
        candidates.extend([w[:-2], w[:-1]])
    if len(w) > 3 and w.endswith("s") and not w.endswith("ss"):
        candidates.append(w[:-1])

    for cand in candidates:
        if cand in OFFLINE_LEXICON:
            return cand
        cz = zipf_frequency(cand, "en")
        if cz >= max(2.2, base_zipf - 0.5):
            return cand
    return w


def _fetch_youdao(word: str, timeout: int = 4) -> Optional[Dict[str, Any]]:
    try:
        r = requests.get(
            "https://dict.youdao.com/jsonapi_s",
            params={"doctype": "json", "jsonversion": "4", "q": word},
            headers={"User-Agent": "Mozilla/5.0"},
            timeout=timeout,
        )
        if r.status_code != 200:
            return None
        data = r.json()
        ec_word = data.get("ec", {}).get("word", {})
        trs = ec_word.get("trs") or []
        pos_list = []
        meanings = []
        for t in trs[:3]:
            p = (t.get("pos") or "").strip()
            tr = (t.get("tran") or "").strip()
            if p and p not in pos_list:
                pos_list.append(p)
            if tr:
                meanings.append(f"{p} {tr}".strip())

        simple_word = (data.get("simple", {}).get("word") or [{}])[0]
        usphone = ec_word.get("usphone") or simple_word.get("usphone") or ""
        ukphone = ec_word.get("ukphone") or simple_word.get("ukphone") or usphone
        if usphone and not usphone.startswith("/"):
            usphone = f"/{usphone}/"
        if ukphone and not ukphone.startswith("/"):
            ukphone = f"/{ukphone}/"

        # English definition
        ee_trs = (data.get("ee", {}).get("word", {}).get("trs") or [])
        meaning_en = ""
        if ee_trs:
            first_tr = ee_trs[0].get("tr") or []
            if first_tr:
                meaning_en = first_tr[0].get("l", {}).get("i", [""])[0]

        # Bilingual example
        sents = data.get("blng_sents_part", {}).get("sentence-pair") or []
        sent_en = ""
        sent_zh = ""
        if sents:
            sent_en = re.sub(r"<[^>]+>", "", sents[0].get("sentence", "")).strip()
            sent_zh = (sents[0].get("sentence-translation") or "").strip()

        # Synonyms
        syno_list = []
        for sg in (data.get("syno", {}).get("synos") or [])[:2]:
            for w_obj in (sg.get("ws") or [])[:3]:
                sw = w_obj.get("w")
                if sw and sw.lower() != word.lower():
                    syno_list.append(sw)

        # Etymology
        etym_txt = ""
        etyms = data.get("etym", {}).get("etyms", {}).get("zh") or []
        if etyms:
            etym_txt = (etyms[0].get("value") or "").strip()[:140]

        exam_tags = data.get("ec", {}).get("exam_type") or []
        collins_star = int(data.get("collins", {}).get("collins_entries", [{}])[0].get("star") or 0)

        # Fallback to web_trans if ec.trs was empty
        if not meanings:
            wt = data.get("ec", {}).get("web_trans") or []
            if wt:
                meanings = wt[:2]

        if not meanings and not sent_en:
            return None

        return {
            "word": word.lower(),
            "lemma": word.lower(),
            "phonetic": usphone,
            "phoneticUk": ukphone,
            "pos": "/".join(pos_list[:2]),
            "meaning": "；".join(meanings)[:160],
            "meaningEn": meaning_en[:160],
            "sentence": sent_en[:240],
            "sentenceZh": sent_zh[:240],
            "etymology": etym_txt,
            "collocations": [],
            "synonyms": syno_list[:5],
            "examTags": exam_tags[:6],
            "collins": collins_star,
            "cefrLevel": estimate_cefr(word),
        }
    except Exception:
        return None


def lookup_word(word: str, allow_online: bool = True) -> Dict[str, Any]:
    raw = (word or "").strip().lower()
    if not raw:
        return {}
    lemma = raw if " " in raw else lemmatize(raw)

    # 1. Check offline curated dictionary first if complete
    offline = OFFLINE_LEXICON.get(raw) or OFFLINE_LEXICON.get(lemma)

    # 2. Check SQLite dictionary_cache
    for key in (raw, lemma):
        if not key:
            continue
        with get_conn() as conn:
            row = conn.execute("SELECT data_json FROM dictionary_cache WHERE word = ?", (key,)).fetchone()
            if row:
                try:
                    cached = json.loads(row["data_json"])
                    if offline:
                        # Merge offline etymology/collocations if online lacked them
                        for field in ("etymology", "collocations", "examTags", "cefrLevel"):
                            if not cached.get(field) and offline.get(field):
                                cached[field] = offline[field]
                    return cached
                except Exception:
                    pass

    if offline and not allow_online:
        return dict(offline)

    # 3. Live Youdao lookup
    if allow_online:
        fetched = _fetch_youdao(raw)
        if not fetched and lemma and lemma != raw:
            fetched = _fetch_youdao(lemma)
        if fetched:
            if offline:
                for field in ("etymology", "collocations", "cefrLevel"):
                    if not fetched.get(field) and offline.get(field):
                        fetched[field] = offline[field]
                fetched["examTags"] = list(dict.fromkeys((fetched.get("examTags") or []) + (offline.get("examTags") or [])))
            try:
                with get_conn() as conn:
                    conn.execute(
                        "INSERT OR REPLACE INTO dictionary_cache (word, data_json, updated_at_ms) VALUES (?, ?, ?)",
                        (raw, json.dumps(fetched, ensure_ascii=False), now_ms()),
                    )
            except Exception:
                pass
            return fetched

    if offline:
        return dict(offline)

    return {
        "word": raw,
        "lemma": lemma or raw,
        "phonetic": "",
        "phoneticUk": "",
        "pos": "",
        "meaning": "（离线未命中，联网或配置 AI 后可自动补全释义）",
        "meaningEn": "",
        "cefrLevel": estimate_cefr(lemma or raw),
        "etymology": "",
        "collocations": [],
        "synonyms": [],
        "examTags": [],
        "sentence": "",
        "sentenceZh": "",
        "collins": 0,
    }


def enrich_words_batch(words: List[str], max_workers: int = 6, allow_online: bool = True) -> Dict[str, Dict[str, Any]]:
    unique = list(dict.fromkeys(w.strip().lower() for w in words if w and w.strip()))
    results: Dict[str, Dict[str, Any]] = {}
    if not unique:
        return results
    with concurrent.futures.ThreadPoolExecutor(max_workers=min(max_workers, len(unique))) as pool:
        future_map = {pool.submit(lookup_word, w, allow_online): w for w in unique}
        for fut in concurrent.futures.as_completed(future_map):
            w = future_map[fut]
            try:
                results[w] = fut.result()
            except Exception:
                results[w] = lookup_word(w, allow_online=False)
    return results


def search_dictionary(query: str, limit: int = 12) -> List[Dict[str, Any]]:
    q = (query or "").strip().lower()
    if not q:
        return []
    hits: List[Dict[str, Any]] = []
    # Exact lookup first if ASCII word
    if re.fullmatch(r"[a-zA-Z\s'-]{2,40}", q):
        exact = lookup_word(q, allow_online=True)
        if exact and exact.get("meaning"):
            hits.append(exact)

    # Search offline lexicon
    for k, entry in OFFLINE_LEXICON.items():
        if k == q:
            continue
        if q in k or q in (entry.get("meaning") or "").lower():
            hits.append(dict(entry))
            if len(hits) >= limit:
                break
    return hits[:limit]
