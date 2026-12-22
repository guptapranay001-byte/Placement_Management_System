import { useCallback, useEffect, useRef, useState } from 'react';
import {
  Bell,
  Search,
  Filter,
  RotateCcw,
  CheckCheck,
  Check,
  Trash2,
  Eye,
  ChevronLeft,
  ChevronRight,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { notificationService } from '../../services/notificationService';
import { useNotifications } from '../../context/NotificationContext';
import { useAuth } from '../../hooks/useAuth';
import { parseApiError } from '../../utils/apiError';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  NOTIFICATION_TYPE_OPTIONS,
  formatRelativeTime,
} from '../../features/notification/notificationUtils';
import {
  NotificationTypeIcon,
  NotificationTypePill,
} from '../../features/notification/NotificationTypeBadge';
import { NotificationDetailModal } from '../../features/notification/NotificationDetailModal';

const PAGE_SIZE = 10;

const INITIAL_FILTERS = {
  search: '',
  notificationType: '',
  isRead: '',
};

export default function NotificationCenter() {
  const { user } = useAuth();
  const notifContext = useNotifications();
  const skipSyncVersionRef = useRef(0);

  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [unreadCount, setUnreadCount] = useState(0);
  const [pagedNotifications, setPagedNotifications] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  // Details modal
  const [detailOpen, setDetailOpen] = useState(false);
  const [selectedId, setSelectedId] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [detailData, setDetailData] = useState(null);

  // Action busy + confirmations
  const [busyAction, setBusyAction] = useState('');
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleteReadConfirmOpen, setDeleteReadConfirmOpen] = useState(false);

  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const loadNotifications = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'createdAt,desc',
    };
    if (appliedFilters.search.trim()) params.search = appliedFilters.search.trim();
    if (appliedFilters.notificationType) {
      params.notificationType = appliedFilters.notificationType;
    }
    if (appliedFilters.isRead === 'true') params.isRead = true;
    if (appliedFilters.isRead === 'false') params.isRead = false;

    const [listRes, countRes] = await Promise.allSettled([
      notificationService.getMyNotifications(params),
      notificationService.getUnreadCount(),
    ]);

    if (listRes.status === 'fulfilled') {
      setPagedNotifications(
        listRes.value || {
          content: [],
          page: 0,
          size: PAGE_SIZE,
          totalElements: 0,
          totalPages: 0,
          last: true,
        }
      );
    } else {
      const parsed = parseApiError(listRes.reason, 'Unable to load notifications');
      setError(parsed.message);
      setPagedNotifications((prev) => ({ ...prev, content: [] }));
    }

    if (countRes.status === 'fulfilled') {
      const count = countRes.value?.unreadCount ?? 0;
      setUnreadCount(count);
      notifContext?.setUnreadCount?.(count);
    }

    setLoading(false);
  }, [appliedFilters, page]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    loadNotifications();
  }, [loadNotifications]);

  useEffect(() => {
    const incomingVersion = notifContext?.syncVersion ?? 0;
    if (incomingVersion > skipSyncVersionRef.current) {
      skipSyncVersionRef.current = incomingVersion;
      loadNotifications();
    }
  }, [notifContext?.syncVersion, loadNotifications]);

  const notifyNavbarSync = async () => {
    if (!notifContext?.notifyChanged) return;
    skipSyncVersionRef.current = (notifContext.syncVersion ?? 0) + 1;
    await notifContext.notifyChanged();
  };

  const fetchNotificationDetails = useCallback(async (id) => {
    setDetailLoading(true);
    setDetailError('');
    try {
      const details = await notificationService.getMyNotificationById(id);
      setDetailData(details);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load notification details');
      setDetailError(parsed.message);
      setDetailData(null);
    } finally {
      setDetailLoading(false);
    }
  }, []);

  const handleOpenDetails = (id) => {
    setSelectedId(id);
    setDetailOpen(true);
    fetchNotificationDetails(id);
  };

  const handleMarkAsRead = async (id) => {
    setBusyAction(`read-${id}`);
    setActionError('');
    setActionSuccess('');
    try {
      const updated = await notificationService.markAsRead(id);
      if (detailOpen && selectedId === id) {
        setDetailData(updated);
      }
      await loadNotifications();
      await notifyNavbarSync();
    } catch (err) {
      setActionError(parseApiError(err, 'Unable to mark notification as read').message);
    } finally {
      setBusyAction('');
    }
  };

  const handleMarkAllAsRead = async () => {
    if (unreadCount === 0) return;
    setBusyAction('read-all');
    setActionError('');
    setActionSuccess('');
    try {
      const result = await notificationService.markAllAsRead();
      const count = result?.affectedCount ?? 0;
      setActionSuccess(
        count > 0
          ? `Marked ${count} unread notification${count === 1 ? '' : 's'} as read.`
          : 'All notifications are already marked as read.'
      );
      if (detailData) {
        setDetailData((prev) => (prev ? { ...prev, isRead: true } : prev));
      }
      await loadNotifications();
      await notifyNavbarSync();
    } catch (err) {
      setActionError(parseApiError(err, 'Unable to mark all notifications as read').message);
    } finally {
      setBusyAction('');
    }
  };

  const handleConfirmDeleteOne = async () => {
    if (!deleteTarget) return;
    setBusyAction('delete-one');
    setActionError('');
    setActionSuccess('');
    try {
      await notificationService.deleteNotification(deleteTarget.id);
      setActionSuccess(`Deleted notification "${deleteTarget.title}".`);
      if (detailOpen && selectedId === deleteTarget.id) {
        setDetailOpen(false);
        setSelectedId(null);
        setDetailData(null);
      }
      setDeleteTarget(null);
      await loadNotifications();
      await notifyNavbarSync();
    } catch (err) {
      setActionError(parseApiError(err, 'Unable to delete notification').message);
      setDeleteTarget(null);
    } finally {
      setBusyAction('');
    }
  };

  const handleConfirmDeleteAllRead = async () => {
    setBusyAction('delete-read');
    setActionError('');
    setActionSuccess('');
    try {
      const result = await notificationService.deleteReadNotifications();
      const count = result?.affectedCount ?? 0;
      setDeleteReadConfirmOpen(false);
      setActionSuccess(
        count > 0
          ? `Deleted ${count} read notification${count === 1 ? '' : 's'}.`
          : 'No read notifications available to delete.'
      );
      if (detailData?.isRead) {
        setDetailOpen(false);
        setSelectedId(null);
        setDetailData(null);
      }
      await loadNotifications();
      await notifyNavbarSync();
    } catch (err) {
      setActionError(parseApiError(err, 'Unable to delete read notifications').message);
      setDeleteReadConfirmOpen(false);
    } finally {
      setBusyAction('');
    }
  };

  const handleApplyFilters = (e) => {
    e.preventDefault();
    setPage(0);
    setAppliedFilters({ ...filters });
  };

  const handleResetFilters = () => {
    setFilters(INITIAL_FILTERS);
    setAppliedFilters(INITIAL_FILTERS);
    setPage(0);
  };

  const notifications = pagedNotifications.content || [];
  const hasAnyReadVisibleOrPossible = notifications.some((n) => n.isRead) || appliedFilters.isRead === 'true';

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Bell className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Notifications
              </h1>
              <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                {unreadCount} unread
              </span>
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Stay updated on placement drives, application updates, interviews, offers, and official cell announcements.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              disabled={unreadCount === 0 || Boolean(busyAction)}
              onClick={handleMarkAllAsRead}
              className="inline-flex items-center gap-1.5 rounded-lg border border-blue-300 bg-blue-50 px-3.5 py-2 text-xs font-semibold text-blue-800 hover:bg-blue-100 disabled:opacity-50"
            >
              <CheckCheck className="h-3.5 w-3.5" />
              Mark All Read
            </button>

            <button
              type="button"
              disabled={Boolean(busyAction) || (!hasAnyReadVisibleOrPossible && pagedNotifications.totalElements === 0)}
              onClick={() => setDeleteReadConfirmOpen(true)}
              className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50 disabled:opacity-50"
            >
              <Trash2 className="h-3.5 w-3.5" />
              Delete All Read
            </button>
          </div>
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <div className="lg:col-span-2">
              <label className="block text-xs font-medium text-slate-600">Search</label>
              <div className="relative mt-1">
                <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
                <input
                  type="text"
                  placeholder="Search title or message..."
                  value={filters.search}
                  onChange={(e) => setFilters((prev) => ({ ...prev, search: e.target.value }))}
                  className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Type</label>
              <select
                value={filters.notificationType}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, notificationType: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {NOTIFICATION_TYPE_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Read Status</label>
              <select
                value={filters.isRead}
                onChange={(e) => setFilters((prev) => ({ ...prev, isRead: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Notifications</option>
                <option value="false">Unread Only</option>
                <option value="true">Read Only</option>
              </select>
            </div>
          </div>

          <div className="mt-3 flex justify-end gap-2">
            <button
              type="button"
              onClick={handleResetFilters}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              Reset
            </button>
            <button
              type="submit"
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              <Filter className="h-3.5 w-3.5" />
              Apply Filters
            </button>
          </div>
        </form>
      </header>

      {actionSuccess && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
          <div className="flex items-start gap-2">
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
            <span>{actionSuccess}</span>
          </div>
          <button
            type="button"
            onClick={() => setActionSuccess('')}
            className="text-xs font-semibold text-emerald-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {(actionError || error) && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{actionError || error}</span>
          </div>
          {error && (
            <button
              type="button"
              onClick={loadNotifications}
              className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
            >
              Retry
            </button>
          )}
        </div>
      )}

      {loading ? (
        <div className="space-y-3">
          {[1, 2, 3, 4].map((i) => (
            <div key={i} className="h-24 animate-pulse rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : notifications.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <Bell className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Notifications Found
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            {appliedFilters.isRead === 'false'
              ? 'You are completely caught up — there are no unread notifications.'
              : 'No notifications matched your current filter criteria.'}
          </p>
        </div>
      ) : (
        <>
          <div className="space-y-3">
            {notifications.map((note) => (
              <article
                key={note.id}
                className={`rounded-xl border p-4 shadow-sm transition ${
                  note.isRead
                    ? 'border-slate-200 bg-white hover:border-slate-300'
                    : 'border-blue-200 bg-blue-50/40 hover:border-blue-300'
                }`}
              >
                <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                  <div className="flex min-w-0 items-start gap-3.5">
                    <NotificationTypeIcon notificationType={note.notificationType} />
                    <div className="min-w-0 space-y-1">
                      <div className="flex flex-wrap items-center gap-2">
                        {!note.isRead && (
                          <span
                            title="Unread"
                            className="h-2 w-2 shrink-0 rounded-full bg-blue-600"
                          />
                        )}
                        <h2
                          className={`text-sm ${
                            note.isRead
                              ? 'font-medium text-slate-800'
                              : 'font-bold text-slate-950'
                          }`}
                        >
                          {note.title}
                        </h2>
                        <NotificationTypePill notificationType={note.notificationType} />
                      </div>
                      <p className="line-clamp-2 text-xs leading-relaxed text-slate-600">
                        {note.message}
                      </p>
                      <p className="text-[11px] text-slate-500">
                        {formatRelativeTime(note.createdAt)}
                        {note.isRead && note.readAt
                          ? ` · Read ${formatRelativeTime(note.readAt)}`
                          : ''}
                      </p>
                    </div>
                  </div>

                  <div className="flex shrink-0 flex-wrap items-center gap-1.5">
                    <button
                      type="button"
                      onClick={() => handleOpenDetails(note.id)}
                      className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <Eye className="h-3.5 w-3.5" />
                      View
                    </button>
                    {!note.isRead && (
                      <button
                        type="button"
                        disabled={Boolean(busyAction)}
                        onClick={() => handleMarkAsRead(note.id)}
                        title="Mark as read"
                        className="inline-flex items-center gap-1 rounded-lg border border-blue-200 bg-white px-2.5 py-1.5 text-xs font-semibold text-blue-700 hover:bg-blue-50 disabled:opacity-50"
                      >
                        <Check className="h-3.5 w-3.5" />
                        Mark Read
                      </button>
                    )}
                    <button
                      type="button"
                      disabled={Boolean(busyAction)}
                      onClick={() => setDeleteTarget(note)}
                      title="Delete notification"
                      className="rounded-lg border border-red-200 bg-white p-1.5 text-red-700 hover:bg-red-50 disabled:opacity-50"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              </article>
            ))}
          </div>

          {pagedNotifications.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedNotifications.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedNotifications.totalPages}</strong> (
                {pagedNotifications.totalElements} notifications)
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={page === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Previous
                </button>
                <button
                  type="button"
                  disabled={pagedNotifications.last}
                  onClick={() => setPage((p) => p + 1)}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          )}
        </>
      )}

      <NotificationDetailModal
        open={detailOpen}
        loading={detailLoading}
        error={detailError}
        notification={detailData}
        busyAction={busyAction}
        userRole={user?.role || ''}
        onClose={() => {
          setDetailOpen(false);
          setSelectedId(null);
          setDetailData(null);
        }}
        onRetry={() => selectedId && fetchNotificationDetails(selectedId)}
        onMarkAsRead={handleMarkAsRead}
        onDelete={(note) => setDeleteTarget(note)}
      />

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete Notification"
        description={
          deleteTarget
            ? `Permanently delete notification "${deleteTarget.title}"?`
            : ''
        }
        confirmLabel="Yes, Delete"
        variant="danger"
        confirmLoading={busyAction === 'delete-one'}
        onConfirm={handleConfirmDeleteOne}
        onCancel={() => {
          if (busyAction !== 'delete-one') setDeleteTarget(null);
        }}
      />

      <ConfirmDialog
        open={deleteReadConfirmOpen}
        title="Delete All Read Notifications"
        description="Permanently delete all notifications you have already read? Unread notifications will remain untouched."
        confirmLabel="Delete Read Notifications"
        variant="danger"
        confirmLoading={busyAction === 'delete-read'}
        onConfirm={handleConfirmDeleteAllRead}
        onCancel={() => {
          if (busyAction !== 'delete-read') setDeleteReadConfirmOpen(false);
        }}
      />
    </div>
  );
}
