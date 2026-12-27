import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  Activity, BookOpen, Brain, Cloud, Coins, Flame, Headphones, Heart,
  Moon, ScanLine, ShieldAlert, Sun
} from 'lucide-react';
import {
  AiConfig, AppState, AssessmentResult, MediaSource, StudyMode, SyncMeta,
  TabKey, VocabCard, WorthyCandidate
} from './types';
import { createInitialSeedState } from './data/offlineSeed';
import { scheduleCardFsrs5 } from './lib/fsrs';
import { apiJson, resolveServerBase, runServerBidirectionalSync } from './lib/api';
import { StudyStudio } from './components/StudyStudio';
import { CaptureHub } from './components/CaptureHub';
import { ImmersiveTheater } from './components/ImmersiveTheater';
import { AssessmentCenter } from './components/AssessmentCenter';
import { VaultAndAnalytics } from './components/VaultAndAnalytics';
import { CloudSyncCenter } from './components/CloudSyncCenter';

const STATE_KEY = 'tideloop_v2_state';
const SYNC_KEY = 'tideloop_v2_sync_meta';

function loadState(): AppState {
  try {
    const raw = localStorage.getItem(STATE_KEY) || localStorage.getItem('lexiflow_v2_state');
    if (raw) {
      const parsed = JSON.parse(raw);
      if (parsed && Array.isArray(parsed.cards)) return parsed;
    }
  } catch {}
  return createInitialSeedState();
}

function loadSyncMeta(): SyncMeta {
  try {
    const raw = localStorage.getItem(SYNC_KEY) || localStorage.getItem('lexiflow_v2_sync_meta');
    if (raw) return JSON.parse(raw);
  } catch {}
  return {
    serverUrl: typeof location !== 'undefined' && location.protocol.startsWith('http') ? location.origin : 'http://127.0.0.1:8787',
    username: '',
    token: '',
    cursor: 0,
    deviceId: 'web_' + Math.random().toString(36).slice(2, 8),
    autoSync: true,
    dirtyCardIds: [],
    gistToken: '',
    gistId: '',
    webdavUrl: '',
    webdavUser: '',
    webdavPass: '',
  };
}

