"""
Personalized i+1 Smart Worthy-Word & Idiom Extraction Engine.
Scores tokens and multi-word phrasal verbs against the user's CEFR level,
target exam, known-word blacklist, and existing vocabulary vault.
"""
import re
from collections import Counter
from typing import Any, Dict, List, Optional, Set
from wordfreq import zipf_frequency

from .lexicon import OFFLINE_LEXICON, enrich_words_batch, estimate_cefr, lemmatize
from .wordbooks_data import PHRASAL_IDIOMS

CEFR_RANK = {"A1": 1, "A2": 2, "B1": 3, "B2": 4, "C1": 5, "C2": 6}

STOP_WORDS = {
    "the", "be", "to", "of", "and", "a", "in", "that", "have", "i", "it", "for", "not", "on", "with",
    "he", "as", "you", "do", "at", "this", "but", "his", "by", "from", "they", "we", "say", "her",
    "she", "or", "an", "will", "my", "one", "all", "would", "there", "their", "what", "so", "up",
    "out", "if", "about", "who", "get", "which", "go", "me", "when", "make", "can", "like", "time",
    "no", "just", "him", "know", "take", "into", "year", "your", "good", "some", "could", "them",
    "see", "other", "than", "then", "now", "look", "only", "come", "its", "over", "think", "also",
    "back", "after", "use", "two", "how", "our", "work", "first", "well", "way", "even", "new",
    "want", "because", "any", "these", "give", "day", "most", "us", "are", "was", "were", "is",
    "been", "has", "had", "very", "much", "more", "really", "here", "where", "why", "should",
    "still", "being", "many", "such", "those", "through", "before", "between", "under", "while",
    "every", "never", "always", "might", "without", "within", "about", "there", "thing", "things",
    "going", "doing", "something", "anything", "nothing", "everything", "someone", "anyone",
    "people", "world", "really", "quite", "pretty", "maybe", "actually", "literally", "basically",
    "however", "therefore", "although", "though", "unless", "since", "until", "during", "around",
    "another", "much", "many", "several", "already", "often", "sometimes", "usually", "today",
    "tomorrow", "yesterday", "morning", "night", "week", "month", "years", "times", "place",
    "right", "left", "great", "little", "small", "large", "high", "long", "short", "different",
}


def _normalize_cefr(cefr: str) -> str:
    c = (cefr or "B1").upper().rstrip("+")
    return c if c in CEFR_RANK else "B1"


def _score_candidate(
    lemma: str,
    cefr: str,
    is_idiom: bool,
    doc_freq: int,
    exam_tags: List[str],
    collins: int,
    user_cefr: str,
    target_exam: str,
) -> tuple[int, str, str]:
    u_rank = CEFR_RANK.get(_normalize_cefr(user_cefr), 3)
    w_rank = CEFR_RANK.get(_normalize_cefr(cefr), 4)
    delta = w_rank - u_rank

    score = 45
    reasons = []
    zone_tag = "golden_i1"

    # 1. i+1 Zone fit
    if delta == 0:
        score += 28
        reasons.append(f"契合 {user_cefr} 当前水平")
    elif delta == 1:
        score += 36
        reasons.append(f"黄金 i+1 进阶词 ({cefr})")
    elif delta == 2:
        score += 20
        zone_tag = "stretch"
        reasons.append(f"高阶拔高词 ({cefr})")
    elif delta == -1:
        score += 4
        zone_tag = "basic"
        reasons.append(f"巩固词 ({cefr})")
    else:
        score -= 32
        zone_tag = "basic" if delta < 0 else "stretch"
        reasons.append(f"低于舒适区 ({cefr})" if delta < 0 else f"跨度较大 ({cefr})")

    # 2. Target Exam alignment
    exam_norm = (target_exam or "").upper()
    if exam_norm and any(exam_norm in t.upper() for t in exam_tags):
        score += 18
        if zone_tag != "basic":
            zone_tag = "exam_core"
        reasons.append(f"{exam_norm} 考纲高频")

    # 3. Idiom / Phrasal verb bonus
    if is_idiom:
        score += 18
        zone_tag = "golden_i1"
        reasons.append("地道短语/习语")

    # 4. Utility & Salience
    if collins >= 3:
        score += 8
    if doc_freq >= 2:
        score += 6
        reasons.append(f"文中出现 {doc_freq} 次")

    score = max(5, min(99, score))
    return score, zone_tag, " · ".join(reasons[:2])


