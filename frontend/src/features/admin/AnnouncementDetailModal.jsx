import { useEffect } from 'react';
import { Link } from 'react-router-dom';
import { Megaphone, Users, Clock, ExternalLink, X } from 'lucide-react';
import { formatDateTime } from '../placement/driveFormatters';
import { getSafeExternalUrl, isSafeInternalPath } from '../../utils/urlUtils';
import { NotificationTypePill } from '../notification/NotificationTypeBadge';

export function AnnouncementDetailModal({ open, announcement, onClose }) {
  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape') onClose?.();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  if (!open || !announcement) return null;

  const safeExternalActionUrl = getSafeExternalUrl(announcement.actionUrl);
  const safeInternalActionPath = isSafeInternalPath(announcement.actionUrl)
    ? announcement.actionUrl.trim()
    : null;

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="announcement-detail-title"
      onClick={onClose}
    >
      <div
        className="flex max-h-[90vh] w-full max-w-2xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
          <div className="flex items-start gap-2.5">
            <Megaphone className="mt-0.5 h-5 w-5 text-amber-600" />
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
                Sent Announcement #{announcement.id}
              </p>
              <h2
                id="announcement-detail-title"
                className="mt-0.5 text-base font-bold text-slate-900"
              >
                {announcement.title}
              </h2>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Close announcement details"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex-1 space-y-4 overflow-y-auto px-6 py-5">
          <div className="flex flex-wrap items-center gap-2">
            <NotificationTypePill notificationType={announcement.notificationType} />
            <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700">
              <Users className="h-3.5 w-3.5 text-slate-500" />
              {announcement.recipientCount} recipient
              {announcement.recipientCount === 1 ? '' : 's'}
            </span>
            <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-800">
              Targets: {announcement.targetRoles || 'N/A'}
            </span>
          </div>

          <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4 text-sm leading-relaxed text-slate-800 whitespace-pre-line">
            {announcement.message}
          </div>

          <dl className="grid grid-cols-1 gap-3 text-xs text-slate-600 sm:grid-cols-2">
            <div className="flex items-center gap-1.5">
              <Clock className="h-3.5 w-3.5 text-slate-400" />
              <span>
                Sent: <strong className="text-slate-900">{formatDateTime(announcement.createdAt)}</strong>
              </span>
            </div>
            <div>
              Sent by:{' '}
              <strong className="text-slate-900">
                {announcement.createdByName || `Admin #${announcement.createdByUserId}`}
              </strong>
            </div>
          </dl>

          {(safeExternalActionUrl || safeInternalActionPath) && (
            <div>
              <p className="mb-1 text-xs font-medium text-slate-500">Attached Action Link:</p>
              {safeExternalActionUrl ? (
                <a
                  href={safeExternalActionUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className="inline-flex items-center gap-1.5 text-xs font-semibold text-blue-700 hover:underline"
                >
                  {safeExternalActionUrl}
                  <ExternalLink className="h-3.5 w-3.5" />
                </a>
              ) : (
                <Link
                  to={safeInternalActionPath}
                  onClick={onClose}
                  className="inline-flex items-center gap-1.5 text-xs font-semibold text-blue-700 hover:underline"
                >
                  {safeInternalActionPath}
                  <ExternalLink className="h-3.5 w-3.5" />
                </Link>
              )}
            </div>
          )}
        </div>

        <div className="flex justify-end border-t border-slate-200 bg-slate-50 px-6 py-4">
          <button
            type="button"
            onClick={onClose}
            className="rounded-lg bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-slate-800"
          >
            Close
          </button>
        </div>
      </div>
    </div>
  );
}
