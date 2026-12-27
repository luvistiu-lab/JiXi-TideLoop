import React, { useEffect, useRef, useState } from 'react';
import {
  Camera, Clipboard, Crop, FileText, Globe, Image as ImageIcon,
  Monitor, Play, Plus, Search, Sparkles, Upload, Volume2, Youtube, Check, X
} from 'lucide-react';
import { AppState, MediaSegment, MediaSource, WorthyCandidate } from '../types';
import { apiJson } from '../lib/api';
import { speakText } from '../lib/audio';

interface Props {
  state: AppState;
  serverUrl: string;
  onImportCandidates: (items: WorthyCandidate[], mediaSource?: MediaSource) => number;
  onMarkKnownWord: (word: string) => void;
  onOpenInTheater: (media: MediaSource) => void;
  showToast: (msg: string, type?: 'info' | 'success' | 'warn' | 'danger') => void;
}

type CapTab = 'ocr' | 'media' | 'dict';

export const CaptureHub: React.FC<Props> = ({
  state,
  serverUrl,
  onImportCandidates,
  onMarkKnownWord,
  onOpenInTheater,
  showToast,
}) => {
  const [capTab, setCapTab] = useState<CapTab>('ocr');
  const [filterMode, setFilterMode] = useState<'i1' | 'exam' | 'all'>('i1');

  // OCR State
  const [ocrImageUrl, setOcrImageUrl] = useState<string>('');
  const [croppedDataUrl, setCroppedDataUrl] = useState<string>('');
  const [cropRect, setCropRect] = useState<{ x: number; y: number; w: number; h: number } | null>(null);
  const [isDraggingCrop, setIsDraggingCrop] = useState<boolean>(false);
  const cropStartRef = useRef<{ x: number; y: number } | null>(null);
  const imgRef = useRef<HTMLImageElement | null>(null);
  const [ocrLoading, setOcrLoading] = useState<boolean>(false);
  const [ocrText, setOcrText] = useState<string>('');
  const [ocrEngine, setOcrEngine] = useState<string>('');
  const [ocrEditMode, setOcrEditMode] = useState<boolean>(false);
  const [ocrWordTip, setOcrWordTip] = useState<any>(null);
  const [ocrCandidates, setOcrCandidates] = useState<WorthyCandidate[]>([]);

  // Media / YouTube / Web / Subtitle State
  const [mediaUrl, setMediaUrl] = useState<string>('');
  const [mediaTitle, setMediaTitle] = useState<string>('');
  const [mediaRawText, setMediaRawText] = useState<string>('');
  const [mediaLoading, setMediaLoading] = useState<boolean>(false);
  const [mediaSegments, setMediaSegments] = useState<MediaSegment[]>([]);
  const [mediaThumb, setMediaThumb] = useState<string>('');
  const [mediaCandidates, setMediaCandidates] = useState<WorthyCandidate[]>([]);

  // Dictionary & Batch State
  const [dictQuery, setDictQuery] = useState<string>('');
  const [dictResults, setDictResults] = useState<any[]>([]);
  const [dictLoading, setDictLoading] = useState<boolean>(false);
  const [batchText, setBatchText] = useState<string>('');

  const existingWords = state.cards.filter((c) => !c.deletedAtMs).map((c) => c.word.toLowerCase());

  // Global Ctrl+V Paste Image Listener
  useEffect(() => {
    const onPaste = (e: ClipboardEvent) => {
      const items = e.clipboardData?.items;
      if (!items) return;
      for (const item of items) {
        if (item.type.startsWith('image/')) {
          const file = item.getAsFile();
          if (!file) continue;
          const reader = new FileReader();
          reader.onload = () => {
            setCapTab('ocr');
            setOcrImageUrl(reader.result as string);
            setCroppedDataUrl('');
            setCropRect(null);
            showToast('已捕获剪贴板图片！可直接框选裁切或点击识别', 'success');
          };
          reader.readAsDataURL(file);
          break;
        }
      }
    };
    window.addEventListener('paste', onPaste);
    const generateSampleOcrPng = () => {
    const canvas = document.createElement('canvas');
    canvas.width = 960;
    canvas.height = 280;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.fillStyle = '#0f2330';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = '#7ee8fa';
    ctx.font = 'bold 20px sans-serif';
    ctx.fillText('DESIGN ENGINEERING KEYNOTE [08:14]', 36, 48);
    ctx.fillStyle = '#ffffff';
    ctx.font = 'bold 28px sans-serif';
    ctx.fillText('Deliberate iteration eliminates subtle bottlenecks', 36, 112);
    ctx.fillText('and mitigates cognitive latency in daily workflows.', 36, 158);
    ctx.fillStyle = '#a3c0d1';
    ctx.font = '22px sans-serif';
    ctx.fillText('Pragmatic teams never take resilient architecture for granted.', 36, 220);
    setOcrImageUrl(canvas.toDataURL('image/png'));
    setCroppedDataUrl('');
    setCropRect(null);
    showToast('已生成高清 PNG 截图样本，点击下方按钮体验真 RapidOCR 识别', 'info');
  };

  const handleOcrWordClick = async (rawTok: string) => {
    const clean = rawTok.replace(/^[^a-zA-Z]+|[^a-zA-Z'-]+$/g, '').toLowerCase();
    if (clean.length < 2) return;
    speakText(clean, 'en-US', 1, serverUrl);
    try {
      const info = await apiJson<any>(serverUrl, `/v1/dictionary/lookup?word=${encodeURIComponent(clean)}`);
      setOcrWordTip({ ...info, sentence: ocrText.slice(0, 200) });
    } catch {
      setOcrWordTip({ word: clean, meaning: '离线点词', sentence: ocrText.slice(0, 200) });
    }
  };

  return () => window.removeEventListener('paste', onPaste);
  }, [showToast]);

  const handleScreenSnip = async () => {
    try {
      const res = await apiJson<{ imageDataUrl: string }>(serverUrl, '/v1/capture/screen');
      setOcrImageUrl(res.imageDataUrl);
      setCroppedDataUrl('');
      setCropRect(null);
      showToast('已截取当前电脑屏幕！可拖动鼠标框选区域或直接识别', 'success');
    } catch (e: any) {
      showToast(`截屏失败：${e.message}（请确保本地服务正在运行）`, 'danger');
    }
  };

  const handleImageUpload = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      setOcrImageUrl(reader.result as string);
      setCroppedDataUrl('');
      setCropRect(null);
    };
    reader.readAsDataURL(file);
  };

  const applyCrop = () => {
    if (!cropRect || !imgRef.current || cropRect.w < 10 || cropRect.h < 10) return;
    const img = imgRef.current;
    const scaleX = img.naturalWidth / img.clientWidth;
    const scaleY = img.naturalHeight / img.clientHeight;
    const canvas = document.createElement('canvas');
    canvas.width = Math.round(cropRect.w * scaleX);
    canvas.height = Math.round(cropRect.h * scaleY);
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.drawImage(
      img,
      Math.round(cropRect.x * scaleX),
      Math.round(cropRect.y * scaleY),
      canvas.width,
      canvas.height,
      0,
      0,
      canvas.width,
      canvas.height
    );
    setCroppedDataUrl(canvas.toDataURL('image/png'));
    showToast('已应用局部裁切区域，识别精准度更高', 'info');
  };

  const runOcrExtract = async () => {
    const targetImg = croppedDataUrl || ocrImageUrl;
    if (!targetImg) return;
    setOcrLoading(true);
    try {
      const res = await apiJson<{
        recognizedText: string;
        candidates: WorthyCandidate[];
        engine: string;
        warning?: string;
      }>(serverUrl, '/v1/capture/ocr', {
        method: 'POST',
        body: JSON.stringify({
          imageDataUrl: targetImg,
          sourceLabel: '截图 OCR',
          userCefr: state.profile.cefrLevel,
          targetExam: state.profile.targetExam,
          knownWords: state.profile.knownWords,
          existingWords,
          filterMode,
          byok: state.aiConfig.apiKey ? state.aiConfig : undefined,
        }),
      });
      setOcrText(res.recognizedText || '');
      setOcrEngine(res.engine || '');
      const list = (res.candidates || []).map((c) => ({ ...c, selected: !c.inVault }));
      setOcrCandidates(list);
      if (res.warning) showToast(res.warning, 'warn');
      else showToast(`OCR 识别完成 (${res.engine})，发现 ${list.length} 个值得学习的词汇`, 'success');
    } catch (e: any) {
      showToast(`OCR 识别出错：${e.message}`, 'danger');
    } finally {
      setOcrLoading(false);
    }
  };

  const runMediaExtract = async (overrideText?: string, overrideUrl?: string, overrideTitle?: string) => {
    const url = (overrideUrl !== undefined ? overrideUrl : mediaUrl).trim();
    const raw = (overrideText !== undefined ? overrideText : mediaRawText).trim();
    const title = (overrideTitle !== undefined ? overrideTitle : mediaTitle).trim();
    if (!url && !raw) {
      return showToast('请输入 YouTube / B站 / 外刊链接，或粘贴文本/字幕', 'warn');
    }
    setMediaLoading(true);
    try {
      const res = await apiJson<{
        title: string;
        sourceType: string;
        sourceUrl: string;
        thumbnailUrl: string;
        fullText: string;
        segments: MediaSegment[];
        candidates: WorthyCandidate[];
        warning?: string;
      }>(serverUrl, '/v1/capture/extract', {
        method: 'POST',
        body: JSON.stringify({
          url,
          title,
          rawText: raw,
          userCefr: state.profile.cefrLevel,
          targetExam: state.profile.targetExam,
          knownWords: state.profile.knownWords,
          existingWords,
          filterMode,
          byok: state.aiConfig.apiKey ? state.aiConfig : undefined,
        }),
      });
      if (res.title && !title) setMediaTitle(res.title);
      if (res.fullText && !raw) setMediaRawText(res.fullText);
      setMediaSegments(res.segments || []);
      setMediaThumb(res.thumbnailUrl || '');
      const list = (res.candidates || []).map((c) => ({ ...c, selected: !c.inVault }));
      setMediaCandidates(list);
      if (res.warning) showToast(res.warning, 'warn');
      else showToast(`智能分析完成！筛选出 ${list.length} 个高价值生词/习语`, 'success');
    } catch (e: any) {
      showToast(`提取失败：${e.message}`, 'danger');
    } finally {
      setMediaLoading(false);
    }
  };

  const handleSubtitleFile = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => {
      const content = reader.result as string;
      setMediaTitle(file.name.replace(/\.[^.]+$/, ''));
      setMediaRawText(content);
      showToast(`已载入字幕/文本文件：${file.name}`, 'info');
    };
    reader.readAsText(file);
  };

  const saveMediaToTheater = () => {
    const now = Date.now();
    const src: MediaSource = {
      id: 'media_' + now,
      title: mediaTitle || '导入视听素材',
      sourceType: mediaUrl.toLowerCase().includes('youtu') ? 'youtube' : 'web',
      sourceUrl: mediaUrl,
      thumbnailUrl: mediaThumb,
      fullText: mediaRawText,
      segments:
        mediaSegments.length > 0
          ? mediaSegments
          : [{ start: 0, end: 10, en: mediaRawText.slice(0, 600), zh: '' }],
      worthyWords: mediaCandidates,
      cefrAvg: state.profile.cefrLevel,
      createdAtMs: now,
      updatedAtMs: now,
    };
    onOpenInTheater(src);
  };

  const runDictSearch = async (e?: React.FormEvent) => {
    if (e) e.preventDefault();
    if (!dictQuery.trim()) return;
    setDictLoading(true);
    try {
      const res = await apiJson<{ results: any[] }>(
        serverUrl,
        `/v1/dictionary/search?q=${encodeURIComponent(dictQuery.trim())}`
      );
      setDictResults(res.results || []);
    } catch (err: any) {
      showToast(`查词失败：${err.message}`, 'warn');
    } finally {
      setDictLoading(false);
    }
  };

  const importBatchLines = () => {
    const lines = batchText.split(/\r?\n/).map((l) => l.trim()).filter(Boolean);
    const items: WorthyCandidate[] = [];
    for (const line of lines) {
      const parts = line.includes('|') ? line.split('|') : line.includes('\t') ? line.split('\t') : line.split(',');
      if (parts.length >= 2) {
        items.push({
          word: parts[0].trim(),
          meaning: parts[1].trim(),
          sentence: (parts[2] || '').trim(),
          cefrLevel: 'B2',
          worthinessScore: 80,
          zoneTag: 'golden_i1',
          sourceType: 'manual',
          sourceLabel: '批量导入',
          selected: true,
        });
      }
    }
    const added = onImportCandidates(items);
    showToast(added > 0 ? `成功导入 ${added} 个新词条` : '未检测到新的有效词条', added > 0 ? 'success' : 'warn');
    if (added > 0) setBatchText('');
  };

  const zoneBadge = (zone: WorthyCandidate['zoneTag']) => {
    if (zone === 'golden_i1') return <span className="text-[10px] px-2 py-0.5 rounded-full bg-emerald-500/15 text-emerald-700 font-semibold">黄金 i+1</span>;
    if (zone === 'exam_core') return <span className="text-[10px] px-2 py-0.5 rounded-full bg-amber-500/15 text-amber-700 font-semibold">考纲核心</span>;
    if (zone === 'stretch') return <span className="text-[10px] px-2 py-0.5 rounded-full bg-purple-500/15 text-purple-700 font-semibold">高阶拔高</span>;
    return <span className="text-[10px] px-2 py-0.5 rounded-full surface-subtle text-muted">基础巩固</span>;
  };

  const renderCandidatePanel = (
    list: WorthyCandidate[],
    setList: React.Dispatch<React.SetStateAction<WorthyCandidate[]>>
  ) => {
    const selectedCount = list.filter((x) => x.selected).length;
    const generateSampleOcrPng = () => {
    const canvas = document.createElement('canvas');
    canvas.width = 960;
    canvas.height = 280;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.fillStyle = '#0f2330';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = '#7ee8fa';
    ctx.font = 'bold 20px sans-serif';
    ctx.fillText('DESIGN ENGINEERING KEYNOTE [08:14]', 36, 48);
    ctx.fillStyle = '#ffffff';
    ctx.font = 'bold 28px sans-serif';
    ctx.fillText('Deliberate iteration eliminates subtle bottlenecks', 36, 112);
    ctx.fillText('and mitigates cognitive latency in daily workflows.', 36, 158);
    ctx.fillStyle = '#a3c0d1';
    ctx.font = '22px sans-serif';
    ctx.fillText('Pragmatic teams never take resilient architecture for granted.', 36, 220);
    setOcrImageUrl(canvas.toDataURL('image/png'));
    setCroppedDataUrl('');
    setCropRect(null);
    showToast('已生成高清 PNG 截图样本，点击下方按钮体验真 RapidOCR 识别', 'info');
  };

  const handleOcrWordClick = async (rawTok: string) => {
    const clean = rawTok.replace(/^[^a-zA-Z]+|[^a-zA-Z'-]+$/g, '').toLowerCase();
    if (clean.length < 2) return;
    speakText(clean, 'en-US', 1, serverUrl);
    try {
      const info = await apiJson<any>(serverUrl, `/v1/dictionary/lookup?word=${encodeURIComponent(clean)}`);
      setOcrWordTip({ ...info, sentence: ocrText.slice(0, 200) });
    } catch {
      setOcrWordTip({ word: clean, meaning: '离线点词', sentence: ocrText.slice(0, 200) });
    }
  };

  return (
      <div className="flex flex-col gap-3 h-full">
        <div className="flex items-center justify-between gap-2">
          <span className="text-xs font-semibold">智能识别候选词 ({list.length})</span>
          {list.length > 0 && (
            <button
              onClick={() => {
                const allSel = selectedCount === list.length;
                setList((prev) => prev.map((x) => ({ ...x, selected: !allSel })));
              }}
              className="text-[11px] text-[var(--accent)] font-medium"
            >
              {selectedCount === list.length ? '取消全选' : '全选'}
            </button>
          )}
        </div>

        <div className="flex-1 max-h-[420px] overflow-y-auto flex flex-col gap-2 pr-1">
          {list.length === 0 ? (
            <div className="surface-subtle rounded-2xl p-8 text-center text-xs text-muted my-auto">
              上传图片/截屏，或输入视频链接与文本后，系统将基于你的 <strong>{state.profile.cefrLevel}</strong> 水平自动筛选最值得学习的单词与短语。
            </div>
          ) : (
            list.map((item, idx) => (
              <div
                key={item.word + idx}
                className={`surface-subtle rounded-xl p-3 flex items-start gap-2.5 transition ${
                  item.inVault ? 'opacity-60' : ''
                }`}
              >
                <input
                  type="checkbox"
                  checked={!!item.selected}
                  onChange={(e) =>
                    setList((prev) =>
                      prev.map((x, i) => (i === idx ? { ...x, selected: e.target.checked } : x))
                    )
                  }
                  className="mt-1 accent-[var(--accent)]"
                />
                <div className="flex-1 min-w-0">
                  <div className="flex flex-wrap items-center justify-between gap-1.5">
                    <div className="flex items-center gap-1.5 flex-wrap">
                      <span className="font-bold text-sm">{item.word}</span>
                      {item.phonetic && <span className="text-[11px] font-mono text-muted">{item.phonetic}</span>}
                      <span className="text-[10px] px-1.5 py-0.5 rounded badge-accent font-semibold">{item.cefrLevel}</span>
                      {zoneBadge(item.zoneTag)}
                    </div>
                    <div className="flex items-center gap-1.5">
                      <span className="text-[11px] font-bold text-[var(--accent)] tabular-nums">
                        推荐度 {item.worthinessScore}
                      </span>
                      <button
                        onClick={() => speakText(item.word, 'en-US', 1, serverUrl)}
                        className="p-1 rounded surface-card hover:opacity-80"
                      >
                        <Volume2 className="w-3 h-3" />
                      </button>
                      <button
                        onClick={() => {
                          onMarkKnownWord(item.word);
                          setList((prev) => prev.filter((_, i) => i !== idx));
                        }}
                        className="text-[10px] px-1.5 py-0.5 rounded surface-card text-muted hover:text-red-500"
                        title="我已认识，以后不再推荐"
                      >
                        太简单
                      </button>
                    </div>
                  </div>
                  <div className="text-xs font-medium mt-1">{item.meaning}</div>
                  {item.sentence && <p className="text-[11px] text-muted mt-1 line-clamp-2">{item.sentence}</p>}
                  {item.recommendReason && (
                    <div className="text-[10px] text-muted mt-1">匹配依据：{item.recommendReason}</div>
                  )}
                </div>
              </div>
            ))
          )}
        </div>

        {list.length > 0 && (
          <button
            disabled={selectedCount === 0}
            onClick={() => {
              const n = onImportCandidates(list.filter((x) => x.selected));
              showToast(n > 0 ? `已将 ${n} 个高价值词条加入 FSRS-5 记忆队列` : '所选词条已存在于词库中', n > 0 ? 'success' : 'info');
            }}
            className="w-full btn-accent py-2.5 rounded-xl text-xs font-semibold disabled:opacity-50"
          >
            导入已选的 {selectedCount} 个词条到记忆曲线
          </button>
        )}
      </div>
    );
  };

  const generateSampleOcrPng = () => {
    const canvas = document.createElement('canvas');
    canvas.width = 960;
    canvas.height = 280;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.fillStyle = '#0f2330';
    ctx.fillRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = '#7ee8fa';
    ctx.font = 'bold 20px sans-serif';
    ctx.fillText('DESIGN ENGINEERING KEYNOTE [08:14]', 36, 48);
    ctx.fillStyle = '#ffffff';
    ctx.font = 'bold 28px sans-serif';
    ctx.fillText('Deliberate iteration eliminates subtle bottlenecks', 36, 112);
    ctx.fillText('and mitigates cognitive latency in daily workflows.', 36, 158);
    ctx.fillStyle = '#a3c0d1';
    ctx.font = '22px sans-serif';
    ctx.fillText('Pragmatic teams never take resilient architecture for granted.', 36, 220);
    setOcrImageUrl(canvas.toDataURL('image/png'));
    setCroppedDataUrl('');
    setCropRect(null);
    showToast('已生成高清 PNG 截图样本，点击下方按钮体验真 RapidOCR 识别', 'info');
  };

  const handleOcrWordClick = async (rawTok: string) => {
    const clean = rawTok.replace(/^[^a-zA-Z]+|[^a-zA-Z'-]+$/g, '').toLowerCase();
    if (clean.length < 2) return;
    speakText(clean, 'en-US', 1, serverUrl);
    try {
      const info = await apiJson<any>(serverUrl, `/v1/dictionary/lookup?word=${encodeURIComponent(clean)}`);
      setOcrWordTip({ ...info, sentence: ocrText.slice(0, 200) });
    } catch {
      setOcrWordTip({ word: clean, meaning: '离线点词', sentence: ocrText.slice(0, 200) });
    }
  };

  return (
    <div className="flex flex-col gap-4 fade-in">
      {/* Personalization Filter Header */}
      <div className="surface-card rounded-2xl p-3.5 sm:p-4 flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2.5">
          <Sparkles className="w-4 h-4 text-[var(--accent)]" />
          <div className="text-xs">
            <span className="font-semibold">个性化 i+1 提词引擎</span>
            <span className="text-muted ml-2">
              当前水平：<strong className="text-[var(--text-primary)]">{state.profile.cefrLevel}</strong> · 目标考试：
              <strong className="text-[var(--text-primary)]">{state.profile.targetExam}</strong> · 已过滤 {state.profile.knownWords.length} 个熟词
            </span>
          </div>
        </div>
        <div className="flex items-center gap-1.5">
          {(
            [
              ['i1', '黄金 i+1 推荐'],
              ['exam', '考纲核心优先'],
              ['all', '显示全部词汇'],
            ] as ['i1' | 'exam' | 'all', string][]
          ).map(([m, label]) => (
            <button
              key={m}
              onClick={() => setFilterMode(m)}
              className={`px-2.5 py-1 rounded-lg text-[11px] font-semibold transition ${
                filterMode === m ? 'btn-accent' : 'surface-subtle text-muted'
              }`}
            >
              {label}
            </button>
          ))}
        </div>
      </div>

      {/* Sub-navigation */}
      <div className="flex flex-wrap gap-2">
        {(
          [
            ['ocr', '截图 / 拍照 OCR 提词', ImageIcon],
            ['media', 'YouTube / B站 / 外刊 / 字幕', Youtube],
            ['dict', '实时查词 & 批量导入', Search],
          ] as [CapTab, string, any][]
        ).map(([k, label, Icon]) => (
          <button
            key={k}
            onClick={() => setCapTab(k)}
            className={`px-4 py-2.5 rounded-xl text-xs font-semibold inline-flex items-center gap-2 transition ${
              capTab === k ? 'btn-accent' : 'surface-card text-muted hover:opacity-85'
            }`}
          >
            <Icon className="w-4 h-4" />
            <span>{label}</span>
          </button>
        ))}
      </div>

      {/* TAB A: OCR */}
      {capTab === 'ocr' && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div className="surface-card rounded-2xl p-4 sm:p-5 flex flex-col gap-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="font-bold text-sm">1. 导入截图 / 拍照 / 桌面截屏</h3>
              <div className="flex flex-wrap gap-1.5">
                <button
                  onClick={handleScreenSnip}
                  className="btn-accent px-2.5 py-1.5 rounded-lg text-[11px] font-semibold inline-flex items-center gap-1"
                >
                  <Monitor className="w-3.5 h-3.5" /> 一键截取电脑屏幕
                </button>
                <label className="surface-subtle px-2.5 py-1.5 rounded-lg text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer">
                  <Upload className="w-3.5 h-3.5" /> 选图 / 拍照
                  <input type="file" accept="image/*" capture="environment" onChange={handleImageUpload} className="hidden" />
                </label>
              </div>
            </div>

            {!ocrImageUrl ? (
              <div
                onDragOver={(e) => e.preventDefault()}
                onDrop={(e) => {
                  e.preventDefault();
                  const file = e.dataTransfer.files?.[0];
                  if (file && file.type.startsWith('image/')) {
                    const reader = new FileReader();
                    reader.onload = () => {
                      setOcrImageUrl(reader.result as string);
                      setCroppedDataUrl('');
                      setCropRect(null);
                    };
                    reader.readAsDataURL(file);
                  }
                }}
                className="surface-subtle rounded-2xl p-8 text-center flex flex-col items-center gap-2.5 border-dashed border-2 border-[var(--border-color)]"
              >
                <Camera className="w-8 h-8 text-[var(--accent)]" />
                <p className="text-xs font-medium">
                  拖入图片、按 <kbd className="px-1.5 py-0.5 rounded surface-card">Ctrl+V</kbd> 粘贴截图，或点击上方「一键截取电脑屏幕」
                </p>
                <p className="text-[11px] text-muted">内置本地 RapidOCR 神经网络引擎，无需联网或密钥即可高精度识别</p>
                <button
                  onClick={generateSampleOcrPng}
                  className="badge-accent px-3 py-1.5 rounded-lg text-[11px] font-semibold mt-1"
                >
                  生成高清英文截图样本体验本地真 OCR
                </button>
              </div>
            ) : (
              <div className="flex flex-col gap-2.5">
                <div className="flex items-center justify-between text-[11px] text-muted">
                  <span className="inline-flex items-center gap-1">
                    <Crop className="w-3.5 h-3.5" /> 在图片上拖动鼠标可框选局部区域
                  </span>
                  <div className="flex gap-2">
                    {cropRect && cropRect.w > 10 && (
                      <button onClick={applyCrop} className="text-emerald-600 font-semibold inline-flex items-center gap-0.5">
                        <Check className="w-3 h-3" /> 应用裁切
                      </button>
                    )}
                    {croppedDataUrl && (
                      <button
                        onClick={() => {
                          setCroppedDataUrl('');
                          setCropRect(null);
                        }}
                        className="text-amber-600 font-semibold"
                      >
                        还原原图
                      </button>
                    )}
                    <button
                      onClick={() => {
                        setOcrImageUrl('');
                        setCroppedDataUrl('');
                        setCropRect(null);
                      }}
                      className="text-red-500 inline-flex items-center gap-0.5"
                    >
                      <X className="w-3 h-3" /> 清除
                    </button>
                  </div>
                </div>

                <div
                  className="relative rounded-xl overflow-hidden border border-[var(--border-color)] select-none bg-black/5"
                  onMouseDown={(e) => {
                    if (croppedDataUrl) return;
                    const rect = e.currentTarget.getBoundingClientRect();
                    cropStartRef.current = { x: e.clientX - rect.left, y: e.clientY - rect.top };
                    setIsDraggingCrop(true);
                  }}
                  onMouseMove={(e) => {
                    if (!isDraggingCrop || !cropStartRef.current) return;
                    const rect = e.currentTarget.getBoundingClientRect();
                    const cx = Math.max(0, Math.min(rect.width, e.clientX - rect.left));
                    const cy = Math.max(0, Math.min(rect.height, e.clientY - rect.top));
                    setCropRect({
                      x: Math.min(cropStartRef.current.x, cx),
                      y: Math.min(cropStartRef.current.y, cy),
                      w: Math.abs(cx - cropStartRef.current.x),
                      h: Math.abs(cy - cropStartRef.current.y),
                    });
                  }}
                  onMouseUp={() => setIsDraggingCrop(false)}
                >
                  <img
                    ref={imgRef}
                    src={croppedDataUrl || ocrImageUrl}
                    alt="OCR Preview"
                    draggable={false}
                    className="w-full max-h-64 object-contain mx-auto"
                  />
                  {!croppedDataUrl && cropRect && cropRect.w > 4 && (
                    <div
                      className="absolute border-2 border-[var(--accent)] bg-[var(--accent)]/15 pointer-events-none"
                      style={{ left: cropRect.x, top: cropRect.y, width: cropRect.w, height: cropRect.h }}
                    />
                  )}
                </div>

                <button
                  onClick={runOcrExtract}
                  disabled={ocrLoading}
                  className="w-full btn-accent py-2.5 rounded-xl text-xs font-semibold"
                >
                  {ocrLoading ? '正在执行本地 OCR 识别与 i+1 词频分析...' : '识别图片文字并智能提取生词'}
                </button>
              </div>
            )}

            {ocrText && (
              <div className="flex flex-col gap-2 mt-1">
                <div className="flex items-center justify-between text-[11px] text-muted">
                  <span>识别文本 ({ocrEngine})</span>
                  <button
                    onClick={() => setOcrEditMode((v) => !v)}
                    className="text-[var(--accent)] font-semibold"
                  >
                    {ocrEditMode ? '切换为点词查词视图' : '切换为编辑文本视图'}
                  </button>
                </div>
                {ocrEditMode ? (
                  <textarea
                    value={ocrText}
                    onChange={(e) => setOcrText(e.target.value)}
                    rows={3}
                    className="surface-subtle rounded-xl p-2.5 text-xs outline-none w-full"
                  />
                ) : (
                  <div className="surface-subtle rounded-xl p-3 text-xs leading-relaxed">
                    {ocrText.split(/(\s+)/).map((tok, i) =>
                      tok.trim() ? (
                        <span
                          key={i}
                          onClick={() => handleOcrWordClick(tok)}
                          className="cursor-pointer rounded px-0.5 hover:bg-[var(--accent)]/20"
                        >
                          {tok}
                        </span>
                      ) : (
                        <span key={i}>{tok}</span>
                      )
                    )}
                  </div>
                )}
                {ocrWordTip && (
                  <div className="surface-subtle border border-[var(--accent)] rounded-xl p-2.5 flex items-center justify-between gap-2 text-xs">
                    <div className="min-w-0">
                      <strong>{ocrWordTip.word}</strong>{' '}
                      <span className="font-mono text-muted">{ocrWordTip.phonetic}</span>
                      <div className="text-[var(--accent)] truncate">{ocrWordTip.meaning}</div>
                    </div>
                    <button
                      onClick={() => {
                        const n = onImportCandidates([{ ...ocrWordTip, worthinessScore: 88, zoneTag: 'golden_i1', sourceType: 'screenshot', sourceLabel: 'OCR 点词', selected: true }]);
                        showToast(n > 0 ? `已收录「${ocrWordTip.word}」` : '已在词库中', n > 0 ? 'success' : 'info');
                      }}
                      className="btn-accent px-2.5 py-1 rounded-lg text-[11px] font-semibold shrink-0"
                    >
                      + 收录
                    </button>
                  </div>
                )}
              </div>
            )}
          </div>

          <div className="surface-card rounded-2xl p-4 sm:p-5">
            {renderCandidatePanel(ocrCandidates, setOcrCandidates)}
          </div>
        </div>
      )}

      {/* TAB B: YouTube / Bilibili / Web / Subtitles */}
      {capTab === 'media' && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div className="surface-card rounded-2xl p-4 sm:p-5 flex flex-col gap-3">
            <div className="flex flex-wrap items-center justify-between gap-2">
              <h3 className="font-bold text-sm">1. 视频链接 / 网页外刊 / 字幕文件</h3>
              <label className="surface-subtle px-2.5 py-1.5 rounded-lg text-[11px] font-semibold inline-flex items-center gap-1 cursor-pointer">
                <FileText className="w-3.5 h-3.5" /> 导入 .SRT/.VTT/.ASS
                <input type="file" accept=".srt,.vtt,.ass,.txt" onChange={handleSubtitleFile} className="hidden" />
              </label>
            </div>

            <input
              value={mediaUrl}
              onChange={(e) => setMediaUrl(e.target.value)}
              placeholder="粘贴 YouTube / B站 / TED / 英文外刊 URL（自动抓取字幕与正文）"
              className="surface-subtle rounded-xl px-3.5 py-2.5 text-xs outline-none w-full"
            />
            <input
              value={mediaTitle}
              onChange={(e) => setMediaTitle(e.target.value)}
              placeholder="素材标题（可选，自动识别）"
              className="surface-subtle rounded-xl px-3.5 py-2.5 text-xs outline-none w-full"
            />
            <textarea
              value={mediaRawText}
              onChange={(e) => setMediaRawText(e.target.value)}
              rows={6}
              placeholder="或者直接在此粘贴字幕文本 / 英文段落（支持 SRT 时间轴格式）..."
              className="surface-subtle rounded-xl p-3 text-xs outline-none w-full leading-relaxed"
            />

            <div className="flex flex-wrap items-center gap-2">
              <button
                onClick={() => runMediaExtract()}
                disabled={mediaLoading}
                className="flex-1 btn-accent py-2.5 rounded-xl text-xs font-semibold"
              >
                {mediaLoading ? '正在抓取并分析 i+1 词汇...' : '自动识别值得学习的单词与习语'}
              </button>
              {(mediaSegments.length > 0 || mediaRawText.trim()) && (
                <button
                  onClick={saveMediaToTheater}
                  className="surface-subtle px-3.5 py-2.5 rounded-xl text-xs font-semibold inline-flex items-center gap-1.5 text-[var(--accent)]"
                >
                  <Play className="w-3.5 h-3.5" /> 在视听剧场精读
                </button>
              )}
            </div>

            <div className="flex flex-wrap items-center gap-2 pt-1 text-[11px]">
              <span className="text-muted">快速体验样本：</span>
              <button
                onClick={() => {
                  const t = 'Cognitive science reveals that passive rereading creates an illusion of competence. To consolidate memory, your brain needs deliberate retrieval before forgetting becomes imminent.';
                  setMediaTitle('TED-Ed · 记忆科学样本');
                  setMediaRawText(t);
                  runMediaExtract(t, '', 'TED-Ed · 记忆科学样本');
                }}
                className="badge-accent px-2.5 py-1 rounded-lg font-medium"
              >
                TED 演讲样本
              </button>
              <button
                onClick={() => {
                  const t = 'When teams cut corners on latency, users abandon the workflow. Pragmatic engineers pinpoint the real bottleneck and iterate from scratch.';
                  setMediaTitle('Silicon Valley 工程分享');
                  setMediaRawText(t);
                  runMediaExtract(t, '', 'Silicon Valley 工程分享');
                }}
                className="badge-accent px-2.5 py-1 rounded-lg font-medium"
              >
                科技工程样本
              </button>
            </div>
          </div>

          <div className="surface-card rounded-2xl p-4 sm:p-5">
            {renderCandidatePanel(mediaCandidates, setMediaCandidates)}
          </div>
        </div>
      )}

      {/* TAB C: Dictionary & Batch */}
      {capTab === 'dict' && (
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
          <div className="surface-card rounded-2xl p-4 sm:p-5 flex flex-col gap-3">
            <h3 className="font-bold text-sm">双语权威词典即时查词</h3>
            <form onSubmit={runDictSearch} className="flex gap-2">
              <input
                value={dictQuery}
                onChange={(e) => setDictQuery(e.target.value)}
                placeholder="输入英文单词或中文词义..."
                className="surface-subtle rounded-xl px-3.5 py-2.5 text-xs outline-none flex-1"
              />
              <button type="submit" disabled={dictLoading} className="btn-accent px-4 py-2.5 rounded-xl text-xs font-semibold">
                {dictLoading ? '查询中...' : '查询'}
              </button>
            </form>

            <div className="flex flex-col gap-2 max-h-[380px] overflow-y-auto">
              {dictResults.map((d, idx) => (
                <div key={d.word + idx} className="surface-subtle rounded-xl p-3.5 flex flex-col gap-1.5">
                  <div className="flex items-center justify-between gap-2">
                    <div className="flex items-center gap-2">
                      <span className="font-bold text-sm">{d.word}</span>
                      <span className="text-xs font-mono text-muted">{d.phonetic}</span>
                      {d.cefrLevel && <span className="text-[10px] px-1.5 py-0.5 rounded badge-accent">{d.cefrLevel}</span>}
                    </div>
                    <div className="flex items-center gap-1.5">
                      <button
                        onClick={() => speakText(d.word, 'en-US', 1, serverUrl)}
                        className="p-1.5 rounded-lg surface-card"
                      >
                        <Volume2 className="w-3.5 h-3.5" />
                      </button>
                      <button
                        onClick={() => {
                          const n = onImportCandidates([{ ...d, worthinessScore: 90, zoneTag: 'golden_i1', sourceType: 'manual', sourceLabel: '词典查词', selected: true }]);
                          showToast(n > 0 ? `已将「${d.word}」加入词库` : `「${d.word}」已在词库中`, n > 0 ? 'success' : 'info');
                        }}
                        className="btn-accent px-2.5 py-1 rounded-lg text-[11px] font-semibold inline-flex items-center gap-1"
                      >
                        <Plus className="w-3 h-3" /> 收录
                      </button>
                    </div>
                  </div>
                  <div className="text-xs font-medium">{d.meaning}</div>
                  {d.sentence && <p className="text-[11px] text-muted">{d.sentence}</p>}
                  {d.sentenceZh && <p className="text-[11px] text-muted">{d.sentenceZh}</p>}
                </div>
              ))}
            </div>
          </div>

          <div className="surface-card rounded-2xl p-4 sm:p-5 flex flex-col gap-3">
            <h3 className="font-bold text-sm">批量导入 (Anki / TSV / CSV)</h3>
            <p className="text-xs text-muted">每行一条，支持「单词 | 释义 | 例句」或制表符分隔。</p>
            <textarea
              value={batchText}
              onChange={(e) => setBatchText(e.target.value)}
              rows={9}
              placeholder={'ephemeral | 短暂的；转瞬即逝的 | Viral trends are ephemeral.\npragmatic | 务实的 | Take a pragmatic approach.'}
              className="surface-subtle rounded-xl p-3 text-xs font-mono outline-none w-full"
            />
            <button onClick={importBatchLines} className="btn-accent py-2.5 rounded-xl text-xs font-semibold">
              解析并批量导入到记忆曲线
            </button>
          </div>
        </div>
      )}
    </div>
  );
};
