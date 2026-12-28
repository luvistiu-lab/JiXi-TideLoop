import React, { useEffect, useState } from 'react';

interface Props {
  tidePercent: number;
  dueCount: number;
  streakDays: number;
  onFinished: () => void;
}

export const TideSplashOverlay: React.FC<Props> = ({ tidePercent, dueCount, streakDays, onFinished }) => {
  const [exiting, setExiting] = useState(false);

  const dismiss = () => {
    if (exiting) return;
    setExiting(true);
    setTimeout(onFinished, 360);
  };

  useEffect(() => {
    const t = setTimeout(dismiss, 1950);
    return () => clearTimeout(t);
  }, []);

  const clamped = Math.max(25, Math.min(100, Math.round(tidePercent)));
  const isEbb = tidePercent < 35;
  const waterTop = isEbb ? '#D9A55A' : '#93ADC0';
  const waterMain = isEbb ? '#C48A3A' : '#7C96A8';
  const waterDeep = isEbb ? '#96631E' : '#476072';

  return (
    <div
      onClick={dismiss}
      className={`fixed inset-0 z-[100] flex flex-col items-center justify-center px-6 cursor-pointer select-none ${
        exiting ? 'splash-exit' : 'splash-enter'
      }`}
      style={{ background: 'linear-gradient(180deg, var(--bg-page) 0%, var(--bg-rail) 100%)' }}
    >
      <button
        type="button"
        onClick={(e) => {
          e.stopPropagation();
          dismiss();
        }}
        className="absolute top-5 right-5 surface-card px-3.5 py-1.5 rounded-full text-[11px] font-medium text-muted hover:opacity-85"
      >
        跳过
      </button>

      <div className="flex flex-col items-center gap-6">
        {/* 3D Animated Archway Monument */}
        <div className="splash-monument rounded-[44px] shadow-2xl overflow-hidden">
          <svg width="192" height="192" viewBox="0 0 100 100" aria-label="记汐 TideLoop">
            <defs>
              <clipPath id="sp-outer"><rect x="0" y="0" width="100" height="100" rx="22" ry="22" /></clipPath>
              <clipPath id="sp-inner"><path d="M 27.5 80 L 27.5 47 A 24 24 0 0 1 75.5 47 L 75.5 80 Z" /></clipPath>
              <linearGradient id="sp-water" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stopColor={waterMain} stopOpacity="0.68" />
                <stop offset="100%" stopColor={waterDeep} stopOpacity="0.92" />
              </linearGradient>
            </defs>
            <g clipPath="url(#sp-outer)">
              <rect x="0" y="0" width="100" height="100" fill="var(--arch-outer)" />
              <polygon points="0,0 66,0 0,58" fill="rgba(0,0,0,0.07)" className="splash-sun" />
              <path d="M 21.5 80 L 21.5 46 A 28.5 28.5 0 0 1 78.5 46 L 78.5 80 Z" fill="rgba(120, 102, 84, 0.25)" />
              <path d="M 27.5 80 L 27.5 47 A 24 24 0 0 1 75.5 47 L 75.5 80 Z" fill="var(--arch-inner)" />
              <g clipPath="url(#sp-inner)">
                <polygon points="34,20 77,20 77,80 26,65" fill="rgba(255,255,255,0.34)" className="splash-sun" />
                {[0, 1, 2, 3].map((i) => {
                  const stepH = 6.4;
                  const topY = 80 - stepH * (4 - i);
                  return (
                    <g key={i} className="splash-step" style={{ animationDelay: `${220 + i * 90}ms` }}>
                      <rect x="26" y={topY} width="51" height={stepH * 0.34 + 0.6} fill={waterTop} fillOpacity={0.86 - i * 0.04} />
                      <rect x="26" y={topY + stepH * 0.34} width="51" height={stepH * 0.66 + 0.8} fill={waterDeep} fillOpacity={0.74 + i * 0.05} />
                      <line x1="27" y1={topY + 0.6} x2="76" y2={topY + 0.6} stroke="rgba(255,255,255,0.45)" strokeWidth="0.9" />
                    </g>
                  );
                })}
                <g className="splash-tide-rise" style={{ ['--tide-target' as string]: `${Math.round((100 - clamped) * 0.34)}px` }}>
                  <g className="arch-wave-drift">
                    <path
                      d="M -20 50 Q 5 46 30 50 T 80 50 T 130 50 L 130 96 L -20 96 Z"
                      fill="url(#sp-water)"
                    />
                    <path
                      d="M -20 50 Q 5 46 30 50 T 80 50 T 130 50"
                      fill="none"
                      stroke="rgba(255,255,255,0.82)"
                      strokeWidth="1.6"
                    />
                  </g>
                </g>
              </g>
              <rect x="0" y="80" width="100" height="22" fill="url(#sp-water)" />
              <line x1="22" y1="80" x2="78" y2="80" stroke="rgba(255,255,255,0.45)" strokeWidth="1.2" />
            </g>
          </svg>
        </div>

        {/* Brand Lockup */}
        <div className="text-center flex flex-col items-center gap-2 splash-copy">
          <div className="text-[10px] tracking-[0.26em] font-semibold text-muted uppercase">
            Nordic Memory Architecture
          </div>
          <h1 className="font-editorial text-3xl sm:text-4xl font-bold tracking-tight">
            记汐 · TideLoop
          </h1>
          <div className="text-xs tracking-[0.25em] font-medium" style={{ color: 'var(--accent)' }}>
            潮汐有信 · 记忆留痕
          </div>
        </div>

        <div className="surface-card px-4 py-2 rounded-full flex items-center gap-2.5 text-[11px] font-medium tabular-nums splash-pill">
          <span className="font-semibold" style={{ color: isEbb ? 'var(--warn)' : 'var(--accent-deep)' }}>
            潮位 {Math.round(tidePercent)}%
          </span>
          <span className="opacity-35">·</span>
          <span>待复习 {dueCount} 词</span>
          <span className="opacity-35">·</span>
          <span className="text-muted">连汐 {streakDays} 天</span>
        </div>
      </div>

      <div className="absolute bottom-9 w-28 h-0.5 rounded-full overflow-hidden bg-[var(--border-color)]">
        <div className="h-full splash-bar rounded-full" style={{ backgroundColor: isEbb ? 'var(--warn)' : 'var(--accent-deep)' }} />
      </div>
    </div>
  );
};
