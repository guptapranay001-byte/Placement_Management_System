import {
  FileText,
  Calendar,
  Award,
  Megaphone,
  Bell,
} from 'lucide-react';
import { formatEnumLabel } from '../placement/driveFormatters';
import { getNotificationCategory } from './notificationUtils';

const CATEGORY_STYLE = {
  APPLICATION: {
    icon: FileText,
    iconBg: 'bg-blue-50 text-blue-700 border-blue-200',
    pill: 'bg-blue-50 text-blue-700 border-blue-200',
  },
  INTERVIEW: {
    icon: Calendar,
    iconBg: 'bg-purple-50 text-purple-700 border-purple-200',
    pill: 'bg-purple-50 text-purple-700 border-purple-200',
  },
  OFFER: {
    icon: Award,
    iconBg: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    pill: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  },
  ANNOUNCEMENT: {
    icon: Megaphone,
    iconBg: 'bg-amber-50 text-amber-700 border-amber-200',
    pill: 'bg-amber-50 text-amber-800 border-amber-200',
  },
  SYSTEM: {
    icon: Bell,
    iconBg: 'bg-slate-100 text-slate-700 border-slate-200',
    pill: 'bg-slate-100 text-slate-700 border-slate-300',
  },
};

export function NotificationTypeIcon({ notificationType, size = 'md' }) {
  const category = getNotificationCategory(notificationType);
  const style = CATEGORY_STYLE[category] || CATEGORY_STYLE.SYSTEM;
  const Icon = style.icon;
  const boxClass = size === 'sm' ? 'h-8 w-8 rounded-lg' : 'h-10 w-10 rounded-xl';
  const iconClass = size === 'sm' ? 'h-4 w-4' : 'h-5 w-5';

  return (
    <div
      className={`flex shrink-0 items-center justify-center border ${boxClass} ${style.iconBg}`}
    >
      <Icon className={iconClass} />
    </div>
  );
}

export function NotificationTypePill({ notificationType }) {
  const category = getNotificationCategory(notificationType);
  const style = CATEGORY_STYLE[category] || CATEGORY_STYLE.SYSTEM;
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${style.pill}`}
    >
      {formatEnumLabel(notificationType)}
    </span>
  );
}
