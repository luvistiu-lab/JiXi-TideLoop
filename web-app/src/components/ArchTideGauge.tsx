import React from 'react';

interface Props {
  percent: number;
  size?: number;
  className?: string;
}

/**
 * Signature #10 3D Nordic Architectural Archway & 4-Step Tide Water Gauge
 * with recessed jamb thickness, dual-tone steps, sunlight beam, and breathing wave.
 */
export const ArchTideGauge: React.FC<Props> = ({ percent, size = 64, className = '' }) => {
  const clamped = Math.max(0, Math.min(100, Math.round(percent)));
  const isEbb = clamped < 35;
  const waterTop = isEbb ? '#D5A158' : '#8CA6B8';
  const waterMain = isEbb ? '#C48A3A' : '#7C96A8';
  const waterDeep = isEbb ? '#9C6923' : '#4F6779';
  const waterHeight = 42 * (clamped / 100);
  const surfaceY = 80 - waterHeight;
  const uid = isEbb ? 'ebb' : 'high';

  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 100 100"
      className={`shrink-0 ${className}`}
      aria-label={`潮汐水位 ${clamped}%`}
    >
      <defs>
        <clipPath id="tide-outer-clip">
          <rect x="0" y="0" width="100" height="100" rx="22" ry="22" />
        </clipPath>
        <clipPath id="tide-inner-clip">
          <path d="M 27.5 80 L 27.5 47 A 24 24 0 0 1 75.5 47 L 75.5 80 Z" />
        </clipPath>
        <linearGradient id={`tide-water-${uid}`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={waterMain} stopOpacity="0.62" />
          <stop offset="100%" stopColor={waterDeep} stopOpacity="0.90" />
        </linearGradient>
      </defs>

      <g clipPath="url(#tide-outer-clip)">
        {/* Outer Sandstone Facade */}
        <rect x="0" y="0" width="100" height="100" fill="var(--arch-outer)" />
        {/* Architectural Diagonal Sun Shadow */}
        <polygon points="0,0 64,0 0,56" fill="rgba(0,0,0,0.065)" />

        {/* 3D Archway Jamb Depth */}
        <path d="M 22 80 L 22 46 A 28 28 0 0 1 78 46 L 78 80 Z" fill="rgba(120, 102, 84, 0.24)" />

        {/* Recessed Inner Alcove */}
        <path d="M 27.5 80 L 27.5 47 A 24 24 0 0 1 75.5 47 L 75.5 80 Z" fill="var(--arch-inner)" />

        <g clipPath="url(#tide-inner-clip)">
          {/* Soft Sunlight Beam */}
          <polygon points="33,22 76,22 76,80 26,67" fill="rgba(255,255,255,0.32)" />

          {/* 4 Dual-Tone 3D Steps */}
          {[0, 1, 2, 3].map((i) => {
            const stepH = 6.2;
            const topY = 80 - stepH * (4 - i);
            const active = clamped >= 18 + (3 - i) * 19;
            return (
              <g key={i}>
                <rect x="26" y={topY} width="51" height={stepH * 0.34 + 0.6} fill={active ? waterTop : 'var(--border-color)'} fillOpacity={active ? 0.88 : 0.78} />
                <rect x="26" y={topY + stepH * 0.34} width="51" height={stepH * 0.66 + 0.8} fill={active ? waterDeep : 'rgba(130,115,98,0.28)'} fillOpacity={active ? 0.78 + i * 0.05 : 0.75} />
                <line x1="27" y1={topY + 0.5} x2="76" y2={topY + 0.5} stroke="rgba(255,255,255,0.35)" strokeWidth="0.8" />
              </g>
            );
          })}

          {/* Breathing Sine Wave Liquid Overlay */}
          {waterHeight > 2 && (
            <g className="arch-wave-drift">
              <path
                d={`M -10 ${surfaceY} Q 15 ${surfaceY - 2.2} 40 ${surfaceY} T 90 ${surfaceY} T 140 ${surfaceY} L 140 84 L -10 84 Z`}
                fill={`url(#tide-water-${uid})`}
              />
              <path
                d={`M -10 ${surfaceY} Q 15 ${surfaceY - 2.2} 40 ${surfaceY} T 90 ${surfaceY} T 140 ${surfaceY}`}
                fill="none"
                stroke="rgba(255,255,255,0.72)"
                strokeWidth="1.3"
              />
            </g>
          )}
        </g>

        {/* Foreground Tide Pool */}
        <rect x="0" y="80" width="100" height="22" fill={`url(#tide-water-${uid})`} />
        <line x1="0" y1="80" x2="100" y2="80" stroke="rgba(255,255,255,0.40)" strokeWidth="1.1" />
      </g>
    </svg>
  );
};
