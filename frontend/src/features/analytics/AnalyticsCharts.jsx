import { useState } from 'react';
import { AlertTriangle, Info, BarChart3 } from 'lucide-react';
import { formatCount } from './analyticsUtils';

export function AnalyticsKpiCard({
  title,
  value,
  subtitle,
  icon: Icon,
  accent = 'bg-blue-50 text-blue-700 border-blue-200',
}) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start justify-between gap-3">
        <div className="min-w-0">
          <p className="text-xs font-medium text-slate-500">{title}</p>
          <p className="mt-1.5 truncate text-2xl font-bold tracking-tight text-slate-900">
            {value}
          </p>
        </div>
        {Icon && (
          <div className={`shrink-0 rounded-lg border p-2.5 ${accent}`}>
            <Icon className="h-5 w-5" />
          </div>
        )}
      </div>
      {subtitle && <p className="mt-2 text-xs text-slate-600">{subtitle}</p>}
    </div>
  );
}

export function AnalyticsSectionCard({
  id,
  icon: Icon,
  iconColor = 'text-blue-700',
  title,
  subtitle,
  rightSlot,
  loading = false,
  error = '',
  onRetry,
  children,
}) {
  return (
    <section
      id={id}
      className="scroll-mt-6 rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
    >
      <div className="mb-5 flex flex-col gap-3 border-b border-slate-100 pb-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-start gap-2.5">
          {Icon && <Icon className={`mt-0.5 h-5 w-5 shrink-0 ${iconColor}`} />}
          <div>
            <h2 className="text-lg font-semibold text-slate-900">{title}</h2>
            {subtitle && <p className="mt-0.5 text-xs text-slate-500">{subtitle}</p>}
          </div>
        </div>
        {rightSlot && <div className="flex flex-wrap items-center gap-2">{rightSlot}</div>}
      </div>

      {loading ? (
        <div className="animate-pulse space-y-4">
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-4">
            {[1, 2, 3, 4].map((i) => (
              <div key={i} className="h-20 rounded-lg bg-slate-100" />
            ))}
          </div>
          <div className="h-56 rounded-xl bg-slate-100" />
        </div>
      ) : error ? (
        <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-2.5">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
              <div>
                <p className="font-semibold">Unable to Load Section Data</p>
                <p className="mt-0.5 text-xs text-red-700">{error}</p>
              </div>
            </div>
            {onRetry && (
              <button
                type="button"
                onClick={onRetry}
                className="self-start rounded-lg bg-red-700 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
              >
                Retry
              </button>
            )}
          </div>
        </div>
      ) : (
        children
      )}
    </section>
  );
}

export function EmptyOrUnavailableState({
  title = 'No data available',
  message = 'No records match the current selection.',
  variant = 'empty',
}) {
  const isUnavailable = variant === 'unavailable';
  return (
    <div
      className={`rounded-xl border border-dashed px-4 py-7 text-center ${
        isUnavailable
          ? 'border-amber-200 bg-amber-50/60 text-amber-900'
          : 'border-slate-200 bg-slate-50/80 text-slate-600'
      }`}
    >
      {isUnavailable ? (
        <Info className="mx-auto h-6 w-6 text-amber-600" />
      ) : (
        <BarChart3 className="mx-auto h-6 w-6 text-slate-400" />
      )}
      <p className="mt-2 text-xs font-semibold">{title}</p>
      <p className="mx-auto mt-1 max-w-md text-xs opacity-85">{message}</p>
    </div>
  );
}

