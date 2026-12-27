import React from 'react';

interface Props {
  percent: number;
  size?: number;
  className?: string;
}

/**
 * Signature #10 Nordic Architectural Archway & 4-Step Tide Water Gauge (1:1 parity with Compose ArchTideGaugeCanvas).
 */
export const ArchTideGauge: React.FC<Props> = ({ percent, size = 64, className = '' }) => {
  const clamped = Math.max(0, Math.min(100, Math.round(percent)));
  const isEbb = clamped < 35;
  const waterMain = isEbb ? '#C48A3A' : '#7C96A8';
  const waterDeep = isEbb ? '#9C6923' : '#566E80';
  const waterHeight = 46 * (clamped / 100);
  const surfaceY = 80 - waterHeight;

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
        <clipPath id="tide-arch-clip">
          <path d="M 24 80 L 24 46 A 26 26 0 0 1 76 46 L 76 80 Z" />
        </clipPath>
        <linearGradient id={`tide-water-${isEbb ? 'ebb' : 'high'}`} x1="0" y1="0" x2="0" y2="1">
          <stop offset="0%" stopColor={waterMain} stopOpacity="0.62" />
          <stop offset="100%" stopColor={waterDeep} stopOpacity="0.88" />
        </linearGradient>
      </defs>

      <g clipPath="url(#tide-outer-clip)">
        {/* Sandstone Facade */}
        <rect x="0" y="0" width="100" height="100" fill="var(--arch-outer)" />
        {/* Architectural Diagonal Sun Shadow */}
        <polygon points="0,0 62,0 0,56" fill="rgba(0,0,0,0.06)" />

        {/* Archway Inner Alcove */}
        <path d="M 24 80 L 24 46 A 26 26 0 0 1 76 46 L 76 80 Z" fill="var(--arch-inner)" />

        <g clipPath="url(#tide-arch-clip)">
          {/* Soft Sunlight Beam */}
          <polygon points="29,20 76,20 76,80 24,69" fill="rgba(255,255,255,0.28)" />

          {/* 4 Stepped Tide Stairs */}
          {[0, 1, 2, 3].map((i) => {
            const stepH = 6.5;
            const topY = 80 - stepH * (4 - i);
            const inset = (3 - i) * 0.9;
            const active = clamped >= 20 + (3 - i) * 20;
            return (
              <g key={i}>
                <rect
                  x={24 + inset}
                  y={topY}
                  width={52 - inset * 2}
                  height={stepH + 0.8}
                  fill={active ? (i === 0 ? waterDeep : waterMain) : 'var(--border-color)'}
                  fillOpacity={active ? 0.72 + i * 0.08 : 0.75}
                />
                <line
                  x1={24 + inset}
                  y1={topY + 0.6}
                  x2={76 - inset}
                  y2={topY + 0.6}
                  stroke="rgba(255,255,255,0.35)"
                  strokeWidth="0.9"
                />
              </g>
            );
          })}

          {/* Dynamic Liquid Water Overlay */}
          {waterHeight > 2 && (
            <>
              <rect
                x="24"
                y={surfaceY}
                width="52"
                height={waterHeight + 2}
                fill={`url(#tide-water-${isEbb ? 'ebb' : 'high'})`}
              />
              <line
                x1="24"
                y1={surfaceY}
                x2="76"
                y2={surfaceY}
                stroke="rgba(255,255,255,0.68)"
                strokeWidth="1.4"
              />
            </>
          )}
        </g>

        {/* Foreground Tide Pool */}
        <rect x="0" y="80" width="100" height="22" fill={`url(#tide-water-${isEbb ? 'ebb' : 'high'})`} />
        <line x1="0" y1="80" x2="100" y2="80" stroke="rgba(255,255,255,0.36)" strokeWidth="1.1" />
      </g>
    </svg>
  );
};
