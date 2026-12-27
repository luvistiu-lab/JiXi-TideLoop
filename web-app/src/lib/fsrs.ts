import { VocabCard, FsrsState } from '../types';

export const DAY_MS = 86_400_000;
const W = [
  0.40255, 1.18385, 3.173, 15.69105,
  7.1949, 0.5345, 1.4604, 0.0046,
  1.54575, 0.1192, 1.01925, 1.9395,
  0.11, 0.29605, 2.2698, 0.2315,
  2.9898, 0.51655, 0.6621,
];
const DECAY = -0.5;
const FACTOR = 19.0 / 81.0;

function clamp(v: number, lo: number, hi: number): number {
  return Math.max(lo, Math.min(hi, v));
}

export function calcRetrievability(elapsedDays: number, stability: number): number {
  if (stability <= 0) return 0;
  if (elapsedDays <= 0) return 1;
  return Math.pow(1 + (FACTOR * elapsedDays) / stability, DECAY);
}

export function calcCardRetention(card: VocabCard, nowMs = Date.now()): number {
  if (card.reps === 0) return 100;
  const elapsed = Math.max(0, (nowMs - (card.lastReviewedAtMs || nowMs)) / DAY_MS);
  return Math.round(calcRetrievability(elapsed, Math.max(0.4, card.stability || 1)) * 100);
}

export function nextIntervalDays(stability: number, desiredRetention = 0.9): number {
  const r = clamp(desiredRetention, 0.7, 0.98);
  const ivl = (stability / FACTOR) * (Math.pow(r, 1 / DECAY) - 1);
  return Math.max(0.007, Number(ivl.toFixed(3)));
}

function initStability(rating: number): number {
  return Math.max(0.1, W[clamp(rating, 1, 4) - 1]);
}

function initDifficulty(rating: number): number {
  const r = clamp(rating, 1, 4);
  return clamp(W[4] - Math.exp(W[5] * (r - 1)) + 1, 1, 10);
}

function nextDifficulty(d: number, rating: number): number {
  const r = clamp(rating, 1, 4);
  const deltaD = -W[6] * (r - 3);
  const newD = d + deltaD * ((10 - d) / 9);
  const d0_4 = initDifficulty(4);
  return clamp(Number((W[7] * d0_4 + (1 - W[7]) * newD).toFixed(4)), 1, 10);
}

function stabilityAfterRecall(d: number, s: number, r: number, rating: number): number {
  const hardPenalty = rating === 2 ? W[15] : 1;
  const easyBonus = rating === 4 ? W[16] : 1;
  const growth =
    Math.exp(W[8]) *
    (11 - d) *
    Math.pow(s, -W[9]) *
    (Math.exp((1 - r) * W[10]) - 1) *
    hardPenalty *
    easyBonus;
  return Math.max(0.1, Number((s * (1 + growth)).toFixed(4)));
}

function stabilityAfterLapse(d: number, s: number, r: number): number {
  const ns =
    W[11] *
    Math.pow(d, -W[12]) *
    (Math.pow(s + 1, W[13]) - 1) *
    Math.exp((1 - r) * W[14]);
  return clamp(Number(ns.toFixed(4)), 0.1, Math.max(0.2, s * 0.85));
}

export function scheduleCardFsrs5(
  card: VocabCard,
  rating: 1 | 2 | 3 | 4,
  nowMs = Date.now(),
  desiredRetention = 0.9
): {
  fsrsState: FsrsState;
  stability: number;
  difficulty: number;
  reps: number;
  lapses: number;
  elapsedDays: number;
  scheduledDays: number;
  dueAtMs: number;
  lastReviewedAtMs: number;
  retrievabilityBefore: number;
} {
  const reps = card.reps || 0;
  const lapses = card.lapses || 0;
  const s = card.stability || 1;
  const d = card.difficulty || 5;
  const lastRev = card.lastReviewedAtMs || nowMs;
  const elapsedDays = reps > 0 ? Math.max(0, (nowMs - lastRev) / DAY_MS) : 0;
  const retBefore = reps > 0 ? calcRetrievability(elapsedDays, s) : 1;

  let newS: number;
  let newD: number;
  let newState: FsrsState;
  let scheduledDays: number;
  let newLapses = lapses;
  let newReps = reps + 1;

  if (card.fsrsState === 'new' || reps === 0) {
    newS = initStability(rating);
    newD = initDifficulty(rating);
    if (rating === 1) {
      newState = 'learning';
      scheduledDays = 10 / 1440;
      newLapses += 1;
    } else if (rating === 2) {
      newState = 'learning';
      scheduledDays = 0.5;
    } else if (rating === 3) {
      newState = 'review';
      scheduledDays = nextIntervalDays(newS, desiredRetention);
    } else {
      newState = 'review';
      scheduledDays = Math.max(2, nextIntervalDays(newS, desiredRetention));
    }
  } else {
    newD = nextDifficulty(d, rating);
    if (rating === 1) {
      newS = stabilityAfterLapse(newD, s, retBefore);
      newState = 'relearning';
      scheduledDays = 10 / 1440;
      newLapses += 1;
    } else {
      if (elapsedDays < 1) {
        const shortFactor = Math.exp(W[17] * (rating - 3 + W[18]));
        newS = Math.max(0.15, Number((s * shortFactor).toFixed(4)));
      } else {
        newS = stabilityAfterRecall(newD, s, retBefore, rating);
      }
      newState = 'review';
      scheduledDays = Math.max(rating === 2 ? 0.25 : 1, nextIntervalDays(newS, desiredRetention));
    }
  }

  return {
    fsrsState: newState,
    stability: Number(newS.toFixed(3)),
    difficulty: Number(newD.toFixed(2)),
    reps: newReps,
    lapses: newLapses,
    elapsedDays: Number(elapsedDays.toFixed(3)),
    scheduledDays: Number(scheduledDays.toFixed(3)),
    dueAtMs: Math.round(nowMs + scheduledDays * DAY_MS),
    lastReviewedAtMs: nowMs,
    retrievabilityBefore: Number(retBefore.toFixed(4)),
  };
}

export function formatInterval(days: number): string {
  if (days < 1 / 24) return `${Math.max(1, Math.round(days * 1440))} 分钟`;
  if (days < 1) return `${Math.max(1, Math.round(days * 24))} 小时`;
  return `${days % 1 === 0 ? days : days.toFixed(1)} 天`;
}
