import { AppState, SyncMeta } from '../types';

export function resolveServerBase(metaUrl?: string): string {
  if (metaUrl && metaUrl.trim()) return metaUrl.trim().replace(/\/+$/, '');
  if (typeof location !== 'undefined' && location.protocol.startsWith('http')) {
    return location.origin;
  }
  return 'http://127.0.0.1:8787';
}

export async function apiJson<T>(
  baseUrl: string,
  path: string,
  options: RequestInit = {},
  token?: string
): Promise<T> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...((options.headers as Record<string, string>) || {}),
  };
  if (token) {
    headers['Authorization'] = `Bearer ${token}`;
  }
  const res = await fetch(`${resolveServerBase(baseUrl)}${path}`, {
    ...options,
    headers,
  });
  const text = await res.text();
  let data: Record<string, unknown> = {};
  try {
    data = text ? JSON.parse(text) : {};
  } catch {
    data = { detail: text };
  }
  if (!res.ok) {
    throw new Error((data.detail as string) || `HTTP ${res.status}`);
  }
  return data as T;
}

export function buildCloudSnapshot(state: AppState) {
  return {
    version: 2,
    cards: state.cards,
    mediaSources: state.mediaSources,
    assessments: state.assessments,
    profile: state.profile,
    discipline: state.discipline,
  };
}

export function mergeCloudSnapshot(state: AppState, snap: Record<string, unknown>): AppState {
  if (!snap) return state;
  const cardMap = new Map(state.cards.map((c) => [c.id, c]));
  for (const rc of (snap.cards as AppState['cards']) || []) {
    const loc = cardMap.get(rc.id);
    if (!loc || (rc.updatedAtMs || 0) >= (loc.updatedAtMs || 0)) {
      if (rc.deletedAtMs) cardMap.delete(rc.id);
      else cardMap.set(rc.id, rc);
    }
  }

  const mediaMap = new Map(state.mediaSources.map((m) => [m.id, m]));
  for (const rm of (snap.mediaSources as AppState['mediaSources']) || []) {
    const loc = mediaMap.get(rm.id);
    if (!loc || (rm.updatedAtMs || 0) >= (loc.updatedAtMs || 0)) {
      if (rm.deletedAtMs) mediaMap.delete(rm.id);
      else mediaMap.set(rm.id, rm);
    }
  }

  const assessMap = new Map(state.assessments.map((a) => [a.id, a]));
  for (const ra of (snap.assessments as AppState['assessments']) || []) {
    if (!assessMap.has(ra.id)) assessMap.set(ra.id, ra);
  }

  const rProf = snap.profile as AppState['profile'] | undefined;
  const profile =
    rProf && (rProf.updatedAtMs || 0) > (state.profile.updatedAtMs || 0) ? rProf : state.profile;

  const rDisc = snap.discipline as AppState['discipline'] | undefined;
  const discipline =
    rDisc && (rDisc.updatedAtMs || 0) > (state.discipline.updatedAtMs || 0) ? rDisc : state.discipline;

  return {
    ...state,
    cards: Array.from(cardMap.values()),
    mediaSources: Array.from(mediaMap.values()),
    assessments: Array.from(assessMap.values()),
    profile,
    discipline,
  };
}

export async function runServerBidirectionalSync(
  state: AppState,
  syncMeta: SyncMeta
): Promise<{ nextState: AppState; nextCursor: number; acceptedCount: number }> {
  const base = resolveServerBase(syncMeta.serverUrl);
  const pull = await apiJson<{
    serverCursor: number;
    cards: AppState['cards'];
    reviewLogs: AppState['reviewLogs'];
    profile: AppState['profile'] | null;
    assessments: AppState['assessments'];
    mediaSources: AppState['mediaSources'];
    discipline: AppState['discipline'] | null;
  }>(base, `/v1/sync/pull?cursor=${syncMeta.cursor || 0}`, { method: 'GET' }, syncMeta.token);

  let merged = mergeCloudSnapshot(state, {
    cards: pull.cards,
    mediaSources: pull.mediaSources,
    assessments: pull.assessments,
    profile: pull.profile || undefined,
    discipline: pull.discipline || undefined,
  });

  // Merge review logs
  const logIds = new Set(merged.reviewLogs.map((l) => l.id));
  const newLogs = [...merged.reviewLogs];
  for (const rl of pull.reviewLogs || []) {
    if (!logIds.has(rl.id)) newLogs.push(rl);
  }
  merged = { ...merged, reviewLogs: newLogs.slice(-800) };

  const dirtySet = new Set(syncMeta.dirtyCardIds || []);
  const cardsToPush = dirtySet.size > 0
    ? merged.cards.filter((c) => dirtySet.has(c.id))
    : (syncMeta.cursor === 0 ? merged.cards : []);

  const pushPayload = {
    deviceId: syncMeta.deviceId,
    clientCursor: syncMeta.cursor || 0,
    dirtyCards: cardsToPush.map((c) => ({ ...c, originDeviceId: syncMeta.deviceId })),
    reviewLogs: merged.reviewLogs.slice(-80).map((l) => ({ ...l, originDeviceId: syncMeta.deviceId })),
    profile: merged.profile,
    assessments: merged.assessments.map((a) => ({ ...a, originDeviceId: syncMeta.deviceId })),
    mediaSources: merged.mediaSources.map((m) => ({ ...m, originDeviceId: syncMeta.deviceId })),
    discipline: merged.discipline,
  };

  const push = await apiJson<{
    serverCursor: number;
    acceptedIds: string[];
    conflicts: AppState['cards'];
  }>(base, '/v1/sync/push', { method: 'POST', body: JSON.stringify(pushPayload) }, syncMeta.token);

  if (push.conflicts && push.conflicts.length > 0) {
    const map = new Map(merged.cards.map((c) => [c.id, c]));
    for (const sc of push.conflicts) {
      if (sc.deletedAtMs) map.delete(sc.id);
      else map.set(sc.id, sc);
    }
    merged = { ...merged, cards: Array.from(map.values()) };
  }

  // Filter out purged tombstones after server accepted them
  const acceptedSet = new Set(push.acceptedIds || []);
  merged = {
    ...merged,
    cards: merged.cards.filter((c) => !(c.deletedAtMs && acceptedSet.has(c.id))),
  };

  return {
    nextState: merged,
    nextCursor: Math.max(pull.serverCursor || 0, push.serverCursor || 0),
    acceptedCount: (push.acceptedIds || []).length,
  };
}
