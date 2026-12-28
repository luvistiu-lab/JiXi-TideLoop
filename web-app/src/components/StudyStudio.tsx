import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  Volume2, Play, Sparkles, Maximize2, Minimize2, Headphones,
  CheckCircle2, BookOpen, Mic, Square, Timer, Eye, EyeOff, Star,
  SkipForward, Keyboard, Wand2, Award
} from 'lucide-react';
import { AppState, StudyMode, VocabCard } from '../types';
import { calcCardRetention, formatInterval, scheduleCardFsrs5 } from '../lib/fsrs';
import { AmbientKind, setAmbientSoundscape, speakText } from '../lib/audio';
import { apiJson } from '../lib/api';

interface Props {
  state: AppState;
  serverUrl: string;
  onRateCard: (card: VocabCard, rating: 1 | 2 | 3 | 4, mode: StudyMode, elapsedMs: number) => void;
  onMarkKnown: (card: VocabCard) => void;
  onToggleStar: (cardId: string) => void;
  onReviewAhead: () => void;
  onGoCapture: () => void;
  showToast: (msg: string, type?: 'info' | 'success' | 'warn' | 'danger') => void;
}

export const StudyStudio: React.FC<Props> = ({
  state,
  serverUrl,
  onRateCard,
  onMarkKnown,
  onToggleStar,
  onReviewAhead,
  onGoCapture,
  showToast,
}) => {
  const [mode, setMode] = useState<StudyMode>('card');
  const [accent, setAccent] = useState<'en-US' | 'en-GB'>('en-US');
  const [rate, setRate] = useState<number>(1.0);
  const [enOnly, setEnOnly] = useState<boolean>(false);
  const [peekZh, setPeekZh] = useState<boolean>(false);
  const [flipped, setFlipped] = useState<boolean>(false);
  const [spellInput, setSpellInput] = useState<string>('');
  const [spellFeedback, setSpellFeedback] = useState<'correct' | 'wrong' | null>(null);
  const [fullscreen, setFullscreen] = useState<boolean>(false);
  const [ambient, setAmbient] = useState<AmbientKind>('off');
  const [pomodoroSec, setPomodoroSec] = useState<number>(25 * 60);
  const [pomodoroRunning, setPomodoroRunning] = useState<boolean>(false);

  // 3-step new word learning stage (0: Context Preview, 1: MCQ Check, 2: Ready to Rate)
  const [newStep, setNewStep] = useState<number>(0);
  const [mcqChoice, setMcqChoice] = useState<number | null>(null);

  // Shadowing recording & SpeechRecognition
  const [isRecording, setIsRecording] = useState<boolean>(false);
  const [recordedUrl, setRecordedUrl] = useState<string>('');
  const [speechTranscript, setSpeechTranscript] = useState<string>('');
  const mediaRecRef = useRef<MediaRecorder | null>(null);

  // Story Weaver
  const [storyText, setStoryText] = useState<string>('');
  const [storyLoading, setStoryLoading] = useState<boolean>(false);

  const cardStartRef = useRef<number>(Date.now());

  const now = Date.now();
  const dueCards = useMemo(() => {
    return state.cards
      .filter((c) => !c.deletedAtMs && c.dueAtMs <= now)
      .sort((a, b) => a.dueAtMs - b.dueAtMs);
  }, [state.cards, now]);

  const currentCard = dueCards[0] || null;
  const isNewCard = currentCard ? currentCard.reps === 0 || currentCard.fsrsState === 'new' : false;

  useEffect(() => {
    setFlipped(false);
    setSpellInput('');
    setSpellFeedback(null);
    setPeekZh(false);
    setNewStep(0);
    setMcqChoice(null);
    setSpeechTranscript('');
    cardStartRef.current = Date.now();
  }, [currentCard?.id, mode]);

  useEffect(() => {
    if (!pomodoroRunning) return;
    const t = setInterval(() => {
      setPomodoroSec((s) => {
        if (s <= 1) {
          setPomodoroRunning(false);
          showToast('专注番茄钟完成！休息 5 分钟吧', 'success');
          return 25 * 60;
        }
        return s - 1;
      });
    }, 1000);
    return () => clearInterval(t);
  }, [pomodoroRunning, showToast]);

  // Keyboard shortcuts
  useEffect(() => {
    const handler = (e: KeyboardEvent) => {
      const tag = (e.target as HTMLElement)?.tagName?.toLowerCase();
      if (tag === 'input' || tag === 'textarea' || tag === 'select') return;
      if (e.key === 'Escape' && fullscreen) setFullscreen(false);
      else if (e.key.toLowerCase() === 'f') setFullscreen((v) => !v);
      else if (e.key.toLowerCase() === 'e') setEnOnly((v) => !v);
      else if (e.key.toLowerCase() === 'r' && currentCard) {
        speakText(currentCard.sentence || currentCard.word, accent, rate, serverUrl);
      } else if (e.code === 'Space' && currentCard) {
        e.preventDefault();
        if (!flipped) setFlipped(true);
      } else if (flipped && currentCard && ['1', '2', '3', '4'].includes(e.key)) {
        const grade = parseInt(e.key, 10) as 1 | 2 | 3 | 4;
        onRateCard(currentCard, grade, mode, Date.now() - cardStartRef.current);
      }
    };
    window.addEventListener('keydown', handler);
    return () => window.removeEventListener('keydown', handler);
  }, [fullscreen, currentCard, flipped, accent, rate, serverUrl, mode, onRateCard]);

  const cycleAmbient = () => {
    const order: AmbientKind[] = ['off', 'brown', 'rain', 'ocean'];
    const next = order[(order.indexOf(ambient) + 1) % order.length];
    setAmbient(next);
    setAmbientSoundscape(next);
  };

  const ambientLabel = { off: '白噪音: 关', brown: '褐噪专注', rain: '细雨白噪', ocean: '深海律动' }[ambient];

  const previews = useMemo(() => {
    if (!currentCard) return null;
    const ret = state.profile.desiredRetention || 0.9;
    return {
      1: formatInterval(scheduleCardFsrs5(currentCard, 1, Date.now(), ret).scheduledDays),
      2: formatInterval(scheduleCardFsrs5(currentCard, 2, Date.now(), ret).scheduledDays),
      3: formatInterval(scheduleCardFsrs5(currentCard, 3, Date.now(), ret).scheduledDays),
      4: formatInterval(scheduleCardFsrs5(currentCard, 4, Date.now(), ret).scheduledDays),
    };
  }, [currentCard, state.profile.desiredRetention]);

  // MCQ options for 3-step new word learning
  const mcqOptions = useMemo(() => {
    if (!currentCard) return [];
    const distractors = state.cards
      .filter((c) => c.id !== currentCard.id && c.meaning)
      .slice(0, 3)
      .map((c) => c.meaning);
    while (distractors.length < 3) {
      distractors.push(['暂时性的', '客观分析的', '显著增强的'][distractors.length]);
    }
    const all = [
      { text: currentCard.meaning, correct: true },
      ...distractors.map((d) => ({ text: d, correct: false })),
    ];
    // Deterministic shuffle by word char code
    const shift = currentCard.word.charCodeAt(0) % all.length;
    return [...all.slice(shift), ...all.slice(0, shift)];
  }, [currentCard, state.cards]);

  const renderHighlightedSentence = (sentence: string, word: string, mask = false) => {
    if (!sentence) return <span className="text-muted italic">暂无例句</span>;
    const escaped = word.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
    const regex = new RegExp(`(${escaped}\\w*)`, 'gi');
    const parts = sentence.split(regex);
    return parts.map((part, i) => {
      if (i % 2 === 1) {
        if (mask) {
          return (
            <span key={i} className="highlight-word tracking-widest font-mono">
              {part[0]}
              {'_'.repeat(Math.max(2, part.length - 1))}
            </span>
          );
        }
        return (
          <span key={i} className="highlight-word">
            {part}
          </span>
        );
      }
      return <span key={i}>{part}</span>;
    });
  };

  const handleSpellSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (!currentCard) return;
    const clean = spellInput.trim().toLowerCase();
    const ok = clean === currentCard.word.toLowerCase();
    setSpellFeedback(ok ? 'correct' : 'wrong');
    setFlipped(true);
    speakText(currentCard.word, accent, rate, serverUrl);
  };

  const startShadowing = async () => {
    if (!currentCard) return;
    setSpeechTranscript('');
    // Start browser SpeechRecognition if available
    const SR = (window as unknown as { SpeechRecognition?: any; webkitSpeechRecognition?: any }).SpeechRecognition
      || (window as unknown as { webkitSpeechRecognition?: any }).webkitSpeechRecognition;
    if (SR) {
      try {
        const rec = new SR();
        rec.lang = accent;
        rec.interimResults = false;
        rec.onresult = (ev: any) => {
          const txt = ev.results?.[0]?.[0]?.transcript || '';
          setSpeechTranscript(txt);
        };
        rec.start();
      } catch {}
    }

    try {
      const stream = await navigator.mediaDevices.getUserMedia({ audio: true });
      const mr = new MediaRecorder(stream);
      const chunks: BlobPart[] = [];
      mr.ondataavailable = (ev) => chunks.push(ev.data);
      mr.onstop = () => {
        const blob = new Blob(chunks, { type: 'audio/webm' });
        setRecordedUrl(URL.createObjectURL(blob));
        stream.getTracks().forEach((t) => t.stop());
      };
      mediaRecRef.current = mr;
      mr.start();
      setIsRecording(true);
    } catch {
      showToast('未检测到麦克风权限，已仅启用发音对比模式', 'warn');
    }
  };

  const stopShadowing = () => {
    if (mediaRecRef.current && mediaRecRef.current.state !== 'inactive') {
      mediaRecRef.current.stop();
    }
    setIsRecording(false);
  };

  const generateStory = async () => {
    const batch = dueCards.slice(0, 6);
    if (!batch.length) return;
    setStoryLoading(true);
    const wordsStr = batch.map((c) => c.word).join(', ');
    if (state.aiConfig.baseUrl && state.aiConfig.apiKey) {
      try {
        const res = await apiJson<{ content: string }>(serverUrl, '/v1/ai/chat', {
          method: 'POST',
          body: JSON.stringify({
            byok: state.aiConfig,
            messages: [
              {
                role: 'user',
                content: `Write a vivid, cohesive 110-word English micro-story naturally weaving these vocabulary words in bold (**word**): ${wordsStr}. Then provide a concise Chinese translation below.`,
              },
            ],
          }),
        });
        setStoryText(res.content);
        setStoryLoading(false);
        return;
      } catch {
        showToast('AI 接口不可用，已切换本地语境串联模式', 'info');
      }
    }
    // Rich offline contextual story weaver
    const lines = batch.map(
      (c, i) => `${i + 1}. **${c.word}** (${c.meaning}): ${c.sentence || `Remember to use "${c.word}" actively today.`}`
    );
    setStoryText(
      `【语境记忆串讲 · 今日核心 ${batch.length} 词】\n\n` +
        lines.join('\n\n') +
        `\n\n提示：配置「云端同步与设置」中的 AI 密钥后，可将以上词汇一键编织成连贯英文短篇故事。`
    );
    setStoryLoading(false);
  };

  const goalPct = Math.min(
    100,
    Math.round((state.discipline.reviewedToday / Math.max(1, state.discipline.dailyGoal)) * 100)
  );
  const mm = String(Math.floor(pomodoroSec / 60)).padStart(2, '0');
  const ss = String(pomodoroSec % 60).padStart(2, '0');

  return (
    <div className={fullscreen ? 'fixed inset-0 z-50 bg-[var(--bg-page)] overflow-y-auto p-4 sm:p-6' : 'flex flex-col gap-4 fade-in'}>
      {/* Top Immersive Toolbar */}
      <div className="surface-card rounded-2xl p-3 sm:p-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex flex-wrap items-center gap-1.5">
          {(
            [
              ['card', '语境闪卡'],
              ['cloze', '原句完形'],
              ['dictation', '盲听听写'],
              ['shadowing', '跟读评测'],
              ['story', '短文串联'],
            ] as [StudyMode, string][]
          ).map(([k, label]) => (
            <button
              key={k}
              onClick={() => setMode(k)}
              className={`px-3 py-1.5 rounded-xl text-xs font-semibold ${
                mode === k ? 'btn-accent' : 'surface-subtle text-muted hover:opacity-85'
              }`}
            >
              {label}
            </button>
          ))}
        </div>

        <div className="flex flex-wrap items-center gap-2">
          <button
            onClick={() => setEnOnly((v) => !v)}
            className={`px-2.5 py-1.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 ${
              enOnly ? 'btn-accent' : 'surface-subtle text-muted'
            }`}
            title="全英沉浸模式：隐藏中文释义直到点击显影 (快捷键 E)"
          >
            {enOnly ? <EyeOff className="w-3.5 h-3.5" /> : <Eye className="w-3.5 h-3.5" />}
            <span>{enOnly ? '全英沉浸: 开' : '全英沉浸'}</span>
          </button>

          <select
            value={accent}
            onChange={(e) => setAccent(e.target.value as 'en-US' | 'en-GB')}
            className="surface-subtle rounded-xl px-2.5 py-1.5 text-xs font-medium outline-none"
          >
            <option value="en-US">美音 Neural</option>
            <option value="en-GB">英音 Neural</option>
          </select>

          <select
            value={rate}
            onChange={(e) => setRate(parseFloat(e.target.value))}
            className="surface-subtle rounded-xl px-2 py-1.5 text-xs font-medium outline-none"
          >
            <option value={0.85}>0.85x</option>
            <option value={1.0}>1.0x</option>
            <option value={1.2}>1.2x</option>
          </select>

          <button
            onClick={cycleAmbient}
            className={`px-2.5 py-1.5 rounded-xl text-xs font-medium inline-flex items-center gap-1.5 ${
              ambient !== 'off' ? 'badge-accent' : 'surface-subtle text-muted'
            }`}
          >
            <Headphones className="w-3.5 h-3.5" />
            <span>{ambientLabel}</span>
          </button>

          <button
            onClick={() => setPomodoroRunning((v) => !v)}
            className={`px-2.5 py-1.5 rounded-xl text-xs font-mono font-semibold inline-flex items-center gap-1.5 ${
              pomodoroRunning ? 'badge-accent' : 'surface-subtle text-muted'
            }`}
            title="点击开始/暂停 25 分钟番茄专注"
          >
            <Timer className="w-3.5 h-3.5" />
            <span>{mm}:{ss}</span>
          </button>

          <button
            onClick={() => setFullscreen((v) => !v)}
            className="surface-subtle p-1.5 rounded-xl hover:opacity-80"
            title="全屏禅意模式 (快捷键 F)"
          >
            {fullscreen ? <Minimize2 className="w-4 h-4" /> : <Maximize2 className="w-4 h-4" />}
          </button>
        </div>
      </div>

      {/* Daily Progress Bar removed on desktop because it lives inside the left Archway Tide card */}
      <div className="lg:hidden surface-card rounded-2xl px-4 py-2.5 flex items-center gap-3">
        <div className="text-[11px] font-semibold whitespace-nowrap">
          今日目标 <span className="tabular-nums text-[var(--accent)]">{state.discipline.reviewedToday} / {state.discipline.dailyGoal}</span>
        </div>
        <div className="flex-1 h-1.5 rounded-full bg-[var(--bg-subtle)] overflow-hidden">
          <div
            className="h-full rounded-full transition-all duration-300"
            style={{ width: `${goalPct}%`, backgroundColor: 'var(--accent)' }}
          />
        </div>
        <div className="text-[11px] text-muted tabular-nums whitespace-nowrap">
          待复习 <strong className="text-[var(--text-primary)]">{dueCards.length}</strong>
        </div>
      </div>

      {/* Story Mode */}
      {mode === 'story' ? (
        <div className="surface-card rounded-2xl p-6 flex flex-col gap-4 max-w-3xl w-full mx-auto">
          <div className="flex items-center justify-between flex-wrap gap-3">
            <div>
              <h3 className="font-bold text-base flex items-center gap-2">
                <Wand2 className="w-4 h-4 text-[var(--accent)]" /> 短文语境串联记忆
              </h3>
              <p className="text-xs text-muted mt-0.5">将当前待复习队列中的前 6 个词汇串成连贯语境，打破孤立背诵</p>
            </div>
            <button
              onClick={generateStory}
              disabled={storyLoading || dueCards.length === 0}
              className="btn-accent px-4 py-2 rounded-xl text-xs font-semibold"
            >
              {storyLoading ? '正在生成串联...' : '生成/刷新串联短文'}
            </button>
          </div>
          {storyText ? (
            <div className="surface-subtle rounded-2xl p-5 text-sm leading-relaxed whitespace-pre-wrap">
              {storyText}
            </div>
          ) : (
            <div className="surface-subtle rounded-2xl p-8 text-center text-xs text-muted">
              点击右上角按钮，立即将队列中的生词串联为沉浸语境短文。
            </div>
          )}
        </div>
      ) : !currentCard ? (
        /* Empty Queue */
        <div className="surface-card rounded-2xl p-10 text-center flex flex-col items-center gap-3 max-w-2xl w-full mx-auto">
          <div className="w-14 h-14 rounded-2xl badge-accent flex items-center justify-center">
            <CheckCircle2 className="w-7 h-7" />
          </div>
          <h2 className="text-xl font-bold">当前 FSRS-5 记忆队列已全部清空！</h2>
          <p className="text-xs sm:text-sm text-muted max-w-md">
            所有到期词条均已完成记忆巩固。你可以前往「智能采集」通过截图 OCR 或 YouTube 抓取新词，或提前复习词库中的词汇。
          </p>
          <div className="flex flex-wrap items-center justify-center gap-2.5 mt-2">
            <button onClick={onGoCapture} className="btn-accent px-4 py-2.5 rounded-xl text-xs font-semibold">
              去采集 OCR / 视频新词
            </button>
            <button onClick={onReviewAhead} className="surface-subtle px-4 py-2.5 rounded-xl text-xs font-semibold">
              提前复习 5 个词
            </button>
          </div>
        </div>
      ) : (
        /* Active Study Card */
        <div key={`${currentCard.id}_${mode}`} className="card-enter surface-card rounded-3xl overflow-hidden max-w-[780px] w-full mx-auto flex flex-col">
          <div className="card-crest w-full" />
          <div className="p-6 sm:p-9 flex flex-col gap-5">
          {/* Card Header Meta */}
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <div className="flex items-center gap-2">
              <span className="badge-accent px-2.5 py-1 rounded-lg font-semibold">
                {currentCard.cefrLevel || 'B2'}
              </span>
              <span className="surface-subtle px-2.5 py-1 rounded-lg text-muted">
                {currentCard.sourceLabel || currentCard.sourceType}
              </span>
              {isNewCard && (
                <span className="px-2.5 py-1 rounded-lg bg-emerald-500/15 text-emerald-600 font-semibold">
                  新词 3 步习得 ({newStep + 1}/3)
                </span>
              )}
            </div>

            <div className="flex items-center gap-2.5 text-muted tabular-nums">
              <span>稳定度 {currentCard.stability.toFixed(1)}d</span>
              <span>
                保持率{' '}
                <strong className={calcCardRetention(currentCard) < 70 ? 'text-amber-600' : 'text-emerald-600'}>
                  {calcCardRetention(currentCard)}%
                </strong>
              </span>
              <button
                onClick={() => onToggleStar(currentCard.id)}
                className="p-1.5 rounded-lg surface-subtle hover:opacity-80"
                title="收藏/星标"
              >
                <Star className={`w-3.5 h-3.5 ${currentCard.starred ? 'text-amber-500 fill-amber-500' : ''}`} />
              </button>
              <button
                onClick={() => onMarkKnown(currentCard)}
                className="px-2 py-1 rounded-lg surface-subtle hover:opacity-80 text-[11px] inline-flex items-center gap-1"
                title="太简单？标为已掌握并移出复习队列，同时不再推荐"
              >
                <SkipForward className="w-3 h-3" /> 标为已掌握
              </button>
            </div>
          </div>

          {/* 3-Step New Word Flow OR Standard Mode */}
          {isNewCard && mode === 'card' && newStep < 2 ? (
            newStep === 0 ? (
              <div className="text-center py-4 flex flex-col items-center gap-4 fade-in">
                <div>
                  <h2 className="font-editorial text-4xl sm:text-[46px] font-bold tracking-tight">{currentCard.word}</h2>
                  <div className="flex items-center justify-center gap-2 mt-2">
                    <span className="text-sm font-mono text-muted">{currentCard.phonetic}</span>
                    {currentCard.pos && <span className="text-xs px-2 py-0.5 rounded surface-subtle">{currentCard.pos}</span>}
                    <button
                      onClick={() => speakText(currentCard.word, accent, rate, serverUrl)}
                      className="surface-subtle p-1.5 rounded-lg hover:opacity-80"
                    >
                      <Volume2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>

                {(!enOnly || peekZh) ? (
                  <div className="text-base font-semibold text-[var(--accent)]">{currentCard.meaning}</div>
                ) : (
                  <button onClick={() => setPeekZh(true)} className="text-xs badge-accent px-3 py-1 rounded-lg">
                    点击显影中文释义
                  </button>
                )}

                {currentCard.meaningEn && (
                  <p className="text-xs text-muted italic max-w-lg">EN: {currentCard.meaningEn}</p>
                )}

                <div className="alcove-quote rounded-2xl p-4 sm:p-5 w-full max-w-xl text-left">
                  <p className="text-sm leading-relaxed">{renderHighlightedSentence(currentCard.sentence, currentCard.word)}</p>
                  {(!enOnly || peekZh) && currentCard.sentenceZh && (
                    <p className="text-xs text-muted mt-2">{currentCard.sentenceZh}</p>
                  )}
                  <button
                    onClick={() => speakText(currentCard.sentence || currentCard.word, accent, rate, serverUrl)}
                    className="mt-2.5 text-xs text-[var(--accent)] inline-flex items-center gap-1 font-medium"
                  >
                    <Play className="w-3.5 h-3.5" /> 朗读原句 (R)
                  </button>
                </div>

                {(currentCard.etymology || (currentCard.collocations && currentCard.collocations.length > 0)) && (
                  <div className="flex flex-wrap justify-center gap-2 text-xs">
                    {currentCard.etymology && (
                      <span className="surface-subtle px-3 py-1 rounded-lg text-muted">词根助记：{currentCard.etymology}</span>
                    )}
                    {currentCard.collocations?.slice(0, 2).map((col) => (
                      <span key={col} className="badge-accent px-2.5 py-1 rounded-lg">{col}</span>
                    ))}
                  </div>
                )}

                <button onClick={() => setNewStep(1)} className="btn-accent px-6 py-3 rounded-2xl text-sm font-semibold mt-2">
                  下一步：语境速测 (1/3 → 2/3)
                </button>
              </div>
            ) : (
              <div className="py-4 flex flex-col items-center gap-4 fade-in">
                <span className="text-xs font-semibold text-muted">新词巩固检测 · 选择最准确的释义</span>
                <h3 className="text-2xl font-bold">{currentCard.word}</h3>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5 w-full max-w-lg mt-2">
                  {mcqOptions.map((opt, idx) => {
                    const picked = mcqChoice === idx;
                    let cls = 'surface-subtle hover:opacity-90';
                    if (mcqChoice !== null) {
                      if (opt.correct) cls = 'border border-emerald-500 bg-emerald-500/15 text-emerald-700';
                      else if (picked) cls = 'border border-red-500 bg-red-500/15 text-red-600';
                    }
                    return (
                      <button
                        key={idx}
                        disabled={mcqChoice !== null}
                        onClick={() => {
                          setMcqChoice(idx);
                          setTimeout(() => {
                            setNewStep(2);
                            setFlipped(true);
                          }, 650);
                        }}
                        className={`p-3.5 rounded-xl text-xs sm:text-sm font-medium text-left transition ${cls}`}
                      >
                        {opt.text}
                      </button>
                    );
                  })}
                </div>
              </div>
            )
          ) : (
            /* Review / Cloze / Dictation / Shadowing Modes */
            <div className="py-2 flex flex-col gap-5">
              {mode === 'card' && (
                <div className="text-center my-3">
                  <h2 className="font-editorial text-4xl sm:text-[46px] font-bold tracking-tight">{currentCard.word}</h2>
                  <div className="flex items-center justify-center gap-2 mt-2">
                    <span className="text-sm font-mono text-muted">{currentCard.phonetic}</span>
                    <button
                      onClick={() => speakText(currentCard.word, accent, rate, serverUrl)}
                      className="surface-subtle p-1.5 rounded-lg hover:opacity-80"
                    >
                      <Volume2 className="w-4 h-4" />
                    </button>
                  </div>
                  <p className="text-sm sm:text-base mt-5 leading-relaxed max-w-xl mx-auto">
                    {renderHighlightedSentence(currentCard.sentence, currentCard.word)}
                  </p>
                  <button
                    onClick={() => speakText(currentCard.sentence || currentCard.word, accent, rate, serverUrl)}
                    className="mt-2.5 text-xs text-muted hover:text-[var(--accent)] inline-flex items-center gap-1"
                  >
                    <Play className="w-3.5 h-3.5" /> 朗读原句 (R)
                  </button>
                </div>
              )}

              {mode === 'cloze' && (
                <div className="text-center my-2">
                  <span className="text-xs font-medium text-muted">根据语义与上下文拼写缺失单词</span>
                  <div className="text-base font-semibold mt-2 text-[var(--accent)]">{currentCard.meaning}</div>
                  <p className="text-sm sm:text-base mt-4 leading-relaxed max-w-xl mx-auto">
                    {renderHighlightedSentence(currentCard.sentence, currentCard.word, !flipped)}
                  </p>
                  {!flipped && (
                    <form onSubmit={handleSpellSubmit} className="mt-5 flex items-center justify-center gap-2 max-w-sm mx-auto">
                      <input
                        value={spellInput}
                        onChange={(e) => setSpellInput(e.target.value)}
                        autoFocus
                        placeholder="输入完整英文单词..."
                        className="surface-subtle rounded-xl px-4 py-2.5 text-sm outline-none w-full font-mono text-center"
                      />
                      <button type="submit" className="btn-accent px-4 py-2.5 rounded-xl text-xs font-semibold shrink-0">
                        核对
                      </button>
                    </form>
                  )}
                </div>
              )}

              {mode === 'dictation' && (
                <div className="text-center my-2">
                  <span className="text-xs font-medium text-muted">盲听拼写训练 · 听 Neural 发音写出单词</span>
                  <div className="mt-4 flex items-center justify-center gap-3">
                    <button
                      onClick={() => speakText(currentCard.word, accent, rate, serverUrl)}
                      className="btn-accent px-5 py-3 rounded-2xl text-sm font-semibold inline-flex items-center gap-2"
                    >
                      <Volume2 className="w-5 h-5" /> 播放单词发音
                    </button>
                    <button
                      onClick={() => speakText(currentCard.sentence || currentCard.word, accent, rate, serverUrl)}
                      className="surface-subtle px-4 py-3 rounded-2xl text-xs font-semibold inline-flex items-center gap-1.5"
                    >
                      <Play className="w-4 h-4" /> 听原句 (R)
                    </button>
                  </div>
                  {!flipped && (
                    <form onSubmit={handleSpellSubmit} className="mt-5 flex items-center justify-center gap-2 max-w-sm mx-auto">
                      <input
                        value={spellInput}
                        onChange={(e) => setSpellInput(e.target.value)}
                        autoFocus
                        placeholder="听音输入拼写..."
                        className="surface-subtle rounded-xl px-4 py-2.5 text-sm outline-none w-full font-mono text-center"
                      />
                      <button type="submit" className="btn-accent px-4 py-2.5 rounded-xl text-xs font-semibold shrink-0">
                        核对
                      </button>
                    </form>
                  )}
                </div>
              )}

              {mode === 'shadowing' && (
                <div className="text-center my-2 flex flex-col items-center gap-3">
                  <span className="text-xs font-medium text-muted">影子跟读训练 · 对比母语者节奏与语音识别准确度</span>
                  <h2 className="text-2xl font-bold">{currentCard.word} <span className="text-sm font-mono font-normal text-muted">{currentCard.phonetic}</span></h2>
                  <p className="text-sm max-w-xl leading-relaxed">{renderHighlightedSentence(currentCard.sentence, currentCard.word)}</p>
                  <div className="flex flex-wrap items-center justify-center gap-2.5 mt-2">
                    <button
                      onClick={() => speakText(currentCard.sentence || currentCard.word, accent, rate, serverUrl)}
                      className="surface-subtle px-4 py-2.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5"
                    >
                      <Volume2 className="w-4 h-4" /> 听原声示范
                    </button>
                    {!isRecording ? (
                      <button
                        onClick={startShadowing}
                        className="btn-accent px-4 py-2.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5"
                      >
                        <Mic className="w-4 h-4" /> 开始跟读录音
                      </button>
                    ) : (
                      <button
                        onClick={stopShadowing}
                        className="bg-red-600 text-white px-4 py-2.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 animate-pulse"
                      >
                        <Square className="w-4 h-4" /> 停止录音
                      </button>
                    )}
                  </div>
                  {recordedUrl && (
                    <audio controls src={recordedUrl} className="mt-2 h-9 max-w-xs" />
                  )}
                  {speechTranscript && (() => {
                    const targetStr = (currentCard.sentence || currentCard.word).toLowerCase().replace(/[^a-z\s]/g, '');
                    const spokenStr = speechTranscript.toLowerCase().replace(/[^a-z\s]/g, '');
                    const targetWords = targetStr.split(/\s+/).filter(Boolean);
                    const spokenSet = new Set(spokenStr.split(/\s+/).filter(Boolean));
                    const matched = targetWords.filter((w) => spokenSet.has(w)).length;
                    const score = Math.round((matched / Math.max(1, targetWords.length)) * 100);
                    return (
                      <div className="surface-subtle px-4 py-3 rounded-xl text-xs flex flex-col gap-2 max-w-md w-full">
                        <div className="flex items-center justify-between gap-2">
                          <span>识别结果：<strong className="text-[var(--accent)]">{speechTranscript}</strong></span>
                          <span className={`px-2 py-0.5 rounded-full font-bold ${score >= 80 ? 'bg-emerald-500/15 text-emerald-600' : 'bg-amber-500/15 text-amber-600'}`}>
                            发音匹配度 {score}%
                          </span>
                        </div>
                        <div className="flex flex-wrap justify-center gap-1">
                          {targetWords.map((tw, idx) => (
                            <span
                              key={idx}
                              className={`px-1.5 py-0.5 rounded text-[10px] ${
                                spokenSet.has(tw) ? 'bg-emerald-500/15 text-emerald-700' : 'bg-amber-500/15 text-amber-700'
                              }`}
                            >
                              {tw}
                            </span>
                          ))}
                        </div>
                      </div>
                    );
                  })()}
                </div>
              )}

              {/* Answer & FSRS-5 Rating Buttons */}
              {flipped ? (
                <div className="flex flex-col gap-4 fade-in">
                  <div className="surface-subtle rounded-2xl p-4 sm:p-5">
                    {spellFeedback && (
                      <div className={`mb-2 text-xs font-semibold ${spellFeedback === 'correct' ? 'text-emerald-600' : 'text-red-500'}`}>
                        {spellFeedback === 'correct' ? '拼写完全正确！记忆锚点已强化' : `拼写有误 · 正确答案：${currentCard.word}`}
                      </div>
                    )}
                    <div className="flex flex-wrap items-baseline justify-between gap-2">
                      <div className="text-lg font-bold">
                        {currentCard.word}{' '}
                        <span className="text-xs font-mono font-normal text-muted ml-1">{currentCard.phonetic}</span>
                      </div>
                      {(!enOnly || peekZh) ? (
                        <div className="text-sm font-semibold text-[var(--accent)]">{currentCard.meaning}</div>
                      ) : (
                        <button onClick={() => setPeekZh(true)} className="text-xs badge-accent px-2.5 py-1 rounded-lg">
                          点击查看中文释义
                        </button>
                      )}
                    </div>
                    {currentCard.meaningEn && (
                      <p className="text-xs text-muted mt-1.5 italic">EN: {currentCard.meaningEn}</p>
                    )}
                    {(!enOnly || peekZh) && currentCard.sentenceZh && (
                      <p className="text-xs text-muted mt-2 leading-relaxed">{currentCard.sentenceZh}</p>
                    )}
                    {(currentCard.etymology || (currentCard.examTags && currentCard.examTags.length > 0)) && (
                      <div className="flex flex-wrap items-center gap-2 mt-3">
                        {currentCard.etymology && (
                          <span className="text-[11px] px-2 py-0.5 rounded surface-card text-muted">词根：{currentCard.etymology}</span>
                        )}
                        {currentCard.examTags?.map((t) => (
                          <span key={t} className="text-[11px] px-2 py-0.5 rounded badge-accent font-medium">{t}</span>
                        ))}
                      </div>
                    )}
                  </div>

                  {previews && (
                    <div className="grid grid-cols-4 gap-2.5">
                      {(
                        [
                          [1, '1 · 遗忘退潮', 'bg-[#C48A3A] text-white hover:opacity-92'],
                          [2, '2 · 印象吃力', 'bg-[#8A7968] text-white hover:opacity-92'],
                          [3, '3 · 稳固涨潮', 'bg-[#7C96A8] text-white hover:opacity-92'],
                          [4, '4 · 轻盈满潮', 'bg-[#465B6B] text-white hover:opacity-92'],
                        ] as [1 | 2 | 3 | 4, string, string][]
                      ).map(([r, label, cls]) => (
                        <button
                          key={r}
                          onClick={() => onRateCard(currentCard, r, mode, Date.now() - cardStartRef.current)}
                          className={`rounded-2xl py-3 px-2 transition flex flex-col items-center shadow-xs ${cls}`}
                        >
                          <span className="text-[11px] sm:text-xs font-semibold">{label}</span>
                          <span className="text-[10px] opacity-85 mt-0.5 tabular-nums">{previews[r]}</span>
                        </button>
                      ))}
                    </div>
                  )}
                </div>
              ) : (
                <button
                  onClick={() => setFlipped(true)}
                  className="w-full btn-accent py-3.5 rounded-2xl text-sm font-semibold transition"
                >
                  显示释义与 FSRS-5 记忆评分 (Space)
                </button>
              )}
            </div>
          )}

          {/* Shortcut Footer */}
          <div className="flex flex-wrap items-center justify-between gap-2 pt-2 border-t border-[var(--border-color)] text-[11px] text-muted">
            <span className="inline-flex items-center gap-1">
              <Keyboard className="w-3.5 h-3.5" /> 快捷键：Space 翻卡 · 1-4 评分 · R 朗读 · E 全英沉浸 · F 全屏
            </span>
            <span className="inline-flex items-center gap-1">
              <Award className="w-3.5 h-3.5 text-[var(--accent)]" /> FSRS-5 目标保持率 {Math.round((state.profile.desiredRetention || 0.9) * 100)}%
            </span>
          </div>
          </div>
        </div>
      )}
    </div>
  );
};
