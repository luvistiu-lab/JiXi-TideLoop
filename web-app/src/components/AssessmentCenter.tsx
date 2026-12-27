import React, { useEffect, useRef, useState } from 'react';
import { Award, Brain, CheckCircle2, Play, Plus, RotateCcw, Sparkles, Volume2 } from 'lucide-react';
import Chart from 'chart.js/auto';
import { AppState, AssessmentResult, WorthyCandidate } from '../types';
import { OFFLINE_ASSESSMENT_FALLBACK, OfflineAssessmentItem } from '../data/offlineSeed';
import { apiJson } from '../lib/api';
import { speakText } from '../lib/audio';

interface Props {
  state: AppState;
  serverUrl: string;
  onImportCandidates: (items: WorthyCandidate[]) => number;
  onSaveAssessment: (res: AssessmentResult, applyToProfile: boolean) => void;
  onSubscribeDeck: (deckId: string) => void;
  showToast: (msg: string, type?: 'info' | 'success' | 'warn' | 'danger') => void;
}

export const AssessmentCenter: React.FC<Props> = ({
  state,
  serverUrl,
  onImportCandidates,
  onSaveAssessment,
  onSubscribeDeck,
  showToast,
}) => {
  const [bank, setBank] = useState<OfflineAssessmentItem[]>(OFFLINE_ASSESSMENT_FALLBACK);
  const [stage, setStage] = useState<'intro' | 'testing' | 'result'>('intro');
  const [targetCount, setTargetCount] = useState<number>(15);
  const [thetaEst, setThetaEst] = useState<number>(state.profile.abilityTheta || 0);
  const [answered, setAnswered] = useState<{ questionId: string; isCorrect: boolean }[]>([]);
  const [missedItems, setMissedItems] = useState<OfflineAssessmentItem[]>([]);
  const [currentItem, setCurrentItem] = useState<OfflineAssessmentItem | null>(null);
  const [shuffledOpts, setShuffledOpts] = useState<{ text: string; isAnswer: boolean }[]>([]);
  const [latestResult, setLatestResult] = useState<AssessmentResult | null>(
    state.assessments[state.assessments.length - 1] || null
  );

  const radarCanvasRef = useRef<HTMLCanvasElement | null>(null);
  const radarChartRef = useRef<Chart | null>(null);

  useEffect(() => {
    apiJson<{ items: OfflineAssessmentItem[] }>(serverUrl, '/v1/assessment/bank')
      .then((res) => {
        if (res.items?.length) setBank(res.items);
      })
      .catch(() => {});
  }, [serverUrl]);

  useEffect(() => {
    if (!currentItem) {
      setShuffledOpts([]);
      return;
    }
    const pairs = currentItem.options.map((text, idx) => ({
      text,
      isAnswer: idx === currentItem.answer,
    }));
    for (let i = pairs.length - 1; i > 0; i--) {
      const j = Math.floor(Math.random() * (i + 1));
      [pairs[i], pairs[j]] = [pairs[j], pairs[i]];
    }
    setShuffledOpts(pairs);
  }, [currentItem?.id]);

  useEffect(() => {
    if (stage === 'intro' && latestResult && radarCanvasRef.current) {
      drawRadar(latestResult);
    } else if (stage === 'result' && latestResult && radarCanvasRef.current) {
      drawRadar(latestResult);
    }
    return () => {
      if (radarChartRef.current) {
        radarChartRef.current.destroy();
        radarChartRef.current = null;
      }
    };
  }, [stage, latestResult, state.discipline.theme]);

  const drawRadar = (res: AssessmentResult) => {
    if (!radarCanvasRef.current) return;
    if (radarChartRef.current) radarChartRef.current.destroy();
    const dims = res.dimensions || {};
    const cs = getComputedStyle(document.body);
    const textCol = cs.getPropertyValue('--text-secondary').trim() || '#4e6778';
    const gridCol = cs.getPropertyValue('--border-color').trim() || '#d7e2ea';
    const accentCol = cs.getPropertyValue('--accent').trim() || '#0f6278';
    radarChartRef.current = new Chart(radarCanvasRef.current, {
      type: 'radar',
      data: {
        labels: ['词汇广度', '语境推理', '听力辨音', '拼写精度', '学术深度'],
        datasets: [
          {
            label: `${res.cefrLevel} 能力维度`,
            data: [
              dims.breadth || 60,
              dims.context || 60,
              dims.listening || 60,
              dims.spelling || 60,
              dims.academic || 60,
            ],
            borderColor: accentCol,
            backgroundColor: accentCol + '36',
            pointBackgroundColor: accentCol,
          },
        ],
      },
      options: {
        responsive: true,
        maintainAspectRatio: false,
        plugins: { legend: { labels: { color: textCol, font: { size: 11 } } } },
        scales: {
          r: {
            min: 0,
            max: 100,
            ticks: { stepSize: 25, display: false },
            grid: { color: gridCol },
            angleLines: { color: gridCol },
            pointLabels: { color: textCol, font: { size: 11 } },
          },
        },
      },
    });
  };

  const pickNextAdaptive = (curTheta: number, usedIds: Set<string>): OfflineAssessmentItem | null => {
    const avail = bank.filter((q) => !usedIds.has(q.id));
    if (!avail.length) return null;
    // Maximize Fisher Information at curTheta
    let best = avail[0];
    let bestInfo = -1;
    for (const q of avail) {
      const z = Math.max(-10, Math.min(10, q.a * (curTheta - q.theta_b)));
      const p = 1 / (1 + Math.exp(-z));
      const info = q.a * q.a * p * (1 - p);
      if (info > bestInfo) {
        bestInfo = info;
        best = q;
      }
    }
    return best;
  };

  const startTest = (count: number) => {
    const realCount = Math.min(count, bank.length);
    setTargetCount(realCount);
    setAnswered([]);
    setMissedItems([]);
    const startTheta = 0.0;
    setThetaEst(startTheta);
    const first = pickNextAdaptive(startTheta, new Set());
    setCurrentItem(first);
    setStage('testing');
    if (first?.type === 'listening') {
      speakText(first.word, 'en-US', 1, serverUrl);
    }
  };

  const submitAnswer = async (pickedIdx: number | null) => {
    if (!currentItem) return;
    const isCorrect = pickedIdx !== null && !!shuffledOpts[pickedIdx]?.isAnswer;
    if (!isCorrect) {
      setMissedItems((prev) => [...prev, currentItem]);
    }
    const nextAnswered = [...answered, { questionId: currentItem.id, isCorrect }];
    // Quick online theta step for adaptive next-item selection
    const nextTheta = Math.max(-2.5, Math.min(2.5, thetaEst + (isCorrect ? 0.35 : -0.4)));
    setAnswered(nextAnswered);
    setThetaEst(nextTheta);

    if (nextAnswered.length >= targetCount) {
      // Evaluate final IRT score
      try {
        const evalRes = await apiJson<any>(serverUrl, '/v1/assessment/evaluate', {
          method: 'POST',
          body: JSON.stringify({ responses: nextAnswered }),
        });
        const finalObj: AssessmentResult = {
          id: 'assess_' + Date.now(),
          ...evalRes,
          createdAtMs: Date.now(),
          updatedAtMs: Date.now(),
        };
        setLatestResult(finalObj);
        onSaveAssessment(finalObj, true);
        setStage('result');
        showToast(`评估完成！当前水平 ${finalObj.cefrLevel}（词汇量约 ${finalObj.estimatedVocab}）`, 'success');
        return;
      } catch {
        // Offline fallback evaluation
        const correctCnt = nextAnswered.filter((x) => x.isCorrect).length;
        const pct = correctCnt / Math.max(1, nextAnswered.length);
        const cefr = pct >= 0.85 ? 'C1' : pct >= 0.65 ? 'B2' : pct >= 0.45 ? 'B1' : 'A2';
        const vocab = Math.round((1500 + pct * 9500) / 50) * 50;
        const finalObj: AssessmentResult = {
          id: 'assess_' + Date.now(),
          theta: Number(((pct - 0.5) * 3).toFixed(2)),
          se: 0.35,
          cefrLevel: cefr,
          estimatedVocab: vocab,
          recommendedDeck: cefr === 'C1' ? 'toefl' : cefr === 'B2' ? 'ielts' : 'cet4',
          dimensions: { breadth: Math.round(pct * 95), context: Math.round(pct * 90), listening: Math.round(pct * 85), spelling: Math.round(pct * 88), academic: Math.round(pct * 82) },
          examReadiness: { CET4: '已达标', IELTS: pct > 0.7 ? 'Band 6.5+' : 'Band 5.5' },
          totalQuestions: nextAnswered.length,
          correctCount: correctCnt,
          createdAtMs: Date.now(),
          updatedAtMs: Date.now(),
        };
        setLatestResult(finalObj);
        onSaveAssessment(finalObj, true);
        setStage('result');
        return;
      }
    }

    const used = new Set(nextAnswered.map((x) => x.questionId));
    const nxt = pickNextAdaptive(nextTheta, used);
    setCurrentItem(nxt);
    if (nxt?.type === 'listening') {
      speakText(nxt.word, 'en-US', 1, serverUrl);
    }
  };

  return (
    <div className="flex flex-col gap-4 fade-in">
      {stage === 'testing' && currentItem ? (
        <div className="surface-card rounded-3xl p-6 sm:p-8 max-w-2xl w-full mx-auto flex flex-col gap-5">
          <div className="flex items-center justify-between text-xs">
            <span className="badge-accent px-2.5 py-1 rounded-lg font-semibold">
              CAT 自适应水平测试 · 第 {answered.length + 1} / {targetCount} 题
            </span>
            <span className="text-muted font-mono">难度参考 {currentItem.cefr}</span>
          </div>
          <div className="h-1.5 rounded-full bg-[var(--bg-subtle)] overflow-hidden">
            <div
              className="h-full rounded-full transition-all"
              style={{ width: `${Math.round(((answered.length + 1) / targetCount) * 100)}%`, backgroundColor: 'var(--accent)' }}
            />
          </div>

          <div className="py-2">
            <div className="text-xs text-muted mb-2">{currentItem.prompt}</div>
            {currentItem.type === 'listening' ? (
              <div className="my-3 flex items-center gap-3">
                <button
                  onClick={() => speakText(currentItem.word, 'en-US', 1, serverUrl)}
                  className="btn-accent px-5 py-3 rounded-2xl text-xs font-semibold inline-flex items-center gap-2"
                >
                  <Volume2 className="w-4 h-4" /> 播放测试单词发音
                </button>
                <button
                  onClick={() => speakText(currentItem.sentence, 'en-US', 1, serverUrl)}
                  className="surface-subtle px-4 py-3 rounded-2xl text-xs font-semibold inline-flex items-center gap-1.5"
                >
                  <Play className="w-4 h-4" /> 听例句
                </button>
              </div>
            ) : (
              <p className="text-base sm:text-lg font-semibold leading-relaxed surface-subtle rounded-2xl p-4">
                {currentItem.sentence}
              </p>
            )}
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-2.5">
            {shuffledOpts.map((opt, idx) => (
              <button
                key={idx}
                onClick={() => submitAnswer(idx)}
                className="surface-subtle hover:border-[var(--accent)] border border-transparent rounded-xl p-3.5 text-left text-xs sm:text-sm font-medium transition"
              >
                <span className="font-mono text-muted mr-2">{String.fromCharCode(65 + idx)}.</span>
                {opt.text}
              </button>
            ))}
          </div>

          <button
            onClick={() => submitAnswer(null)}
            className="self-center text-xs text-muted hover:text-[var(--text-primary)] underline mt-1"
          >
            我不认识 / 跳过（避免瞎猜影响定级精准度）
          </button>
        </div>
      ) : (
        <div className="grid grid-cols-1 lg:grid-cols-12 gap-4">
          {/* Left Launch / Current Profile */}
          <div className="lg:col-span-5 surface-card rounded-2xl p-5 flex flex-col gap-4">
            <div className="flex items-center gap-3">
              <div className="w-11 h-11 rounded-2xl badge-accent flex items-center justify-center">
                <Brain className="w-6 h-6" />
              </div>
              <div>
                <h2 className="font-bold text-base">自适应英语水平评估 (CAT / IRT)</h2>
                <p className="text-xs text-muted">动态选题引擎 · 精准测算 CEFR 等级与词汇量</p>
              </div>
            </div>

            <div className="surface-subtle rounded-2xl p-4 flex items-center justify-between">
              <div>
                <div className="text-xs text-muted">当前个人水平档案</div>
                <div className="text-2xl font-bold mt-0.5 text-[var(--accent)]">
                  {state.profile.cefrLevel}{' '}
                  <span className="text-sm font-normal text-muted">· 约 {state.profile.estimatedVocab} 词</span>
                </div>
              </div>
              <span className="badge-accent px-2.5 py-1 rounded-lg text-xs font-semibold">
                目标 {state.profile.targetExam}
              </span>
            </div>

            <p className="text-xs text-muted leading-relaxed">
              评估结果会直接联动「OCR / YouTube 智能提词引擎」，自动跳过你已掌握的简单词，精准推荐最适合你当前水平的 <strong>i+1 黄金生词</strong>。
            </p>

            <div className="grid grid-cols-2 gap-2.5">
              <button
                onClick={() => startTest(15)}
                className="btn-accent py-3 rounded-xl text-xs font-semibold"
              >
                快速定级测评 (15 题)
              </button>
              <button
                onClick={() => startTest(30)}
                className="surface-subtle py-3 rounded-xl text-xs font-semibold hover:opacity-85"
              >
                深度诊断测评 (30 题)
              </button>
            </div>
          </div>

          {/* Right Radar & Exam Benchmarks */}
          <div className="lg:col-span-7 surface-card rounded-2xl p-5 flex flex-col gap-4">
            {latestResult ? (
              <>
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <div>
                    <h3 className="font-bold text-sm flex items-center gap-1.5">
                      <Award className="w-4 h-4 text-[var(--accent)]" /> 五维能力雷达与考纲对标
                    </h3>
                    <p className="text-xs text-muted">
                      答对 {latestResult.correctCount}/{latestResult.totalQuestions} 题 · 能力值 θ = {latestResult.theta}
                    </p>
                  </div>
                  {latestResult.recommendedDeck && (
                    <button
                      onClick={() => {
                        onSubscribeDeck(latestResult.recommendedDeck!);
                        showToast(`已为你订阅推荐词书：${latestResult.recommendedDeck?.toUpperCase()}`, 'success');
                      }}
                      className="btn-accent px-3 py-1.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1"
                    >
                      <Sparkles className="w-3.5 h-3.5" /> 订阅推荐词书 ({latestResult.recommendedDeck.toUpperCase()})
                    </button>
                  )}
                </div>

                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4 items-center">
                  <div className="h-56">
                    <canvas ref={radarCanvasRef} />
                  </div>
                  <div className="flex flex-col gap-2">
                    <div className="text-xs font-semibold text-muted mb-1">主流考试能力换算</div>
                    {Object.entries(latestResult.examReadiness || {}).map(([exam, val]) => (
                      <div key={exam} className="surface-subtle rounded-xl px-3.5 py-2.5 flex items-center justify-between text-xs">
                        <span className="font-semibold">{exam}</span>
                        <span className="font-bold text-[var(--accent)]">{val}</span>
                      </div>
                    ))}
                  </div>
                </div>

                {missedItems.length > 0 && (
                  <div className="surface-subtle rounded-2xl p-4 flex flex-col gap-2.5 mt-1">
                    <div className="flex flex-wrap items-center justify-between gap-2">
                      <span className="text-xs font-bold">本次测出的词汇盲区 ({missedItems.length} 词)</span>
                      <button
                        onClick={() => {
                          const cands: WorthyCandidate[] = missedItems.map((m) => ({
                            word: m.word,
                            meaning: m.options[m.answer] || '测评错题收录',
                            sentence: m.sentence,
                            cefrLevel: m.cefr,
                            worthinessScore: 95,
                            zoneTag: 'golden_i1',
                            sourceType: 'assessment',
                            sourceLabel: `水平测评 (${latestResult.cefrLevel})`,
                            selected: true,
                          }));
                          const n = onImportCandidates(cands);
                          showToast(n > 0 ? `已将 ${n} 个盲区生词加入 FSRS-5 记忆队列` : '盲区词汇均已在词库中', n > 0 ? 'success' : 'info');
                        }}
                        className="btn-accent px-3 py-1.5 rounded-xl text-[11px] font-semibold inline-flex items-center gap-1"
                      >
                        <Plus className="w-3.5 h-3.5" /> 将测出的盲区生词一键加入记忆队列
                      </button>
                    </div>
                    <div className="flex flex-wrap gap-1.5">
                      {missedItems.map((m) => (
                        <span key={m.id} className="surface-card px-2.5 py-1 rounded-lg text-[11px] font-medium">
                          {m.word} <span className="text-muted">({m.cefr})</span>
                        </span>
                      ))}
                    </div>
                  </div>
                )}
              </>
            ) : (
              <div className="my-auto text-center py-12 text-xs text-muted">
                完成一次自适应水平测试后，这里将生成你的五维能力雷达图与考试对标报告。
              </div>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
