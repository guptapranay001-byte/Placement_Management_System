export const WORK_MODE_OPTIONS = [
  { value: 'ONSITE', label: 'On-site' },
  { value: 'HYBRID', label: 'Hybrid' },
  { value: 'REMOTE', label: 'Remote' },
];

export const EMPLOYMENT_TYPE_OPTIONS = [
  { value: 'FULL_TIME', label: 'Full Time' },
  { value: 'INTERNSHIP', label: 'Internship' },
  { value: 'PPO', label: 'PPO' },
  { value: 'INTERNSHIP_PLUS_PPO', label: 'Internship + PPO' },
  { value: 'CONTRACT', label: 'Contract' },
];

export function formatEnumLabel(value) {
  if (!value) return 'N/A';
  return String(value)
    .toLowerCase()
    .split('_')
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ');
}

export function formatCompensation(drive) {
  if (!drive) return 'Not specified';
  const parts = [];
  if (drive.ctcLpa !== null && drive.ctcLpa !== undefined) {
    parts.push(`${Number(drive.ctcLpa)} LPA`);
  }
  if (drive.stipendMonthly !== null && drive.stipendMonthly !== undefined) {
    parts.push(`INR ${Number(drive.stipendMonthly).toLocaleString('en-IN')}/mo`);
  }
  return parts.length > 0 ? parts.join(' | ') : 'Not specified';
}

export function formatDateTime(value) {
  if (!value) return 'N/A';
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return String(value);
  return new Intl.DateTimeFormat('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(parsed);
}

export function formatDate(value) {
  if (!value) return 'N/A';
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return String(value);
  return new Intl.DateTimeFormat('en-IN', { dateStyle: 'medium' }).format(parsed);
}

export const STATUS_BADGE_MAP = {
  VERIFIED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  PENDING: 'bg-amber-50 text-amber-700 border-amber-200',
  REJECTED: 'bg-red-50 text-red-700 border-red-200',
  PLACED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  UNPLACED: 'bg-blue-50 text-blue-700 border-blue-200',
  OPTED_OUT: 'bg-slate-100 text-slate-700 border-slate-300',
  OPEN: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  CLOSED: 'bg-slate-100 text-slate-700 border-slate-300',
  APPLIED: 'bg-blue-50 text-blue-700 border-blue-200',
  UNDER_REVIEW: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  SHORTLISTED: 'bg-purple-50 text-purple-700 border-purple-200',
  SELECTED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  WITHDRAWN: 'bg-slate-100 text-slate-600 border-slate-300',
  ACCEPTED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  EXPIRED: 'bg-slate-100 text-slate-600 border-slate-300',
  SCHEDULED: 'bg-blue-50 text-blue-700 border-blue-200',
  RESCHEDULED: 'bg-amber-50 text-amber-700 border-amber-200',
  COMPLETED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  CANCELLED: 'bg-red-50 text-red-700 border-red-200',
  NO_SHOW: 'bg-orange-50 text-orange-700 border-orange-200',
  DRAFT: 'bg-slate-100 text-slate-700 border-slate-300',
  STRONG_HIRE: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  HIRE: 'bg-blue-50 text-blue-700 border-blue-200',
  HOLD: 'bg-amber-50 text-amber-700 border-amber-200',
  NO_HIRE: 'bg-red-50 text-red-700 border-red-200',
  PRESENT: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  ABSENT: 'bg-red-50 text-red-700 border-red-200',
};