export default function App() {
  const [state, setState] = useState<AppState>(loadState);
  const [syncMeta, setSyncMeta] = useState<SyncMeta>(loadSyncMeta);
  const [activeTab, setActiveTab] = useState<TabKey>('study');
  const [activeMediaId, setActiveMediaId] = useState<string | null>(null);
  const [wsConnected, setWsConnected] = useState<boolean>(false);
  const [toasts, setToasts] = useState<{ id: number; msg: string; type: string }[]>([]);
  const syncTimerRef = useRef<number | null>(null);

  const showToast = useCallback((msg: string, type: 'info' | 'success' | 'warn' | 'danger' = 'info') => {
    const id = Date.now() + Math.random();
    setToasts((prev) => [...prev.slice(-3), { id, msg, type }]);
    setTimeout(() => {
      setToasts((prev) => prev.filter((t) => t.id !== id));
    }, 3400);
  }, []);

  useEffect(() => {
    try {
      localStorage.setItem(STATE_KEY, JSON.stringify(state));
    } catch {}
  }, [state]);

  useEffect(() => {
    try {
      localStorage.setItem(SYNC_KEY, JSON.stringify(syncMeta));
    } catch {}
  }, [syncMeta]);

  useEffect(() => {
    document.body.setAttribute('data-theme', state.discipline.theme || 'default');
  }, [state.discipline.theme]);

  const handleSyncNow = useCallback(async () => {
    if (!syncMeta.token) return showToast('请先在「多端云同步」中登录或注册账号', 'warn');
    try {
      const { nextState, nextCursor, acceptedCount } = await runServerBidirectionalSync(state, syncMeta);
      setState(nextState);
      setSyncMeta((m) => ({ ...m, cursor: nextCursor, dirtyCardIds: [] }));
      showToast(`潮汐云同步完成 (${acceptedCount} 条更新，游标 #${nextCursor})`, 'success');
    } catch (e: any) {
      showToast(`同步失败：${e.message}`, 'danger');
    }
  }, [state, syncMeta, showToast]);

  // Auto-sync on startup when logged in
  useEffect(() => {
    if (!syncMeta.token || !syncMeta.autoSync) return;
    runServerBidirectionalSync(state, syncMeta)
      .then(({ nextState, nextCursor }) => {
        setState(nextState);
        setSyncMeta((m) => ({ ...m, cursor: nextCursor, dirtyCardIds: [] }));
      })
      .catch(() => {});
  }, [syncMeta.token]);

  // WebSocket live push notifications across devices
  useEffect(() => {
    if (!syncMeta.token || !syncMeta.serverUrl) {
      setWsConnected(false);
      return;
    }
    const base = resolveServerBase(syncMeta.serverUrl).replace(/^http/, 'ws');
    let ws: WebSocket | null = null;
    try {
      ws = new WebSocket(`${base}/v1/sync/ws?token=${encodeURIComponent(syncMeta.token)}`);
      ws.onopen = () => setWsConnected(true);
      ws.onclose = () => setWsConnected(false);
      ws.onmessage = (ev) => {
        try {
          const msg = JSON.parse(ev.data);
          if (msg.type === 'sync_update' && msg.originDeviceId !== syncMeta.deviceId) {
            runServerBidirectionalSync(state, syncMeta)
              .then(({ nextState, nextCursor }) => {
                setState(nextState);
                setSyncMeta((m) => ({ ...m, cursor: nextCursor }));
                showToast('检测到其他设备更新，已自动实时同步！', 'info');
              })
              .catch(() => {});
          }
        } catch {}
      };
    } catch {
      setWsConnected(false);
    }
    return () => {
      if (ws) ws.close();
    };
  }, [syncMeta.token, syncMeta.serverUrl, syncMeta.deviceId]);

  const scheduleAutoSync = useCallback(
    (nextState: AppState, newDirtyIds: string[] = []) => {
      const mergedDirty = Array.from(new Set([...(syncMeta.dirtyCardIds || []), ...newDirtyIds]));
      if (newDirtyIds.length > 0) {
        setSyncMeta((m) => ({ ...m, dirtyCardIds: mergedDirty }));
      }
      if (!syncMeta.autoSync || !syncMeta.token) return;
      if (syncTimerRef.current) window.clearTimeout(syncTimerRef.current);
      syncTimerRef.current = window.setTimeout(() => {
        runServerBidirectionalSync(nextState, { ...syncMeta, dirtyCardIds: mergedDirty })
          .then(({ nextState: syncedState, nextCursor }) => {
            setState(syncedState);
            setSyncMeta((m) => ({ ...m, cursor: nextCursor, dirtyCardIds: [] }));
          })
          .catch(() => {});
      }, 600);
    },
    [syncMeta]
  );

  const handleRateCard = useCallback(
    (card: VocabCard, rating: 1 | 2 | 3 | 4, mode: StudyMode, elapsedMs: number) => {
      const now = Date.now();
      const desired = state.profile.desiredRetention || 0.9;
      const res = scheduleCardFsrs5(card, rating, now, desired);

      setState((prev) => {
        const nextCards = prev.cards.map((c) =>
          c.id === card.id
            ? {
                ...c,
                fsrsState: res.fsrsState,
                stability: res.stability,
                difficulty: res.difficulty,
                reps: res.reps,
                lapses: res.lapses,
                elapsedDays: res.elapsedDays,
                scheduledDays: res.scheduledDays,
                dueAtMs: res.dueAtMs,
                lastReviewedAtMs: res.lastReviewedAtMs,
                updatedAtMs: now,
                version: (c.version || 1) + 1,
              }
            : c
        );

        const nextDisc = { ...prev.discipline, updatedAtMs: now, version: (prev.discipline.version || 1) + 1 };
        if (rating === 1) {
          nextDisc.consecutiveGood = 0;
          const loss = nextDisc.contract === 'strict' ? 20 : nextDisc.contract === 'standard' ? 10 : 0;
          if (loss > 0) {
            nextDisc.hp = Math.max(0, nextDisc.hp - loss);
            if (nextDisc.hp === 0) {
              nextDisc.penaltyActive = true;
              nextDisc.penaltyDone = 0;
            }
          }
        } else {
          nextDisc.reviewedToday += 1;
          nextDisc.consecutiveGood += 1;
          nextDisc.coins += rating === 4 ? 10 : rating === 3 ? 6 : 3;
          if (nextDisc.consecutiveGood % 3 === 0 && nextDisc.hp < nextDisc.maxHp) {
            nextDisc.hp = Math.min(nextDisc.maxHp, nextDisc.hp + 5);
          }
          if (nextDisc.penaltyActive) {
            nextDisc.penaltyDone += 1;
            if (nextDisc.penaltyDone >= 3) {
              nextDisc.penaltyActive = false;
              nextDisc.hp = Math.max(nextDisc.hp, 50);
            }
          }
        }

        const newLog = {
          id: 'log_' + now + '_' + Math.random().toString(36).slice(2, 6),
          cardId: card.id,
          rating,
          mode,
          elapsedMs,
          stabilityBefore: card.stability,
          stabilityAfter: res.stability,
          difficultyAfter: res.difficulty,
          retrievability: res.retrievabilityBefore,
          reviewedAtMs: now,
        };

        const nextState: AppState = {
          ...prev,
          cards: nextCards,
          reviewLogs: [...prev.reviewLogs.slice(-799), newLog],
          discipline: nextDisc,
        };
        scheduleAutoSync(nextState, [card.id]);
        return nextState;
      });
    },
    [state.profile.desiredRetention, scheduleAutoSync]
  );

  const handleImportCandidates = useCallback(
    (items: WorthyCandidate[], mediaSource?: MediaSource): number => {
      const now = Date.now();
      let addedCount = 0;
      setState((prev) => {
        const existing = new Set(prev.cards.filter((c) => !c.deletedAtMs).map((c) => c.word.toLowerCase()));
        const known = new Set(prev.profile.knownWords.map((w) => w.toLowerCase()));
        const newCards: VocabCard[] = [];

        items.forEach((it, idx) => {
          const w = (it.word || '').trim();
          const low = w.toLowerCase();
          if (!w || existing.has(low) || known.has(low)) return;
          existing.add(low);
          newCards.push({
            id: `c_${now}_${idx}_${Math.random().toString(36).slice(2, 5)}`,
            word: w,
            lemma: it.lemma || low,
            phonetic: it.phonetic || '',
            phoneticUk: it.phoneticUk || '',
            pos: it.pos || '',
            meaning: it.meaning || '（点击查看详情）',
            meaningEn: it.meaningEn || '',
            sentence: it.sentence || '',
            sentenceZh: it.sentenceZh || '',
            etymology: it.etymology || '',
            collocations: it.collocations || [],
            synonyms: it.synonyms || [],
            examTags: it.examTags || [],
            cefrLevel: it.cefrLevel || 'B2',
            deckId: it.sourceType === 'wordbook' ? it.sourceLabel : 'custom',
            sourceType: it.sourceType || 'manual',
            sourceLabel: it.sourceLabel || '智能采集',
            sourceUrl: it.sourceUrl || '',
            timestampSec: it.timestampSec || 0,
            fsrsState: 'new',
            stability: 1.0,
            difficulty: 5.0,
            reps: 0,
            lapses: 0,
            dueAtMs: now - 1000,
            lastReviewedAtMs: now,
            createdAtMs: now,
            updatedAtMs: now,
            version: 1,
          });
        });

        addedCount = newCards.length;
        const nextMedia = mediaSource
          ? [mediaSource, ...prev.mediaSources.filter((m) => m.id !== mediaSource.id)]
          : prev.mediaSources;

        const nextState: AppState = {
          ...prev,
          cards: [...newCards, ...prev.cards],
          mediaSources: nextMedia,
          discipline: {
            ...prev.discipline,
            coins: prev.discipline.coins + addedCount * 2,
            updatedAtMs: now,
          },
        };
        scheduleAutoSync(nextState, newCards.map((c) => c.id));
        return nextState;
      });
      return addedCount;
    },
    [scheduleAutoSync]
  );

  const handleMarkKnownWord = useCallback(
    (word: string) => {
      const low = word.trim().toLowerCase();
      if (!low) return;
      const now = Date.now();
      setState((prev) => {
        const known = Array.from(new Set([...prev.profile.knownWords, low]));
        const markedIds = prev.cards.filter((c) => c.word.toLowerCase() === low).map((c) => c.id);
        const nextCards = prev.cards.map((c) =>
          c.word.toLowerCase() === low ? { ...c, deletedAtMs: now, updatedAtMs: now, version: (c.version || 1) + 1 } : c
        );
        const nextState = {
          ...prev,
          cards: nextCards,
          profile: { ...prev.profile, knownWords: known, updatedAtMs: now },
        };
        scheduleAutoSync(nextState, markedIds);
        return nextState;
      });
      showToast(`已将「${word}」标为已掌握，后续不再推荐`, 'info');
    },
    [scheduleAutoSync, showToast]
  );

  const dueCount = state.cards.filter((c) => !c.deletedAtMs && c.dueAtMs <= Date.now()).length;
  const overdueCount = state.cards.filter((c) => !c.deletedAtMs && c.dueAtMs < Date.now() - 6 * 3600 * 1000).length;
  const tideLevel = Math.round((state.discipline.hp / Math.max(1, state.discipline.maxHp)) * 100);
  const tideLabel = tideLevel >= 75 ? '满潮澎湃' : tideLevel >= 35 ? '平潮稳进' : tideLevel > 0 ? '退潮预警' : '退潮搁浅';

  return (
    <div className="min-h-screen flex flex-col">
      {/* Toasts */}
      <div className="fixed bottom-4 right-4 z-[80] flex flex-col gap-2 max-w-sm pointer-events-none">
        {toasts.map((t) => {
          const border =
            t.type === 'success'
              ? 'border-emerald-500'
              : t.type === 'warn'
              ? 'border-amber-500'
              : t.type === 'danger'
              ? 'border-red-500'
              : 'border-[var(--accent)]';
          return (
            <div
              key={t.id}
              className={`surface-card border-l-4 ${border} rounded-xl px-4 py-2.5 text-xs font-medium shadow-lg fade-in`}
            >
              {t.msg}
            </div>
          );
        })}
      </div>

      {/* Penalty Modal */}
      {state.discipline.penaltyActive && (
        <div className="fixed inset-0 z-[70] bg-black/50 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="surface-card rounded-2xl max-w-md w-full p-6 shadow-2xl">
            <div className="flex items-center gap-3 mb-3">
              <div className="w-10 h-10 rounded-xl bg-[#F5E9D6] text-[#C48A3A] flex items-center justify-center">
                <ShieldAlert className="w-5 h-5" />
              </div>
              <div>
                <h3 className="font-bold text-base">退潮搁浅 · 记忆债务锁定</h3>
                <p className="text-xs text-muted">潮位退至礁石线，完成 3 次涨潮复习即可回升至 50% 半潮位</p>
              </div>
            </div>
            <div className="surface-subtle rounded-xl p-3 flex justify-between text-xs font-bold mb-4">
              <span>涨潮清偿进度</span>
              <span>{state.discipline.penaltyDone} / 3</span>
            </div>
            <button
              onClick={() => setActiveTab('study')}
              className="w-full btn-accent py-2.5 rounded-xl text-xs font-semibold"
            >
              立即进入潮汐复习清偿债务
            </button>
          </div>
        </div>
      )}

      {/* Main Shell */}
      <div className="max-w-7xl w-full mx-auto px-3 sm:px-6 py-3 sm:py-5 flex flex-col gap-4 flex-1">
        {/* Top Header */}
        <header className="surface-card rounded-2xl px-4 py-3 flex flex-wrap items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <img src="/icon-192.png" alt="记汐 TideLoop" className="w-10 h-10 rounded-xl shrink-0 shadow-sm" />
            <div>
              <div className="flex items-center gap-2">
                <h1 className="font-bold text-base sm:text-lg leading-none">记汐 TideLoop</h1>
                <span className="text-[10px] font-semibold px-2 py-0.5 rounded-full badge-accent">
                  {state.profile.cefrLevel} · {state.profile.estimatedVocab}词
                </span>
              </div>
              <p className="text-[11px] text-muted mt-0.5 hidden sm:block">
                北欧极简潮汐记忆工作台 · OCR 截图提词 · YouTube/外刊智能筛选 · FSRS-5 记忆曲线
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2 flex-wrap">
            <div
              className={`rounded-xl px-2.5 py-1.5 flex items-center gap-1.5 text-xs font-semibold tabular-nums border ${
                tideLevel < 35 ? 'bg-[#F5E9D6] border-[#C48A3A]/50 text-[#C48A3A]' : 'surface-subtle border-transparent'
              }`}
              title="潮汐水位（答错或逾期将退潮，连击与达标涨潮）"
            >
              <div className="flex items-end gap-0.5 h-3.5">
                {[25, 50, 75, 95].map((th, i) => (
                  <span
                    key={th}
                    className="w-1 rounded-xs transition-all"
                    style={{
                      height: `${5 + i * 2.5}px`,
                      backgroundColor: tideLevel >= th ? (tideLevel < 35 ? '#C48A3A' : '#7C96A8') : '#DDD0C0',
                    }}
                  />
                ))}
              </div>
              <span>{tideLabel} {tideLevel}%</span>
            </div>
            <div className="surface-subtle rounded-xl px-2.5 py-1.5 flex items-center gap-1.5 text-xs font-semibold tabular-nums" title="连续涨潮天数">
              <Flame className="w-3.5 h-3.5 text-[#C48A3A]" />
              <span>连汐 {state.discipline.streak}天</span>
            </div>
            <div className="surface-subtle rounded-xl px-2.5 py-1.5 flex items-center gap-1.5 text-xs font-semibold tabular-nums" title="潮汐贝币">
              <Coins className="w-3.5 h-3.5 text-[#465B6B]" />
              <span>{state.discipline.coins} 贝币</span>
            </div>
            <button
              onClick={() =>
                setState((p) => ({
                  ...p,
                  discipline: {
                    ...p.discipline,
                    theme: p.discipline.theme === 'dark' ? 'default' : 'dark',
                    updatedAtMs: Date.now(),
                  },
                }))
              }
              className="surface-subtle p-2 rounded-xl hover:opacity-80"
              title="切换暗色/亮色"
            >
              {state.discipline.theme === 'dark' ? <Sun className="w-4 h-4" /> : <Moon className="w-4 h-4" />}
            </button>
          </div>
        </header>

        {/* 6-Tab Navigation */}
        <nav className="surface-card rounded-2xl p-1.5 grid grid-cols-3 sm:grid-cols-6 gap-1">
          {(
            [
              ['study', '沉浸学习', Headphones, dueCount],
              ['capture', '智能采集', ScanLine, 0],
              ['theater', '视听剧场', BookOpen, 0],
              ['assess', '水平评估', Brain, 0],
              ['vault', '词库曲线', Activity, 0],
              ['sync', '多端云同步', Cloud, 0],
            ] as [TabKey, string, any, number][]
          ).map(([key, label, Icon, badge]) => {
            const act = activeTab === key;
            return (
              <button
                key={key}
                onClick={() => setActiveTab(key)}
                className={`flex items-center justify-center gap-1 py-2 px-1.5 rounded-xl text-[11px] sm:text-xs font-semibold transition whitespace-nowrap ${
                  act ? 'btn-accent' : 'text-muted hover:opacity-85'
                }`}
              >
                <Icon className="w-3.5 h-3.5 shrink-0" />
                <span>{label}</span>
                {badge > 0 && (
                  <span className={`text-[10px] px-1.5 py-0.2 rounded-full tabular-nums ${act ? 'bg-white/25' : 'badge-accent'}`}>
                    {badge}
                  </span>
                )}
              </button>
            );
          })}
        </nav>

        {overdueCount > 0 && (
          <div className="rounded-2xl px-4 py-2.5 border border-[#C48A3A]/50 bg-[#F5E9D6] text-[#465B6B] flex flex-wrap items-center justify-between gap-2 text-xs">
            <span>
              <strong className="text-[#C48A3A]">退潮预警：</strong>
              有 <strong>{overdueCount}</strong> 个词条已逾期超过 6 小时，记忆潮位正在回落，完成复习即可涨潮回稳。
            </span>
            {activeTab !== 'study' && (
              <button onClick={() => setActiveTab('study')} className="px-2.5 py-1 rounded-lg bg-[#C48A3A] text-white font-semibold text-[11px]">
                立即涨潮复习
              </button>
            )}
          </div>
        )}

        {/* Tab Views */}
        {activeTab === 'study' && (
          <StudyStudio
            state={state}
            serverUrl={syncMeta.serverUrl}
            onRateCard={handleRateCard}
            onMarkKnown={(c) => handleMarkKnownWord(c.word)}
            onToggleStar={(id) =>
              setState((p) => ({
                ...p,
                cards: p.cards.map((c) => (c.id === id ? { ...c, starred: !c.starred, updatedAtMs: Date.now() } : c)),
              }))
            }
            onReviewAhead={() => {
              const now = Date.now();
              setState((p) => {
                const sorted = [...p.cards].filter((c) => !c.deletedAtMs).sort((a, b) => a.dueAtMs - b.dueAtMs);
                const ids = new Set(sorted.slice(0, 5).map((x) => x.id));
                return {
                  ...p,
                  cards: p.cards.map((c) => (ids.has(c.id) ? { ...c, dueAtMs: now - 1000 } : c)),
                };
              });
              showToast('已拉取 5 个词条提前进入复习队列', 'info');
            }}
            onGoCapture={() => setActiveTab('capture')}
            showToast={showToast}
          />
        )}

        {activeTab === 'capture' && (
          <CaptureHub
            state={state}
            serverUrl={syncMeta.serverUrl}
            onImportCandidates={handleImportCandidates}
            onMarkKnownWord={handleMarkKnownWord}
            onOpenInTheater={(media) => {
              setState((p) => ({
                ...p,
                mediaSources: [media, ...p.mediaSources.filter((m) => m.id !== media.id)],
              }));
              setActiveMediaId(media.id);
              setActiveTab('theater');
            }}
            showToast={showToast}
          />
        )}

        {activeTab === 'theater' && (
          <ImmersiveTheater
            state={state}
            serverUrl={syncMeta.serverUrl}
            activeMediaId={activeMediaId}
            onSelectMedia={setActiveMediaId}
            onImportCandidates={(items) => handleImportCandidates(items)}
            onMarkKnownWord={handleMarkKnownWord}
            showToast={showToast}
          />
        )}

        {activeTab === 'assess' && (
          <AssessmentCenter
            state={state}
            serverUrl={syncMeta.serverUrl}
            onImportCandidates={(items) => handleImportCandidates(items)}
            onSaveAssessment={(res, apply) => {
              const now = Date.now();
              setState((p) => {
                const nextProfile = apply
                  ? {
                      ...p.profile,
                      cefrLevel: res.cefrLevel,
                      abilityTheta: res.theta,
                      estimatedVocab: res.estimatedVocab,
                      updatedAtMs: now,
                    }
                  : p.profile;
                const next = {
                  ...p,
                  profile: nextProfile,
                  assessments: [...p.assessments, res],
                };
                scheduleAutoSync(next);
                return next;
              });
            }}
            onSubscribeDeck={(deckId) => {
              setState((p) => ({
                ...p,
                profile: {
                  ...p.profile,
                  subscribedDecks: Array.from(new Set([...p.profile.subscribedDecks, deckId])),
                  updatedAtMs: Date.now(),
                },
              }));
              setActiveTab('vault');
            }}
            showToast={showToast}
          />
        )}

        {activeTab === 'vault' && (
          <VaultAndAnalytics
            state={state}
            serverUrl={syncMeta.serverUrl}
            onImportCandidates={(items) => handleImportCandidates(items)}
            onDeleteCard={(id) => {
              const now = Date.now();
              setState((p) => {
                const next = {
                  ...p,
                  cards: p.cards.map((c) => (c.id === id ? { ...c, deletedAtMs: now, updatedAtMs: now, version: (c.version || 1) + 1 } : c)),
                };
                scheduleAutoSync(next, [id]);
                return next;
              });
              showToast('已删除词条并同步墓碑记录', 'info');
            }}
            onToggleStar={(id) =>
              setState((p) => ({
                ...p,
                cards: p.cards.map((c) => (c.id === id ? { ...c, starred: !c.starred, updatedAtMs: Date.now() } : c)),
              }))
            }
            showToast={showToast}
          />
        )}

        {activeTab === 'sync' && (
          <CloudSyncCenter
            state={state}
            syncMeta={syncMeta}
            wsConnected={wsConnected}
            onUpdateSyncMeta={(patch) => setSyncMeta((m) => ({ ...m, ...patch }))}
            onSyncNow={handleSyncNow}
            onAuth={async (mode, username, password, srvUrl) => {
              if (!username || !password) return showToast('请填写用户名和密码', 'warn');
              try {
                const res = await apiJson<{ accessToken: string }>(srvUrl, `/v1/auth/${mode}`, {
                  method: 'POST',
                  body: JSON.stringify({ username, password }),
                });
                setSyncMeta((m) => ({
                  ...m,
                  serverUrl: resolveServerBase(srvUrl),
                  username,
                  token: res.accessToken,
                }));
                showToast(mode === 'register' ? '注册并登录成功！' : '登录成功！', 'success');
              } catch (e: any) {
                showToast(`认证失败：${e.message}`, 'danger');
              }
            }}
            onMergeState={(next) => setState(next)}
            onUpdateProfile={(patch) =>
              setState((p) => ({ ...p, profile: { ...p.profile, ...patch, updatedAtMs: Date.now() } }))
            }
            onUpdateDiscipline={(patch) =>
              setState((p) => ({ ...p, discipline: { ...p.discipline, ...patch, updatedAtMs: Date.now() } }))
            }
            onUpdateAiConfig={(cfg: AiConfig) => setState((p) => ({ ...p, aiConfig: cfg }))}
            onBuyShopItem={(item) => {
              setState((p) => {
                const d = { ...p.discipline };
                if (item === 'shield') {
                  if (d.coins < 100) { showToast('积分不足 (需100)', 'warn'); return p; }
                  d.coins -= 100; d.shields += 1;
                  showToast('已兑换 1 张断签保护盾！', 'success');
                } else if (item === 'heal') {
                  if (d.coins < 60) { showToast('积分不足 (需60)', 'warn'); return p; }
                  d.coins -= 60; d.hp = Math.min(d.maxHp, d.hp + 40);
                  showToast('已恢复 +40 HP！', 'success');
                }
                d.updatedAtMs = Date.now();
                return { ...p, discipline: d };
              });
            }}
            showToast={showToast}
          />
        )}
      </div>
    </div>
  );
}