export function DonutChart({
  title,
  segments = [],
  centerLabel = 'Total',
  centerValue,
  emptyMessage = 'No distribution data available.',
}) {
  const [hoveredKey, setHoveredKey] = useState(null);

  const normalized = segments.map((s) => ({
    ...s,
    value: Math.max(0, Number(s.value || 0)),
  }));
  const total = normalized.reduce((sum, s) => sum + s.value, 0);

  if (total === 0) {
    return (
      <div className="rounded-xl border border-slate-200 bg-slate-50/40 p-4">
        {title && <h3 className="mb-3 text-sm font-semibold text-slate-900">{title}</h3>}
        <EmptyOrUnavailableState title="No Chart Data" message={emptyMessage} />
      </div>
    );
  }

  const radius = 58;
  const circumference = 2 * Math.PI * radius;
  let accumulatedFraction = 0;

  const activeSeg = normalized.find((s) => s.key === hoveredKey) || null;
  const displayValue = activeSeg
    ? formatCount(activeSeg.value)
    : centerValue !== undefined
    ? centerValue
    : formatCount(total);
  const displayLabel = activeSeg
    ? `${activeSeg.label} (${((activeSeg.value * 100) / total).toFixed(1)}%)`
    : centerLabel;

  return (
    <div className="rounded-xl border border-slate-200 bg-slate-50/40 p-4">
      {title && <h3 className="mb-3 text-sm font-semibold text-slate-900">{title}</h3>}
      <div className="flex flex-col items-center gap-5 sm:flex-row">
        <div className="relative h-44 w-44 shrink-0">
          <svg
            viewBox="0 0 160 160"
            className="h-full w-full"
            role="img"
            aria-label={title || 'Distribution chart'}
          >
            <circle
              cx="80"
              cy="80"
              r={radius}
              fill="none"
              stroke="#e2e8f0"
              strokeWidth="18"
            />
            <g transform="rotate(-90 80 80)">
              {normalized.map((seg) => {
                if (seg.value <= 0) return null;
                const fraction = seg.value / total;
                const dashLen = fraction * circumference;
                const dashOffset = -accumulatedFraction * circumference;
                accumulatedFraction += fraction;
                const isActive = hoveredKey === seg.key;

                return (
                  <circle
                    key={seg.key}
                    cx="80"
                    cy="80"
                    r={radius}
                    fill="none"
                    stroke={seg.color}
                    strokeWidth={isActive ? 22 : 18}
                    strokeDasharray={`${dashLen} ${circumference}`}
                    strokeDashoffset={dashOffset}
                    className="cursor-pointer transition-all duration-150"
                    onMouseEnter={() => setHoveredKey(seg.key)}
                    onMouseLeave={() => setHoveredKey(null)}
                  />
                );
              })}
            </g>
          </svg>
          <div className="pointer-events-none absolute inset-0 flex flex-col items-center justify-center px-4 text-center">
            <span className="text-lg font-bold text-slate-900">{displayValue}</span>
            <span className="line-clamp-2 text-[10px] font-medium text-slate-500">
              {displayLabel}
            </span>
          </div>
        </div>

        <ul className="w-full flex-1 space-y-2">
          {normalized.map((seg) => {
            const pct = ((seg.value * 100) / total).toFixed(1);
            const isActive = hoveredKey === seg.key;
            return (
              <li
                key={seg.key}
                onMouseEnter={() => setHoveredKey(seg.key)}
                onMouseLeave={() => setHoveredKey(null)}
                className={`flex cursor-pointer items-center justify-between rounded-lg border px-3 py-1.5 text-xs transition ${
                  isActive
                    ? 'border-blue-300 bg-white shadow-xs'
                    : 'border-slate-200/80 bg-white/70'
                }`}
              >
                <span className="flex items-center gap-2 font-medium text-slate-700">
                  <span
                    className="h-2.5 w-2.5 shrink-0 rounded-full"
                    style={{ backgroundColor: seg.color }}
                  />
                  {seg.label}
                </span>
                <span className="font-semibold text-slate-900">
                  {formatCount(seg.value)}{' '}
                  <span className="font-normal text-slate-500">({pct}%)</span>
                </span>
              </li>
            );
          })}
        </ul>
      </div>
    </div>
  );
}

function computeNiceScale(maxValue) {
  const rawMax = Math.max(0, Number(maxValue || 0));
  if (rawMax <= 4) {
    return { step: 1, max: 4 };
  }
  const roughStep = rawMax / 4;
  const magnitude = Math.pow(10, Math.floor(Math.log10(roughStep)));
  const normalized = roughStep / magnitude;
  let niceFactor;
  if (normalized <= 1) niceFactor = 1;
  else if (normalized <= 2) niceFactor = 2;
  else if (normalized <= 2.5) niceFactor = 2.5;
  else if (normalized <= 5) niceFactor = 5;
  else niceFactor = 10;

  const step = Math.max(1, Math.ceil(niceFactor * magnitude));
  return { step, max: step * 4 };
}

