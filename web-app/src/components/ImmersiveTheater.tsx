import React, { useEffect, useMemo, useState } from 'react';
import {
  BookOpen, Eye, EyeOff, Languages, Play, Plus, Sparkles, Volume2, Youtube, Check, X
} from 'lucide-react';
import { AppState, MediaSource, WorthyCandidate } from '../types';
import { apiJson } from '../lib/api';
import { speakText } from '../lib/audio';

interface Props {
  state: AppState;
  serverUrl: string;
  activeMediaId: string | null;
  onSelectMedia: (id: string) => void;
  onImportCandidates: (items: WorthyCandidate[]) => number;
  onMarkKnownWord: (word: string) => void;
  showToast: (msg: string, type?: 'info' | 'success' | 'warn' | 'danger') => void;
}

function extractYtId(url?: string): string | null {
  if (!url) return null;
  const m = url.match(/(?:v=|\/v\/|youtu\.be\/|\/shorts\/|\/embed\/)([A-Za-z0-9_-]{11})/);
  return m ? m[1] : null;
}

export const ImmersiveTheater: React.FC<Props> = ({
  state,
  serverUrl,
  activeMediaId,
  onSelectMedia,
  onImportCandidates,
  onMarkKnownWord,
  showToast,
}) => {
  const [builtinList, setBuiltinList] = useState<MediaSource[]>([]);
  const [displayMode, setDisplayMode] = useState<'bilingual' | 'en' | 'mask'>('bilingual');
  const [revealedSegs, setRevealedSegs] = useState<Record<number, boolean>>({});
  const [ytStartSec, setYtStartSec] = useState<number>(0);
  const [loopSegIdx, setLoopSegIdx] = useState<number | null>(null);
  const [isPlayingAll, setIsPlayingAll] = useState<boolean>(false);

  // Word Click Popover
  const [popover, setPopover] = useState<{
    word: string;
    sentence: string;
    timestampSec: number;
    loading: boolean;
    info: any;
  } | null>(null);

  const [extractedList, setExtractedList] = useState<WorthyCandidate[]>([]);
  const [extracting, setExtracting] = useState<boolean>(false);

  useEffect(() => {
    apiJson<{ items: MediaSource[] }>(serverUrl, '/v1/media/builtin')
      .then((res) => {
        if (res.items?.length) setBuiltinList(res.items);
      })
      .catch(() => {});
  }, [serverUrl]);

  const allMedia = useMemo(() => {
    const map = new Map<string, MediaSource>();
    for (const m of state.mediaSources.filter((x) => !x.deletedAtMs)) map.set(m.id, m);
    for (const b of builtinList) if (!map.has(b.id)) map.set(b.id, b);
    return Array.from(map.values());
  }, [state.mediaSources, builtinList]);

  const currentMedia = allMedia.find((m) => m.id === activeMediaId) || allMedia[0] || null;
  const ytId = extractYtId(currentMedia?.sourceUrl);
  const vaultWordSet = useMemo(
    () => new Set(state.cards.filter((c) => !c.deletedAtMs).map((c) => c.word.toLowerCase())),
    [state.cards]
  );

  useEffect(() => {
    setExtractedList(currentMedia?.worthyWords || []);
    setRevealedSegs({});
    setPopover(null);
    setLoopSegIdx(null);
    setIsPlayingAll(false);
  }, [currentMedia?.id]);

  useEffect(() => {
    if (loopSegIdx === null || !currentMedia?.segments[loopSegIdx]) return;
    const text = currentMedia.segments[loopSegIdx].en;
    speakText(text, 'en-US', 1, serverUrl);
    const id = window.setInterval(() => {
      speakText(text, 'en-US', 1, serverUrl);
    }, Math.max(3200, Math.min(9000, text.length * 75)));
    return () => window.clearInterval(id);
  }, [loopSegIdx, currentMedia, serverUrl]);

  const handleWordClick = async (rawToken: string, sentence: string, startSec: number) => {
    const clean = rawToken.replace(/^[^a-zA-Z]+|[^a-zA-Z'-]+$/g, '').toLowerCase();
    if (clean.length < 2) return;
    speakText(clean, 'en-US', 1, serverUrl);
    setPopover({ word: clean, sentence, timestampSec: startSec, loading: true, info: null });
    try {
      const info = await apiJson<any>(serverUrl, `/v1/dictionary/lookup?word=${encodeURIComponent(clean)}`);
      setPopover((prev) => (prev && prev.word === clean ? { ...prev, loading: false, info } : prev));
    } catch {
      setPopover((prev) =>
        prev && prev.word === clean
          ? { ...prev, loading: false, info: { word: clean, meaning: '离线状态，点击可直接收录原句', cefrLevel: 'B2' } }
          : prev
      );
    }
  };

  const extractFromCurrent = async () => {
    if (!currentMedia) return;
    setExtracting(true);
    try {
      const res = await apiJson<{ candidates: WorthyCandidate[] }>(serverUrl, '/v1/capture/extract', {
        method: 'POST',
        body: JSON.stringify({
          title: currentMedia.title,
          rawText: currentMedia.segments.map((s) => s.en).join(' '),
          sourceType: currentMedia.sourceType,
          userCefr: state.profile.cefrLevel,
          targetExam: state.profile.targetExam,
          knownWords: state.profile.knownWords,
          existingWords: Array.from(vaultWordSet),
          filterMode: 'i1',
        }),
      });
      setExtractedList(res.candidates || []);
      showToast(`已提取 ${(res.candidates || []).length} 个适合 ${state.profile.cefrLevel} 的重点词汇`, 'success');
    } catch (e: any) {
      showToast(`提取失败：${e.message}`, 'warn');
    } finally {
      setExtracting(false);
    }
  };

  return (
    <div className="grid grid-cols-1 md:grid-cols-12 gap-4 fade-in">
      {/* Left Sidebar: Media Library */}
      <aside className="md:col-span-4 lg:col-span-3 surface-card rounded-2xl p-4 flex flex-col gap-3">
        <h3 className="font-bold text-sm flex items-center gap-2">
          <BookOpen className="w-4 h-4 text-[var(--accent)]" /> 视听精读素材库 ({allMedia.length})
        </h3>
        <div className="flex flex-col gap-2 max-h-[540px] overflow-y-auto pr-1">
          {allMedia.map((m) => {
            const act = currentMedia?.id === m.id;
            return (
              <button
                key={m.id}
                onClick={() => onSelectMedia(m.id)}
                className={`text-left rounded-xl p-3 transition border ${
                  act ? 'border-[var(--accent)] bg-[var(--accent-soft)]' : 'surface-subtle border-transparent hover:opacity-90'
                }`}
              >
                <div className="flex items-center justify-between gap-2 text-[10px] mb-1">
                  <span className="badge-accent px-1.5 py-0.5 rounded font-semibold uppercase">{m.sourceType}</span>
                  {m.cefrAvg && <span className="text-muted font-mono">{m.cefrAvg}</span>}
                </div>
                <div className="text-xs font-semibold line-clamp-2">{m.title}</div>
              </button>
            );
          })}
        </div>
      </aside>

      {/* Main Theater Stage */}
      <main className="md:col-span-8 lg:col-span-9 flex flex-col gap-4">
        {!currentMedia ? (
          <div className="surface-card rounded-2xl p-10 text-center text-xs text-muted">暂无精读素材，请从「智能采集」导入视频或文章。</div>
        ) : (
          <>
            {/* Player / Controls Card */}
            <div className="surface-card rounded-2xl p-4 sm:p-5 flex flex-col gap-3">
              <div className="flex flex-wrap items-center justify-between gap-3">
                <div>
                  <h2 className="font-bold text-base sm:text-lg">{currentMedia.title}</h2>
                  <p className="text-xs text-muted mt-0.5">点击任意英文单词即可查词并带原句收录到 FSRS-5 记忆曲线</p>
                </div>
                <div className="flex flex-wrap items-center gap-1.5">
                  {(
                    [
                      ['en', '纯英沉浸'],
                      ['bilingual', '双语对照'],
                      ['mask', '译文遮罩'],
                    ] as ['en' | 'bilingual' | 'mask', string][]
                  ).map(([m, label]) => (
                    <button
                      key={m}
                      onClick={() => setDisplayMode(m)}
                      className={`px-2.5 py-1.5 rounded-lg text-[11px] font-semibold ${
                        displayMode === m ? 'btn-accent' : 'surface-subtle text-muted'
                      }`}
                    >
                      {label}
                    </button>
                  ))}
                  <button
                    onClick={() => {
                      const next = !isPlayingAll;
                      setIsPlayingAll(next);
                      setLoopSegIdx(null);
                      if (next) {
                        const combined = currentMedia.segments.map((s) => s.en).join(' ').slice(0, 420);
                        speakText(combined, 'en-US', 1, serverUrl);
                      }
                    }}
                    className={`px-3 py-1.5 rounded-lg text-[11px] font-semibold inline-flex items-center gap-1 ${
                      isPlayingAll ? 'btn-accent' : 'surface-subtle text-muted'
                    }`}
                  >
                    <Play className="w-3.5 h-3.5" /> 全文连播
                  </button>
                  <button
                    onClick={extractFromCurrent}
                    disabled={extracting}
                    className="btn-accent px-3 py-1.5 rounded-lg text-[11px] font-semibold inline-flex items-center gap-1"
                  >
                    <Sparkles className="w-3.5 h-3.5" /> {extracting ? '分析中...' : '智能提词'}
                  </button>
                </div>
              </div>

              {ytId && (
                <div className="aspect-video w-full rounded-xl overflow-hidden bg-black">
                  <iframe
                    src={`https://www.youtube.com/embed/${ytId}?start=${Math.floor(ytStartSec)}&autoplay=${ytStartSec > 0 ? 1 : 0}`}
                    title={currentMedia.title}
                    className="w-full h-full border-0"
                    allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture"
                    allowFullScreen
                  />
                </div>
              )}
            </div>

            {/* Interactive Word Popover */}
            {popover && (
              <div className="surface-card rounded-2xl p-4 border-2 border-[var(--accent)] flex flex-wrap items-center justify-between gap-3 fade-in">
                <div className="flex-1 min-w-[200px]">
                  <div className="flex items-center gap-2">
                    <span className="font-bold text-base">{popover.word}</span>
                    {popover.info?.phonetic && (
                      <span className="text-xs font-mono text-muted">{popover.info.phonetic}</span>
                    )}
                    {popover.info?.cefrLevel && (
                      <span className="text-[10px] px-1.5 py-0.5 rounded badge-accent">{popover.info.cefrLevel}</span>
                    )}
                    <button
                      onClick={() => speakText(popover.word, 'en-US', 1, serverUrl)}
                      className="p-1 rounded surface-subtle"
                    >
                      <Volume2 className="w-3.5 h-3.5" />
                    </button>
                  </div>
                  <div className="text-xs font-medium mt-1">
                    {popover.loading ? '正在查询权威释义...' : popover.info?.meaning || '暂无释义'}
                  </div>
                </div>
                <div className="flex items-center gap-2">
                  <button
                    onClick={() => {
                      const n = onImportCandidates([
                        {
                          word: popover.info?.word || popover.word,
                          phonetic: popover.info?.phonetic || '',
                          meaning: popover.info?.meaning || '剧场点词收录',
                          sentence: popover.sentence,
                          sentenceZh: popover.info?.sentenceZh || '',
                          cefrLevel: popover.info?.cefrLevel || 'B2',
                          worthinessScore: 90,
                          zoneTag: 'golden_i1',
                          sourceType: currentMedia.sourceType,
                          sourceLabel: currentMedia.title,
                          sourceUrl: currentMedia.sourceUrl,
                          timestampSec: popover.timestampSec,
                          selected: true,
                        },
                      ]);
                      showToast(n > 0 ? `已带原句收录「${popover.word}」` : `「${popover.word}」已在词库中`, n > 0 ? 'success' : 'info');
                    }}
                    className="btn-accent px-3 py-1.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1"
                  >
                    <Plus className="w-3.5 h-3.5" /> 加入记忆曲线
                  </button>
                  <button
                    onClick={() => {
                      onMarkKnownWord(popover.word);
                      setPopover(null);
                    }}
                    className="surface-subtle px-2.5 py-1.5 rounded-xl text-xs text-muted"
                  >
                    已掌握
                  </button>
                  <button onClick={() => setPopover(null)} className="p-1.5 text-muted hover:text-red-500">
                    <X className="w-4 h-4" />
                  </button>
                </div>
              </div>
            )}

            {/* Segments Transcript */}
            <div className="surface-card rounded-2xl p-4 sm:p-5 flex flex-col gap-2.5">
              {currentMedia.segments.map((seg, idx) => {
                const tokens = seg.en.split(/(\s+)/);
                const showZh = displayMode === 'bilingual' || (displayMode === 'mask' && revealedSegs[idx]);
                return (
                  <div
                    key={idx}
                    className="surface-subtle rounded-xl p-3.5 flex flex-col gap-1.5 hover:border-[var(--accent)]/50 transition"
                  >
                    <div className="flex items-start justify-between gap-3">
                      <p className="text-sm sm:text-base leading-relaxed flex-1">
                        {tokens.map((tok, tIdx) => {
                          if (!tok.trim()) return <span key={tIdx}>{tok}</span>;
                          const clean = tok.replace(/^[^a-zA-Z]+|[^a-zA-Z'-]+$/g, '').toLowerCase();
                          const inVault = vaultWordSet.has(clean);
                          const isWorthy = extractedList.some((w) => w.word.toLowerCase() === clean);
                          return (
                            <span
                              key={tIdx}
                              onClick={() => handleWordClick(tok, seg.en, seg.start)}
                              className={`cursor-pointer rounded px-0.5 transition hover:bg-[var(--accent)]/20 ${
                                inVault
                                  ? 'underline decoration-[var(--accent)] decoration-2 underline-offset-4 font-semibold'
                                  : isWorthy
                                  ? 'highlight-word'
                                  : ''
                              }`}
                            >
                              {tok}
                            </span>
                          );
                        })}
                      </p>
                      <div className="flex items-center gap-1 shrink-0">
                        {ytId && (
                          <button
                            onClick={() => setYtStartSec(seg.start)}
                            className="p-1.5 rounded-lg surface-card text-[10px] font-mono text-[var(--accent)]"
                            title="跳转到视频此句位置"
                          >
                            {Math.floor(seg.start / 60)}:{String(Math.floor(seg.start % 60)).padStart(2, '0')}
                          </button>
                        )}
                        <button
                          onClick={() => speakText(seg.en, 'en-US', 1, serverUrl)}
                          className="p-1.5 rounded-lg surface-card hover:opacity-80"
                          title="朗读本句"
                        >
                          <Volume2 className="w-3.5 h-3.5" />
                        </button>
                        <button
                          onClick={() => {
                            setIsPlayingAll(false);
                            setLoopSegIdx((prev) => (prev === idx ? null : idx));
                          }}
                          className={`px-2 py-1 rounded-lg text-[10px] font-semibold ${
                            loopSegIdx === idx ? 'btn-accent' : 'surface-card text-muted'
                          }`}
                          title="单句循环精听"
                        >
                          {loopSegIdx === idx ? '循环中' : '单句循环'}
                        </button>
                      </div>
                    </div>

                    {seg.zh && (
                      displayMode === 'mask' && !revealedSegs[idx] ? (
                        <button
                          onClick={() => setRevealedSegs((p) => ({ ...p, [idx]: true }))}
                          className="self-start text-[11px] text-[var(--accent)] font-medium"
                        >
                          点击显影中文翻译
                        </button>
                      ) : showZh ? (
                        <p className="text-xs text-muted">{seg.zh}</p>
                      ) : null
                    )}
                  </div>
                );
              })}
            </div>

            {/* Extracted Worthy Words Summary */}
            {extractedList.length > 0 && (
              <div className="surface-card rounded-2xl p-4 sm:p-5 flex flex-col gap-3">
                <div className="flex items-center justify-between">
                  <h3 className="font-bold text-sm">本篇智能提取词汇 ({extractedList.length})</h3>
                  <button
                    onClick={() => {
                      const n = onImportCandidates(extractedList);
                      showToast(n > 0 ? `已批量收录 ${n} 个词汇` : '均已在词库中', n > 0 ? 'success' : 'info');
                    }}
                    className="btn-accent px-3 py-1.5 rounded-xl text-xs font-semibold"
                  >
                    一键全部加入记忆曲线
                  </button>
                </div>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
                  {extractedList.slice(0, 10).map((w) => (
                    <div key={w.word} className="surface-subtle rounded-xl p-2.5 flex items-center justify-between gap-2 text-xs">
                      <div className="min-w-0">
                        <span className="font-bold">{w.word}</span>{' '}
                        <span className="text-[10px] badge-accent px-1.5 py-0.5 rounded">{w.cefrLevel}</span>
                        <div className="text-muted truncate mt-0.5">{w.meaning}</div>
                      </div>
                      <button
                        onClick={() => {
                          const n = onImportCandidates([w]);
                          showToast(n > 0 ? `已收录「${w.word}」` : '已在词库中', n > 0 ? 'success' : 'info');
                        }}
                        className="surface-card p-1.5 rounded-lg shrink-0"
                      >
                        <Plus className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  ))}
                </div>
              </div>
            )}
          </>
        )}
      </main>
    </div>
  );
};
