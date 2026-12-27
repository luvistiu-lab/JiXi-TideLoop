import React, { useEffect, useMemo, useRef, useState } from 'react';
import {
  BookMarked, Download, Flame, Layers, Search, Sparkles, Star, Trash2, Volume2
} from 'lucide-react';
import Chart from 'chart.js/auto';
import { AppState, WorthyCandidate } from '../types';
import { calcCardRetention, DAY_MS, formatInterval } from '../lib/fsrs';
import { apiJson } from '../lib/api';
import { speakText } from '../lib/audio';

interface Props {
  state: AppState;
  serverUrl: string;
  onImportCandidates: (items: WorthyCandidate[]) => number;
  onDeleteCard: (id: string) => void;
  onToggleStar: (id: string) => void;
  showToast: (msg: string, type?: 'info' | 'success' | 'warn' | 'danger') => void;
}

export const VaultAndAnalytics: React.FC<Props> = ({
  state,
  serverUrl,
  onImportCandidates,
  onDeleteCard,
  onToggleStar,
  showToast,
}) => {
  const [subTab, setSubTab] = useState<'vault' | 'books' | 'analytics'>('vault');
  const [search, setSearch] = useState<string>('');
  const [srcFilter, setSrcFilter] = useState<string>('all');
  const [wordbooks, setWordbooks] = useState<any[]>([]);

  const workloadRef = useRef<HTMLCanvasElement | null>(null);
  const curveRef = useRef<HTMLCanvasElement | null>(null);
  const workloadChart = useRef<Chart | null>(null);
  const curveChart = useRef<Chart | null>(null);

  useEffect(() => {
    apiJson<{ wordbooks: any[] }>(serverUrl, '/v1/wordbooks')
      .then((res) => setWordbooks(res.wordbooks || []))
      .catch(() => {});
  }, [serverUrl]);

  const activeCards = useMemo(() => state.cards.filter((c) => !c.deletedAtMs), [state.cards]);

  useEffect(() => {
    if (subTab !== 'analytics') return;
    const now = Date.now();
    const cs = getComputedStyle(document.body);
    const textCol = cs.getPropertyValue('--text-secondary').trim() || '#4e6778';
    const gridCol = cs.getPropertyValue('--border-color').trim() || '#d7e2ea';
    const accentCol = cs.getPropertyValue('--accent').trim() || '#0f6278';

    if (workloadRef.current) {
      if (workloadChart.current) workloadChart.current.destroy();
      const buckets = Array(14).fill(0);
      const labels = Array.from({ length: 14 }, (_, i) => (i === 0 ? '今天' : `+${i}天`));
      activeCards.forEach((c) => {
        const d = Math.floor((c.dueAtMs - now) / DAY_MS);
        if (d <= 0) buckets[0]++;
        else if (d < 14) buckets[d]++;
      });
      workloadChart.current = new Chart(workloadRef.current, {
        type: 'bar',
        data: {
          labels,
          datasets: [{ label: '待复习词数', data: buckets, backgroundColor: accentCol, borderRadius: 6 }],
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: { legend: { display: false } },
          scales: {
            x: { ticks: { color: textCol, font: { size: 11 } }, grid: { display: false } },
            y: { beginAtZero: true, ticks: { color: textCol, stepSize: 1, font: { size: 11 } }, grid: { color: gridCol } },
          },
        },
      });
    }

    if (curveRef.current) {
      if (curveChart.current) curveChart.current.destroy();
      const days = [0, 1, 2, 4, 7, 14, 21, 30];
      const noReview = days.map((d) => Math.round(Math.pow(1 + (19 / 81) * d / 1.8, -0.5) * 100));
      const targetPct = Math.round((state.profile.desiredRetention || 0.9) * 100);
      const withFsrs = [100, targetPct + 3, targetPct + 4, targetPct + 1, targetPct + 3, targetPct + 2, targetPct + 4, targetPct + 2];
      curveChart.current = new Chart(curveRef.current, {
        type: 'line',
        data: {
          labels: days.map((d) => (d === 0 ? '初学' : `第${d}天`)),
          datasets: [
            { label: 'FSRS-5 间隔记忆曲线', data: withFsrs, borderColor: accentCol, backgroundColor: accentCol + '28', fill: true, tension: 0.3 },
            { label: '无复习自然遗忘', data: noReview, borderColor: '#c93b3b', borderDash: [5, 4], tension: 0.35 },
          ],
        },
        options: {
          responsive: true,
          maintainAspectRatio: false,
          plugins: { legend: { labels: { color: textCol, font: { size: 11 } } } },
          scales: {
            x: { ticks: { color: textCol, font: { size: 11 } }, grid: { display: false } },
            y: { min: 0, max: 100, ticks: { color: textCol, font: { size: 11 } }, grid: { color: gridCol } },
          },
        },
      });
    }

    return () => {
      workloadChart.current?.destroy();
      curveChart.current?.destroy();
    };
  }, [subTab, activeCards, state.profile.desiredRetention, state.discipline.theme]);

  const now = Date.now();
  const dueCount = activeCards.filter((c) => c.dueAtMs <= now).length;
  const avgRet = activeCards.length
    ? Math.round(activeCards.reduce((s, c) => s + calcCardRetention(c, now), 0) / activeCards.length)
    : 0;
  const masteredCount = activeCards.filter((c) => c.stability >= 7).length;

  const filteredCards = activeCards.filter((c) => {
    if (srcFilter === 'starred' && !c.starred) return false;
    if (srcFilter !== 'all' && srcFilter !== 'starred' && c.sourceType !== srcFilter) return false;
    const q = search.trim().toLowerCase();
    if (!q) return true;
    return (c.word + ' ' + c.meaning + ' ' + (c.sentence || '')).toLowerCase().includes(q);
  });

  // 84-day activity heatmap counts from reviewLogs
  const heatmapDays = useMemo(() => {
    const counts = new Map<string, number>();
    for (const lg of state.reviewLogs) {
      const k = new Date(lg.reviewedAtMs).toISOString().slice(0, 10);
      counts.set(k, (counts.get(k) || 0) + 1);
    }
    return Array.from({ length: 84 }, (_, idx) => {
      const d = new Date(now - (83 - idx) * DAY_MS);
      const key = d.toISOString().slice(0, 10);
      return { key, count: counts.get(key) || 0 };
    });
  }, [state.reviewLogs, now]);

  const downloadFile = (content: string, filename: string, mime: string) => {
    const blob = new Blob([content], { type: mime });
    const url = URL.createObjectURL(blob);
    const a = document.createElement('a');
    a.href = url;
    a.download = filename;
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
  };

  return (
    <div className="flex flex-col gap-4 fade-in">
      {/* KPIs */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
        <div className="surface-card rounded-2xl p-4">
          <div className="text-xs text-muted">词库总词数</div>
          <div className="text-2xl font-bold tabular-nums mt-1">{activeCards.length}</div>
        </div>
        <div className="surface-card rounded-2xl p-4">
          <div className="text-xs text-muted">当前待复习</div>
          <div className="text-2xl font-bold tabular-nums mt-1 text-amber-600">{dueCount}</div>
        </div>
        <div className="surface-card rounded-2xl p-4">
          <div className="text-xs text-muted">平均记忆保持率</div>
          <div className="text-2xl font-bold tabular-nums mt-1 text-emerald-600">{avgRet}%</div>
        </div>
        <div className="surface-card rounded-2xl p-4">
          <div className="text-xs text-muted">已稳固掌握 (S≥7天)</div>
          <div className="text-2xl font-bold tabular-nums mt-1 text-[var(--accent)]">{masteredCount}</div>
        </div>
      </div>

      {/* Sub-tabs */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex gap-2">
          {(
            [
              ['vault', '生词本管理', Layers],
              ['books', '权威词书商城 (6本)', BookMarked],
              ['analytics', 'FSRS-5 记忆曲线看板', Flame],
            ] as ['vault' | 'books' | 'analytics', string, any][]
          ).map(([k, label, Icon]) => (
            <button
              key={k}
              onClick={() => setSubTab(k)}
              className={`px-3.5 py-2 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 ${
                subTab === k ? 'btn-accent' : 'surface-card text-muted'
              }`}
            >
              <Icon className="w-4 h-4" /> {label}
            </button>
          ))}
        </div>

        <div className="flex gap-2">
          <button
            onClick={() => {
              const tsv = activeCards.map((c) => `${c.word}\t${c.phonetic || ''}\t${c.meaning}\t${c.sentence || ''}`).join('\n');
              downloadFile(tsv, 'tideloop_anki.tsv', 'text/plain;charset=utf-8');
              showToast('已导出 Anki 制表符词库', 'success');
            }}
            className="surface-card px-3 py-2 rounded-xl text-xs font-medium inline-flex items-center gap-1"
          >
            <Download className="w-3.5 h-3.5" /> 导出 Anki
          </button>
          <button
            onClick={() => {
              downloadFile(JSON.stringify(state, null, 2), 'tideloop_v2_backup.json', 'application/json');
              showToast('已导出完整 JSON 备份', 'success');
            }}
            className="surface-card px-3 py-2 rounded-xl text-xs font-medium inline-flex items-center gap-1"
          >
            <Download className="w-3.5 h-3.5" /> 完整备份
          </button>
        </div>
      </div>

      {/* Vault List */}
      {subTab === 'vault' && (
        <div className="surface-card rounded-2xl p-4 sm:p-5 flex flex-col gap-3">
          <div className="flex flex-wrap gap-2">
            <div className="relative flex-1 min-w-[200px]">
              <Search className="w-4 h-4 text-muted absolute left-3 top-2.5" />
              <input
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="搜索单词、释义或例句..."
                className="surface-subtle rounded-xl pl-9 pr-3 py-2 text-xs outline-none w-full"
              />
            </div>
            <select
              value={srcFilter}
              onChange={(e) => setSrcFilter(e.target.value)}
              className="surface-subtle rounded-xl px-3 py-2 text-xs outline-none"
            >
              <option value="all">全部来源</option>
              <option value="starred">仅看星标收藏</option>
              <option value="screenshot">截图 OCR</option>
              <option value="youtube">YouTube 视频</option>
              <option value="web">网页文章</option>
              <option value="wordbook">订阅词书</option>
              <option value="manual">手动/批量</option>
            </select>
          </div>

          <div className="overflow-x-auto">
            <table className="w-full text-left text-xs">
              <thead className="text-muted border-b border-[var(--border-color)]">
                <tr>
                  <th className="py-2 pr-3">单词 / 音标</th>
                  <th className="py-2 px-3">释义与来源</th>
                  <th className="py-2 px-3">稳定度 / 保持率</th>
                  <th className="py-2 px-3">下次复习</th>
                  <th className="py-2 pl-3 text-right">操作</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[var(--border-color)]">
                {filteredCards.length === 0 ? (
                  <tr>
                    <td colSpan={5} className="py-8 text-center text-muted">
                      没有匹配的词条
                    </td>
                  </tr>
                ) : (
                  filteredCards.map((c) => {
                    const diffDays = (c.dueAtMs - now) / DAY_MS;
                    return (
                      <tr key={c.id} className="hover:bg-[var(--bg-subtle)]/50">
                        <td className="py-2.5 pr-3">
                          <div className="font-bold flex items-center gap-1.5">
                            {c.word}
                            {c.cefrLevel && <span className="text-[10px] badge-accent px-1.5 py-0.2 rounded">{c.cefrLevel}</span>}
                          </div>
                          <div className="text-[11px] font-mono text-muted">{c.phonetic || '—'}</div>
                        </td>
                        <td className="py-2.5 px-3 max-w-xs">
                          <div className="truncate font-medium">{c.meaning}</div>
                          <div className="text-[11px] text-muted truncate">{c.sourceLabel || c.sourceType}</div>
                        </td>
                        <td className="py-2.5 px-3 tabular-nums">
                          <span className="font-medium">{c.stability.toFixed(1)} 天</span>
                          <span className="text-[11px] text-muted ml-1">({calcCardRetention(c, now)}%)</span>
                        </td>
                        <td className="py-2.5 px-3 tabular-nums">
                          {diffDays <= 0 ? (
                            <span className="text-amber-600 font-semibold">现在到期</span>
                          ) : (
                            <span className="text-muted">{formatInterval(diffDays)}后</span>
                          )}
                        </td>
                        <td className="py-2.5 pl-3 text-right whitespace-nowrap">
                          <button
                            onClick={() => speakText(c.word, 'en-US', 1, serverUrl)}
                            className="p-1.5 rounded-lg surface-subtle mr-1"
                          >
                            <Volume2 className="w-3.5 h-3.5" />
                          </button>
                          <button
                            onClick={() => onToggleStar(c.id)}
                            className="p-1.5 rounded-lg surface-subtle mr-1"
                          >
                            <Star className={`w-3.5 h-3.5 ${c.starred ? 'text-amber-500 fill-amber-500' : ''}`} />
                          </button>
                          <button
                            onClick={() => onDeleteCard(c.id)}
                            className="p-1.5 rounded-lg surface-subtle text-red-500"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                          </button>
                        </td>
                      </tr>
                    );
                  })
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Word Books */}
      {subTab === 'books' && (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-4">
          {wordbooks.map((wb) => (
            <div key={wb.id} className="surface-card rounded-2xl p-5 flex flex-col justify-between gap-4">
              <div>
                <div className="flex items-center justify-between gap-2 mb-2">
                  <span
                    className="text-[11px] font-bold px-2.5 py-1 rounded-lg text-white"
                    style={{ backgroundColor: wb.color || '#0f6278' }}
                  >
                    {wb.targetExam} · {wb.cefrRange}
                  </span>
                  <span className="text-xs text-muted tabular-nums">{wb.count} 词</span>
                </div>
                <h3 className="font-bold text-base">{wb.title}</h3>
                <p className="text-xs text-muted mt-1 leading-relaxed">{wb.subtitle}</p>
              </div>
              <button
                onClick={() => {
                  const items: WorthyCandidate[] = (wb.words || []).map((w: any) => ({
                    ...w,
                    worthinessScore: 92,
                    zoneTag: 'exam_core',
                    sourceType: 'wordbook',
                    sourceLabel: wb.title,
                    selected: true,
                  }));
                  const added = onImportCandidates(items);
                  showToast(
                    added > 0 ? `已从「${wb.title}」导入 ${added} 个新词到记忆曲线！` : '该词书词条已全部在你的词库或熟词表中',
                    added > 0 ? 'success' : 'info'
                  );
                }}
                className="w-full btn-accent py-2.5 rounded-xl text-xs font-semibold inline-flex items-center justify-center gap-1.5"
              >
                <Sparkles className="w-3.5 h-3.5" /> 一键导入词书到记忆队列
              </button>
            </div>
          ))}
        </div>
      )}

      {/* Analytics */}
      {subTab === 'analytics' && (
        <div className="flex flex-col gap-4">
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
            <div className="surface-card rounded-2xl p-5">
              <h3 className="font-bold text-sm mb-1">未来 14 天 FSRS-5 复习负荷预测</h3>
              <p className="text-xs text-muted mb-3">根据当前稳定度分布预测每日到期词数</p>
              <div className="h-56">
                <canvas ref={workloadRef} />
              </div>
            </div>
            <div className="surface-card rounded-2xl p-5">
              <h3 className="font-bold text-sm mb-1">FSRS-5 幂律记忆曲线 vs 自然遗忘</h3>
              <p className="text-xs text-muted mb-3">目标保持率 {Math.round((state.profile.desiredRetention || 0.9) * 100)}%</p>
              <div className="h-56">
                <canvas ref={curveRef} />
              </div>
            </div>
          </div>

          <div className="surface-card rounded-2xl p-5">
            <h3 className="font-bold text-sm mb-1">近 84 天学习热力图</h3>
            <p className="text-xs text-muted mb-3">累计记录 {state.reviewLogs.length} 次有效记忆提取</p>
            <div className="flex flex-wrap gap-1.5">
              {heatmapDays.map((d) => {
                const bg =
                  d.count === 0
                    ? 'bg-[var(--bg-subtle)]'
                    : d.count < 5
                    ? 'bg-teal-500/35'
                    : d.count < 15
                    ? 'bg-teal-600/70'
                    : 'bg-teal-700';
                return (
                  <div
                    key={d.key}
                    title={`${d.key}: ${d.count} 次复习`}
                    className={`w-3.5 h-3.5 rounded-sm ${bg}`}
                  />
                );
              })}
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
