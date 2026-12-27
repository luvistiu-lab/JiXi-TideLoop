"""
FSRS-5 (Free Spaced Repetition Scheduler v5) mathematical memory curve implementation.
Reference: https://github.com/open-spaced-repetition/fsrs4anki
"""
import math
from typing import Dict, Any

DAY_MS = 86_400_000
MIN_MS = 60_000

# Default FSRS-5 19-parameter vector
W = [
    0.40255, 1.18385, 3.173, 15.69105,
    7.1949, 0.5345, 1.4604, 0.0046,
    1.54575, 0.1192, 1.01925, 1.9395,
    0.11, 0.29605, 2.2698, 0.2315,
    2.9898, 0.51655, 0.6621,
]

DECAY = -0.5
FACTOR = 19.0 / 81.0


def clamp(val: float, lo: float, hi: float) -> float:
    return max(lo, min(hi, val))


def retrievability(elapsed_days: float, stability: float) -> float:
    """Power-law forgetting curve: R(t, S) = (1 + FACTOR * t / S)^(-0.5)."""
    if stability <= 0:
        return 0.0
    if elapsed_days <= 0:
        return 1.0
    return (1.0 + FACTOR * elapsed_days / stability) ** DECAY


def next_interval_days(stability: float, desired_retention: float = 0.9) -> float:
    """Compute optimal interval in days for target retention R_d."""
    r = clamp(desired_retention, 0.70, 0.98)
    ivl = (stability / FACTOR) * (r ** (1.0 / DECAY) - 1.0)
    return max(0.007, round(ivl, 3))  # minimum ~10 minutes


def init_stability(rating: int) -> float:
    return max(0.1, W[clamp_rating(rating) - 1])


def init_difficulty(rating: int) -> float:
    r = clamp_rating(rating)
    d = W[4] - math.exp(W[5] * (r - 1)) + 1.0
    return clamp(d, 1.0, 10.0)


def clamp_rating(rating: int) -> int:
    return max(1, min(4, int(rating)))


def next_difficulty(d: float, rating: int) -> float:
    r = clamp_rating(rating)
    delta_d = -W[6] * (r - 3.0)
    new_d = d + delta_d * ((10.0 - d) / 9.0)
    # Mean reversion toward D0(4)
    d0_4 = init_difficulty(4)
    reverted = W[7] * d0_4 + (1.0 - W[7]) * new_d
    return clamp(round(reverted, 4), 1.0, 10.0)


def stability_after_recall(d: float, s: float, r: float, rating: int) -> float:
    hard_penalty = W[15] if rating == 2 else 1.0
    easy_bonus = W[16] if rating == 4 else 1.0
    growth = (
        math.exp(W[8])
        * (11.0 - d)
        * (s ** (-W[9]))
        * (math.exp((1.0 - r) * W[10]) - 1.0)
        * hard_penalty
        * easy_bonus
    )
    return max(0.1, round(s * (1.0 + growth), 4))


def stability_after_lapse(d: float, s: float, r: float) -> float:
    new_s = (
        W[11]
        * (d ** (-W[12]))
        * (((s + 1.0) ** W[13]) - 1.0)
        * math.exp((1.0 - r) * W[14])
    )
    return clamp(round(new_s, 4), 0.1, max(0.2, s * 0.85))


def schedule_card(
    card: Dict[str, Any],
    rating: int,
    now_ms: int,
    desired_retention: float = 0.9,
) -> Dict[str, Any]:
    """
    Advance a card's FSRS-5 state for rating in {1: Again, 2: Hard, 3: Good, 4: Easy}.
    Returns a dict of updated scheduling fields + retrievability before review.
    """
    r_grade = clamp_rating(rating)
    state = card.get("fsrsState") or card.get("fsrs_state") or "new"
    reps = int(card.get("reps") or 0)
    lapses = int(card.get("lapses") or 0)
    s = float(card.get("stability") or 1.0)
    d = float(card.get("difficulty") or 5.0)
    last_rev = int(card.get("lastReviewedAtMs") or card.get("last_reviewed_at_ms") or now_ms)

    elapsed_days = max(0.0, (now_ms - last_rev) / DAY_MS) if reps > 0 else 0.0
    ret_before = retrievability(elapsed_days, s) if reps > 0 else 1.0

    if state == "new" or reps == 0:
        new_s = init_stability(r_grade)
        new_d = init_difficulty(r_grade)
        if r_grade == 1:
            new_state = "learning"
            scheduled_days = 10.0 / 1440.0  # 10 min
            new_lapses = lapses + 1
        elif r_grade == 2:
            new_state = "learning"
            scheduled_days = 0.5  # 12 hours
            new_lapses = lapses
        elif r_grade == 3:
            new_state = "review"
            scheduled_days = next_interval_days(new_s, desired_retention)
            new_lapses = lapses
        else:
            new_state = "review"
            scheduled_days = max(2.0, next_interval_days(new_s, desired_retention))
            new_lapses = lapses
        new_reps = 1
    else:
        new_d = next_difficulty(d, r_grade)
        new_reps = reps + 1
        if r_grade == 1:
            new_s = stability_after_lapse(new_d, s, ret_before)
            new_state = "relearning"
            scheduled_days = 10.0 / 1440.0  # 10 min
            new_lapses = lapses + 1
        else:
            # Same-day short-term stability adjustment if elapsed < 1 day
            if elapsed_days < 1.0:
                short_factor = math.exp(W[17] * (r_grade - 3 + W[18]))
                new_s = max(0.15, round(s * short_factor, 4))
            else:
                new_s = stability_after_recall(new_d, s, ret_before, r_grade)
            new_state = "review"
            scheduled_days = max(0.25 if r_grade == 2 else 1.0, next_interval_days(new_s, desired_retention))
            new_lapses = lapses

    due_at_ms = int(now_ms + scheduled_days * DAY_MS)
    return {
        "fsrsState": new_state,
        "stability": round(new_s, 3),
        "difficulty": round(new_d, 2),
        "reps": new_reps,
        "lapses": new_lapses,
        "elapsedDays": round(elapsed_days, 3),
        "scheduledDays": round(scheduled_days, 3),
        "dueAtMs": due_at_ms,
        "lastReviewedAtMs": now_ms,
        "retrievabilityBefore": round(ret_before, 4),
    }


def preview_intervals(
    card: Dict[str, Any],
    now_ms: int,
    desired_retention: float = 0.9,
) -> Dict[int, float]:
    return {
        rating: schedule_card(card, rating, now_ms, desired_retention)["scheduledDays"]
        for rating in (1, 2, 3, 4)
    }
