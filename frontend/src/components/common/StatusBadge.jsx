import {
  STATUS_BADGE_MAP,
  formatEnumLabel,
} from '../../features/placement/driveFormatters';

export function StatusBadge({ status, label, icon: Icon, className = '' }) {
  const badgeStyle =
    STATUS_BADGE_MAP[status] || 'bg-slate-100 text-slate-700 border-slate-300';

  return (
    <span
      className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs font-semibold ${badgeStyle} ${className}`}
    >
      {Icon && <Icon className="h-3.5 w-3.5 shrink-0" />}
      {label || formatEnumLabel(status)}
    </span>
  );
}