export function VerticalBarChart({
  title,
  subtitle,
  categories = [],
  series = [],
  emptyMessage = 'No chart data available.',
}) {
  const [hoveredIdx, setHoveredIdx] = useState(null);

  if (!categories.length || !series.length) {
    return (
      <div className="rounded-xl border border-slate-200 bg-slate-50/40 p-4">
        {title && <h3 className="mb-3 text-sm font-semibold text-slate-900">{title}</h3>}
        <EmptyOrUnavailableState title="No Chart Data" message={emptyMessage} />
      </div>
    );
  }

  let peak = 0;
  categories.forEach((cat) => {
    series.forEach((s) => {
      const val = Number(cat.values?.[s.key] || 0);
      if (val > peak) peak = val;
    });
  });

  const { step, max: niceMax } = computeNiceScale(peak);
  const ticks = [0, step, step * 2, step * 3, niceMax];

  const padLeft = 46;
  const padRight = 18;
  const padTop = 18;
  const padBottom = 52;
  const plotHeight = 180;
  const svgHeight = padTop + plotHeight + padBottom;

  const minSlotWidth = Math.max(66, series.length * 18 + 24);
  const svgWidth = Math.max(520, padLeft + padRight + categories.length * minSlotWidth);
  const plotWidth = svgWidth - padLeft - padRight;
  const slotWidth = plotWidth / categories.length;
  const barGroupWidth = Math.min(slotWidth * 0.72, series.length * 24);
  const singleBarWidth = Math.max(
    8,
    Math.min(34, (barGroupWidth - (series.length - 1) * 4) / series.length)
  );
  const actualGroupWidth =
    singleBarWidth * series.length + Math.max(0, series.length - 1) * 4;

  const hoveredCat = hoveredIdx !== null ? categories[hoveredIdx] : null;

  return (
    <div className="rounded-xl border border-slate-200 bg-slate-50/40 p-4">
      <div className="mb-3 flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
        <div>
          {title && <h3 className="text-sm font-semibold text-slate-900">{title}</h3>}
          {subtitle && <p className="text-xs text-slate-500">{subtitle}</p>}
        </div>
        <div className="flex flex-wrap items-center gap-3 text-[11px]">
          {series.map((s) => (
            <span key={s.key} className="inline-flex items-center gap-1.5 text-slate-700">
              <span
                className="h-2.5 w-2.5 rounded-xs"
                style={{ backgroundColor: s.color }}
              />
              {s.label}
            </span>
          ))}
        </div>
      </div>

      <div className="mb-2 min-h-[24px]">
        {hoveredCat ? (
          <div className="inline-flex flex-wrap items-center gap-2 rounded-lg border border-blue-200 bg-white px-3 py-1 text-[11px] text-slate-700 shadow-2xs">
            <span className="font-semibold text-slate-900">{hoveredCat.label}:</span>
            {series.map((s) => (
              <span key={s.key}>
                {s.label}:{' '}
                <strong className="text-slate-900">
                  {formatCount(hoveredCat.values?.[s.key] || 0)}
                </strong>
              </span>
            ))}
            {hoveredCat.badgeText && (
              <span className="rounded bg-blue-50 px-1.5 py-0.5 font-semibold text-blue-700">
                {hoveredCat.badgeText}
              </span>
            )}
          </div>
        ) : (
          <p className="text-[11px] text-slate-400">Hover over bars to inspect exact values.</p>
        )}
      </div>

      <div className="overflow-x-auto">
        <svg
          viewBox={`0 0 ${svgWidth} ${svgHeight}`}
          className="h-64 min-w-[520px] w-full"
          role="img"
          aria-label={title || 'Bar chart'}
        >
          {ticks.map((tick) => {
            const y = padTop + plotHeight - (tick / niceMax) * plotHeight;
            return (
              <g key={tick}>
                <line
                  x1={padLeft}
                  y1={y}
                  x2={svgWidth - padRight}
                  y2={y}
                  stroke={tick === 0 ? '#cbd5e1' : '#e2e8f0'}
                  strokeDasharray={tick === 0 ? undefined : '4 4'}
                />
                <text
                  x={padLeft - 8}
                  y={y + 4}
                  textAnchor="end"
                  fontSize="10"
                  fill="#64748b"
                >
                  {formatCount(tick)}
                </text>
              </g>
            );
          })}

          {categories.map((cat, idx) => {
            const slotStart = padLeft + idx * slotWidth;
            const groupStart = slotStart + (slotWidth - actualGroupWidth) / 2;
            const centerX = slotStart + slotWidth / 2;
            const shortLabel =
              String(cat.label || '').length > 13
                ? `${String(cat.label).slice(0, 11)}..`
                : cat.label;

            return (
              <g
                key={cat.key}
                onMouseEnter={() => setHoveredIdx(idx)}
                onMouseLeave={() => setHoveredIdx(null)}
                className="cursor-pointer"
              >
                <rect
                  x={slotStart}
                  y={padTop}
                  width={slotWidth}
                  height={plotHeight}
                  fill={hoveredIdx === idx ? 'rgba(59, 130, 246, 0.06)' : 'transparent'}
                />
                {series.map((s, sIdx) => {
                  const val = Math.max(0, Number(cat.values?.[s.key] || 0));
                  const barHeight = (val / niceMax) * plotHeight;
                  const x = groupStart + sIdx * (singleBarWidth + 4);
                  const y = padTop + plotHeight - barHeight;
                  return (
                    <rect
                      key={s.key}
                      x={x}
                      y={y}
                      width={singleBarWidth}
                      height={Math.max(val > 0 ? 2 : 0, barHeight)}
                      rx="3"
                      fill={s.color}
                      opacity={hoveredIdx === null || hoveredIdx === idx ? 1 : 0.6}
                    />
                  );
                })}
                <text
                  x={centerX}
                  y={padTop + plotHeight + 16}
                  textAnchor="middle"
                  fontSize="10"
                  fontWeight={hoveredIdx === idx ? '700' : '500'}
                  fill="#334155"
                >
                  {shortLabel}
                </text>
                {cat.sublabel && (
                  <text
                    x={centerX}
                    y={padTop + plotHeight + 30}
                    textAnchor="middle"
                    fontSize="9"
                    fill="#64748b"
                  >
                    {cat.sublabel}
                  </text>
                )}
              </g>
            );
          })}
        </svg>
      </div>
    </div>
  );
}

