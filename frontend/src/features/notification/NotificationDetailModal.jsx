import { useEffect } from 'react';
import { Link } from 'react-router-dom';
import {
  Check,
  Trash2,
  ExternalLink,
  AlertTriangle,
  Clock,
  X,
} from 'lucide-react';
import { formatDateTime } from '../placement/driveFormatters';
import { getSafeExternalUrl, isSafeInternalPath } from '../../utils/urlUtils';
import {
  NotificationTypeIcon,
  NotificationTypePill,
} from './NotificationTypeBadge';

export function NotificationDetailModal({
  open,
  loading,
  error,
  notification,
  busyAction = '',
  onClose,
  onRetry,
  onMarkAsRead,
  onDelete,
}) {
  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !busyAction) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, busyAction, onClose]);

  if (!open) return null;

  const safeExternalActionUrl = getSafeExternalUrl(notification?.actionUrl);
  const safeInternalActionPath = isSafeInternalPath(notification?.actionUrl)
    ? notification.actionUrl.trim()
    : null;

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="notification-detail-title"
      onClick={() => {
        if (!busyAction) onClose?.();
      }}
    >
      <div
        className="flex max-h-[90vh] w-full max-w-2xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
          <div className="flex min-w-0 items-start gap-3">
            {notification && (
              <NotificationTypeIcon notificationType={notification.notificationType} />
            )}
            <div className="min-w-0">
              <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
                Notification Details
              </p>
              <h2
                id="notification-detail-title"
                className="mt-0.5 text-base font-bold text-slate-900"
              >
                {notification ? notification.title : 'Loading notification...'}
              </h2>
            </div>
          </div>
          <button
            type="button"
            disabled={Boolean(busyAction)}
            onClick={onClose}
            aria-label="Close notification details"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <div className="flex-1 space-y-4 overflow-y-auto px-6 py-5">
          {loading ? (
            <div className="animate-pulse space-y-3">
              <div className="h-8 w-1/2 rounded bg-slate-100" />
              <div className="h-28 rounded-lg bg-slate-100" />
            </div>
          ) : error ? (
            <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
              <div className="flex items-start gap-2">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <div>
                  <p className="font-semibold">Unable to Load Notification</p>
                  <p className="mt-1">{error}</p>
                  <button
                    type="button"
                    onClick={onRetry}
                    className="mt-3 rounded-lg bg-red-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
                  >
                    Retry
                  </button>
                </div>
              </div>
            </div>
          ) : notification ? (
            <>
              <div className="flex flex-wrap items-center gap-2">
                <NotificationTypePill notificationType={notification.notificationType} />
                <span
                  className={`inline-flex items-center rounded-full border px-2.5 py-0.5 text-[11px] font-semibold ${
                    notification.isRead
                      ? 'border-slate-200 bg-slate-100 text-slate-700'
                      : 'border-blue-200 bg-blue-50 text-blue-700'
                  }`}
                >
                  {notification.isRead ? 'Read' : 'Unread'}
                </span>
                {notification.relatedEntityType && (
                  <span className="rounded-md bg-slate-100 px-2 py-0.5 text-[11px] text-slate-600">
                    Ref: {notification.relatedEntityType}
                    {notification.relatedEntityId ? ` #${notification.relatedEntityId}` : ''}
                  </span>
                )}
              </div>

              <div className="rounded-xl border border-slate-200 bg-slate-50/70 p-4 text-sm leading-relaxed text-slate-800 whitespace-pre-line">
                {notification.message}
              </div>

              <dl className="grid grid-cols-1 gap-3 text-xs text-slate-600 sm:grid-cols-2">
                <div className="flex items-center gap-1.5">
                  <Clock className="h-3.5 w-3.5 text-slate-400" />
                  <span>
                    Received: <strong className="text-slate-900">{formatDateTime(notification.createdAt)}</strong>
                  </span>
                </div>
                {notification.readAt && (
                  <div>
                    Read at: <strong className="text-slate-900">{formatDateTime(notification.readAt)}</strong>
                  </div>
                )}
              </dl>

              {(safeExternalActionUrl || safeInternalActionPath) && (
                <div>
                  {safeExternalActionUrl ? (
                    <a
                      href={safeExternalActionUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="inline-flex items-center gap-1.5 rounded-lg border border-blue-200 bg-blue-50 px-3.5 py-2 text-xs font-semibold text-blue-800 hover:bg-blue-100"
                    >
                      Open Related Link
                      <ExternalLink className="h-3.5 w-3.5" />
                    </a>
                  ) : (
                    <Link
                      to={safeInternalActionPath}
                      onClick={onClose}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-blue-200 bg-blue-50 px-3.5 py-2 text-xs font-semibold text-blue-800 hover:bg-blue-100"
                    >
                      Go to Related Page
                      <ExternalLink className="h-3.5 w-3.5" />
                    </Link>
                  )}
                </div>
              )}
            </>
          ) : null}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-slate-50 px-6 py-4">
          <div className="flex flex-wrap gap-2">
            {notification && !notification.isRead && (
              <button
                type="button"
                disabled={Boolean(busyAction)}
                onClick={() => onMarkAsRead?.(notification.id)}
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-50"
              >
                <Check className="h-3.5 w-3.5" />
                Mark as Read
              </button>
            )}
            {notification && (
              <button
                type="button"
                disabled={Boolean(busyAction)}
                onClick={() => onDelete?.(notification)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50 disabled:opacity-50"
              >
                <Trash2 className="h-3.5 w-3.5" />
                Delete
              </button>
            )}
          </div>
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
