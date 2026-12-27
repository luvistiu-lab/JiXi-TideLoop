"""
Adaptive Computerized Adaptive Testing (CAT) / 2PL-IRT Proficiency Assessment Engine.
Estimates learner ability theta in [-2.5, +2.5], SE(theta), CEFR band (A1-C2+),
estimated vocabulary size, 5-dimension radar, and exam readiness benchmarks.
"""
import math
from typing import Any, Dict, List
from .wordbooks_data import ASSESSMENT_BANK

ITEM_MAP = {item["id"]: item for item in ASSESSMENT_BANK}


def _irf_prob(theta: float, a: float, b: float) -> float:
    z = max(-15.0, min(15.0, a * (theta - b)))
    return 1.0 / (1.0 + math.exp(-z))


def _fisher_info(theta: float, a: float, b: float) -> float:
    p = _irf_prob(theta, a, b)
    return (a ** 2) * p * (1.0 - p)


def theta_to_cefr(theta: float) -> str:
    if theta < -1.55:
        return "A1"
    if theta < -0.90:
        return "A2"
    if theta < -0.45:
        return "B1"
    if theta < -0.05:
        return "B1+"
    if theta < 0.45:
        return "B2"
    if theta < 0.85:
        return "B2+"
    if theta < 1.35:
        return "C1"
    if theta < 1.75:
        return "C1+"
    return "C2"


def theta_to_vocab_size(theta: float) -> int:
    # Smooth logistic mapping from theta [-2.5, +2.5] to [800, 18500]
    norm = 1.0 / (1.0 + math.exp(-1.15 * (theta - 0.1)))
    return int(round((800 + norm * 17700) / 50) * 50)


def recommend_deck_for_cefr(cefr: str) -> str:
    c = cefr.upper().rstrip("+")
    return {
        "A1": "cet4",
        "A2": "cet4",
        "B1": "cet4",
        "B2": "ielts",
        "C1": "toefl",
        "C2": "gre",
    }.get(c, "ielts")


def evaluate_responses(responses: List[Dict[str, Any]]) -> Dict[str, Any]:
    """
    Estimate theta via Newton-Raphson MLE with Bayesian N(0, 1.25^2) prior
    so extreme all-correct / all-wrong patterns converge cleanly.
    """
    theta = 0.0
    valid_items = []
    correct_count = 0

    dim_stats: Dict[str, List[float]] = {
        "breadth": [],
        "context": [],
        "listening": [],
        "spelling": [],
        "academic": [],
    }

    for r in responses:
        item = ITEM_MAP.get(r.get("questionId"))
        if not item:
            continue
        is_correct = bool(r.get("isCorrect"))
        if is_correct:
            correct_count += 1
        valid_items.append((item, 1.0 if is_correct else 0.0))
        dim = item.get("dimension", "breadth")
        # Weight harder items higher in dimension mastery
        difficulty_bonus = max(0.3, min(1.3, (item["theta_b"] + 2.5) / 3.5))
        dim_stats.setdefault(dim, []).append(100.0 * difficulty_bonus if is_correct else 20.0)

    if valid_items:
        prior_var = 1.25 ** 2
        for _ in range(18):
            grad = -theta / prior_var
            hess = -1.0 / prior_var
            for item, u in valid_items:
                a = item["a"]
                b = item["theta_b"]
                p = _irf_prob(theta, a, b)
                grad += a * (u - p)
                hess -= (a ** 2) * p * (1.0 - p)
            step = grad / (-hess) if hess != 0 else 0.0
            theta = max(-2.5, min(2.5, theta + step))
            if abs(step) < 1e-4:
                break

    info_sum = 0.64 + sum(_fisher_info(theta, item["a"], item["theta_b"]) for item, _ in valid_items)
    se = round(1.0 / math.sqrt(max(0.2, info_sum)), 3)
    cefr = theta_to_cefr(theta)
    vocab_est = theta_to_vocab_size(theta)

    # Compute 5-dimension radar (0-100)
    base_pct = max(22, min(96, int(round((theta + 2.5) / 5.0 * 78 + 18))))
    dimensions = {}
    for d_key in ("breadth", "context", "listening", "spelling", "academic"):
        vals = dim_stats.get(d_key) or []
        if vals:
            raw_avg = sum(vals) / len(vals)
            dimensions[d_key] = max(18, min(99, int(round(0.45 * raw_avg + 0.55 * base_pct))))
        else:
            dimensions[d_key] = base_pct

    # Exam readiness benchmarks
    cet4_score = max(280, min(680, int(round(425 + (theta + 0.55) * 105))))
    cet6_score = max(260, min(670, int(round(425 + (theta - 0.05) * 105))))
    ielts_band = round(max(4.0, min(9.0, 6.0 + theta * 1.15)) * 2) / 2
    toefl_score = max(40, min(118, int(round(78 + theta * 18))))

    return {
        "theta": round(theta, 3),
        "se": se,
        "cefrLevel": cefr,
        "estimatedVocab": vocab_est,
        "recommendedDeck": recommend_deck_for_cefr(cefr),
        "totalQuestions": len(valid_items),
        "correctCount": correct_count,
        "dimensions": dimensions,
        "examReadiness": {
            "CET4": f"约 {cet4_score} 分",
            "CET6": f"约 {cet6_score} 分",
            "IELTS": f"Band {ielts_band}",
            "TOEFL": f"约 {toefl_score} 分",
        },
    }


def select_next_item(theta: float, answered_ids: List[str], preferred_type: str = "") -> Dict[str, Any]:
    answered = set(answered_ids)
    candidates = [it for it in ASSESSMENT_BANK if it["id"] not in answered]
    if not candidates:
        return {}
    if preferred_type:
        typed = [it for it in candidates if it["type"] == preferred_type]
        if typed:
            candidates = typed
    best = max(candidates, key=lambda it: _fisher_info(theta, it["a"], it["theta_b"]))
    return best