def extract_worthy_vocabulary(
    text: str = "",
    segments: Optional[List[Dict[str, Any]]] = None,
    user_cefr: str = "B1",
    target_exam: str = "IELTS",
    known_words: Optional[Set[str]] = None,
    existing_words: Optional[Set[str]] = None,
    source_type: str = "web",
    source_label: str = "",
    source_url: str = "",
    max_items: int = 18,
    filter_mode: str = "i1",  # "i1" | "exam" | "all"
    allow_online: bool = True,
) -> List[Dict[str, Any]]:
    """
    Analyze text or timestamped segments and return ranked worthy vocabulary & idioms.
    """
    known = {w.lower() for w in (known_words or set())}
    existing = {w.lower() for w in (existing_words or set())}

    if segments:
        norm_segments = [
            {
                "en": (seg.get("en") or seg.get("text") or "").strip(),
                "zh": (seg.get("zh") or "").strip(),
                "start": float(seg.get("start") or 0),
            }
            for seg in segments
            if (seg.get("en") or seg.get("text") or "").strip()
        ]
    else:
        raw_sents = [s.strip() for s in re.split(r"(?<=[.!?])\s+|\n+", text or "") if s.strip()]
        norm_segments = [{"en": s, "zh": "", "start": 0.0} for s in raw_sents]

    if not norm_segments:
        return []

    freq_counter: Counter = Counter()
    first_occurrence: Dict[str, Dict[str, Any]] = {}

    # Scan idioms & single tokens
    for seg in norm_segments:
        sent = seg["en"]
        sent_lower = sent.lower()

        # Check multi-word idioms
        for phrase in PHRASAL_IDIOMS:
            if phrase in sent_lower and re.search(rf"\b{re.escape(phrase)}\b", sent_lower):
                if phrase in known:
                    continue
                freq_counter[phrase] += 1
                if phrase not in first_occurrence:
                    first_occurrence[phrase] = {
                        "word": phrase,
                        "lemma": phrase,
                        "is_idiom": True,
                        "sentence": sent[:240],
                        "sentenceZh": seg["zh"][:240],
                        "timestampSec": round(seg["start"], 1),
                    }

        # Check single English tokens
        for raw_tok in re.findall(r"[A-Za-z][A-Za-z'-]{3,}", sent):
            # Ignore ALL-CAPS acronyms unless common length
            if raw_tok.isupper() and len(raw_tok) <= 4:
                continue
            cleaned = raw_tok.lower().strip("'-")
            if len(cleaned) < 4 or cleaned in STOP_WORDS:
                continue
            lemma = lemmatize(cleaned)
            if not lemma or len(lemma) < 4 or lemma in STOP_WORDS:
                continue
            if lemma in known or cleaned in known:
                continue
            # Filter out obvious nonsense/non-English tokens (no zipf and not in offline dict)
            z = zipf_frequency(lemma, "en")
            if z <= 0.0 and lemma not in OFFLINE_LEXICON:
                continue

            freq_counter[lemma] += 1
            if lemma not in first_occurrence:
                first_occurrence[lemma] = {
                    "word": lemma,
                    "lemma": lemma,
                    "is_idiom": False,
                    "sentence": sent[:240],
                    "sentenceZh": seg["zh"][:240],
                    "timestampSec": round(seg["start"], 1),
                }

    if not first_occurrence:
        return []

    # Pre-rank before online enrichment to avoid excessive network calls on huge articles
    pre_scored = []
    u_rank = CEFR_RANK.get(_normalize_cefr(user_cefr), 3)
    for key, occ in first_occurrence.items():
        cefr = estimate_cefr(key)
        w_rank = CEFR_RANK.get(cefr, 4)
        off = OFFLINE_LEXICON.get(key, {})
        quick_score, _, _ = _score_candidate(
            key, cefr, occ["is_idiom"], freq_counter[key],
            off.get("examTags", []), off.get("collins", 0), user_cefr, target_exam
        )
        # In i1 mode, skip words way below user level unless there are very few candidates
        if filter_mode == "i1" and not occ["is_idiom"] and (w_rank - u_rank) <= -2:
            continue
        pre_scored.append((quick_score, key, occ))

    # Fallback if i1 filtered everything out (e.g., very simple children's text for C2 user)
    if not pre_scored:
        for key, occ in first_occurrence.items():
            pre_scored.append((40, key, occ))

    pre_scored.sort(key=lambda x: x[0], reverse=True)
    top_candidates = pre_scored[: min(len(pre_scored), max(max_items + 6, 24))]

    # Enrich top candidates concurrently via dictionary cache / Youdao
    enriched_map = enrich_words_batch(
        [k for _, k, _ in top_candidates], max_workers=6, allow_online=allow_online
    )

    results: List[Dict[str, Any]] = []
    for _, key, occ in top_candidates:
        info = enriched_map.get(key) or OFFLINE_LEXICON.get(key) or {}
        cefr = info.get("cefrLevel") or estimate_cefr(key)
        exam_tags = info.get("examTags") or []
        collins = int(info.get("collins") or 0)
        score, zone_tag, reason = _score_candidate(
            key, cefr, occ["is_idiom"], freq_counter[key], exam_tags, collins, user_cefr, target_exam
        )

        if filter_mode == "exam" and target_exam:
            if not any(target_exam.upper() in t.upper() for t in exam_tags) and zone_tag == "basic":
                continue

        # Prefer original media sentence; fallback to dictionary bilingual sentence
        sentence = occ["sentence"] or info.get("sentence", "")
        sentence_zh = occ["sentenceZh"] or info.get("sentenceZh", "")

        results.append({
            "word": key,
            "lemma": key,
            "phonetic": info.get("phonetic", ""),
            "phoneticUk": info.get("phoneticUk", ""),
            "pos": info.get("pos", "phrase" if occ["is_idiom"] else ""),
            "meaning": info.get("meaning", "（可点击查看详情）"),
            "meaningEn": info.get("meaningEn", ""),
            "sentence": sentence,
            "sentenceZh": sentence_zh,
            "etymology": info.get("etymology", ""),
            "collocations": info.get("collocations", []),
            "synonyms": info.get("synonyms", []),
            "examTags": exam_tags,
            "cefrLevel": cefr,
            "worthinessScore": score,
            "zoneTag": zone_tag,
            "recommendReason": reason,
            "sourceType": source_type,
            "sourceLabel": source_label,
            "sourceUrl": source_url,
            "timestampSec": occ["timestampSec"],
            "inVault": key in existing,
        })

    results.sort(key=lambda x: (x["inVault"], -x["worthinessScore"]))
    return results[:max_items]