export function MultiSeriesLineChart({
  title,
  subtitle,
  data = [],
  series = [],
  xKey = 'yearMonth',
  emptyMessage = 'No monthly trend data recorded yet.',
}) {
  const [hiddenKeys, setHiddenKeys] = useState({});
  const [hoveredIdx, setHoveredIdx] = useState(null);

  if (!data.length) {
    return (
      <div className="rounded-xl border border-slate-200 bg-slate-50/40 p-4">
        {title && <h3 className="mb-3 text-sm font-semibold text-slate-900">{title}</h3>}
        <EmptyOrUnavailableState title="No Trend Data" message={emptyMessage} />
      </div>
    );
  }

  const activeSeries = series.filter((s) => !hiddenKeys[s.key]);
  const toggleSeries = (key) => {
    setHiddenKeys((prev) => ({ ...prev, [key]: !prev[key] }));
  };

  let peak = 0;
  data.forEach((point) => {
    activeSeries.forEach((s) => {
      const val = Number(point[s.key] || 0);
      if (val > peak) peak = val;
    });
  });

  const { step, max: niceMax } = computeNiceScale(peak);
  const ticks = [0, step, step * 2, step * 3, niceMax];

  const padLeft = 48;
  const padRight = 24;
  const padTop = 20;
  const padBottom = 38;
  const svgWidth = Math.max(640, padLeft + padRight + data.length * 64);
  const plotWidth = svgWidth - padLeft - padRight;
  const plotHeight = 200;
  const svgHeight = padTop + plotHeight + padBottom;

  const getPointX = (idx) => {
    if (data.length === 1) return padLeft + plotWidth / 2;
    return padLeft + (idx / (data.length - 1)) * plotWidth;
  };
  const getPointY = (val) => {
    const num = Math.max(0, Number(val || 0));
    return padTop + plotHeight - (num / niceMax) * plotHeight;
  };

  const labelStep = data.length > 12 ? Math.ceil(data.length / 10) : 1;
  const hoveredPoint = hoveredIdx !== null ? data[hoveredIdx] : null;

  return (
    <div className="rounded-xl border border-slate-200 bg-slate-50/40 p-4">
      <div className="mb-3 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          {title && <h3 className="text-sm font-semibold text-slate-900">{title}</h3>}
          {subtitle && <p className="text-xs text-slate-500">{subtitle}</p>}
        </div>

        <div className="flex flex-wrap items-center gap-1.5">
          {series.map((s) => {
            const active = !hiddenKeys[s.key];
            return (
              <button
                key={s.key}
                type="button"
                onClick={() => toggleSeries(s.key)}
                className={`inline-flex items-center gap-1.5 rounded-full border px-2.5 py-1 text-[11px] font-medium transition ${
                  active
                    ? 'border-slate-300 bg-white text-slate-800 shadow-2xs'
                    : 'border-slate-200 bg-slate-100 text-slate-400 line-through'
                }`}
              >
                <span
                  className="h-2 w-2 rounded-full"
                  style={{ backgroundColor: s.color, opacity: active ? 1 : 0.35 }}
                />
                {s.label}
              </button>
            );
          })}
        </div>
      </div>

      <div className="mb-2 min-h-[26px]">
        {hoveredPoint ? (
          <div className="inline-flex flex-wrap items-center gap-3 rounded-lg border border-blue-200 bg-white px-3 py-1 text-[11px] text-slate-700 shadow-2xs">
            <span className="font-semibold text-slate-900">{hoveredPoint[xKey]}</span>
            {activeSeries.map((s) => (
              <span key={s.key} className="inline-flex items-center gap-1">
                <span
                  className="h-2 w-2 rounded-full"
                  style={{ backgroundColor: s.color }}
                />
                {s.label}:{' '}
                <strong className="text-slate-900">{formatCount(hoveredPoint[s.key])}</strong>
              </span>
            ))}
          </div>
        ) : (
          <p className="text-[11px] text-slate-400">
            Hover over points to inspect monthly metrics or click legend pills to toggle series.
          </p>
        )}
      </div>

      {activeSeries.length === 0 ? (
        <EmptyOrUnavailableState
          title="All Series Hidden"
          message="Select at least one metric pill above to display the trend chart."
        />
      ) : (
        <div className="overflow-x-auto">
          <svg
            viewBox={`0 0 ${svgWidth} ${svgHeight}`}
            className="h-72 min-w-[600px] w-full"
            role="img"
            aria-label={title || 'Monthly trends line chart'}
          >
            {ticks.map((tick) => {
              const y = padTop + plotHeight - (tick / niceMax) * plotHeight;
              return (
                <g key={tick}>
                  <line
                    x1={padLeft}
                    y1={y}
                    x2={svgWidth - padRight}
                    y2={y}
                    stroke={tick === 0 ? '#cbd5e1' : '#e2e8f0'}
                    strokeDasharray={tick === 0 ? undefined : '4 4'}
                  />
                  <text
                    x={padLeft - 8}
                    y={y + 4}
                    textAnchor="end"
                    fontSize="10"
                    fill="#64748b"
                  >
                    {formatCount(tick)}
                  </text>
                </g>
              );
            })}

            {hoveredIdx !== null && (
              <line
                x1={getPointX(hoveredIdx)}
                y1={padTop}
                x2={getPointX(hoveredIdx)}
                y2={padTop + plotHeight}
                stroke="#94a3b8"
                strokeDasharray="3 3"
              />
            )}

            {activeSeries.map((s) => {
              const pointsAttr = data
                .map((d, idx) => `${getPointX(idx)},${getPointY(d[s.key])}`)
                .join(' ');
              return (
                <g key={s.key}>
                  {data.length > 1 && (
                    <polyline
                      fill="none"
                      stroke={s.color}
                      strokeWidth="2.4"
                      strokeLinejoin="round"
                      strokeLinecap="round"
                      points={pointsAttr}
                    />
                  )}
                  {data.map((d, idx) => (
                    <circle
                      key={`${s.key}-${d[xKey]}`}
                      cx={getPointX(idx)}
                      cy={getPointY(d[s.key])}
                      r={hoveredIdx === idx ? 5 : 3.5}
                      fill={s.color}
                      stroke="#ffffff"
                      strokeWidth="1.5"
                    />
                  ))}
                </g>
              );
            })}

            {data.map((d, idx) => {
              const cx = getPointX(idx);
              const hitWidth = data.length > 1 ? plotWidth / data.length : plotWidth;
              const showLabel = idx % labelStep === 0 || idx === data.length - 1;
              return (
                <g
                  key={d[xKey]}
                  onMouseEnter={() => setHoveredIdx(idx)}
                  onMouseLeave={() => setHoveredIdx(null)}
                  className="cursor-pointer"
                >
                  <rect
                    x={cx - hitWidth / 2}
                    y={padTop}
                    width={hitWidth}
                    height={plotHeight}
                    fill="transparent"
                  />
                  {showLabel && (
                    <text
                      x={cx}
                      y={padTop + plotHeight + 20}
                      textAnchor="middle"
                      fontSize="10"
                      fontWeight={hoveredIdx === idx ? '700' : '500'}
                      fill="#475569"
                    >
                      {d[xKey]}
                    </text>
                  )}
                </g>
              );
            })}
          </svg>
        </div>
      )}
    </div>
  );
}
