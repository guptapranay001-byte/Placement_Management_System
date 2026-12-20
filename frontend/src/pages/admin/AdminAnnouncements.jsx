import { useCallback, useEffect, useState } from 'react';
import {
  Megaphone,
  Plus,
  Search,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Eye,
  Users,
  Bell,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { notificationService } from '../../services/notificationService';
import { useNotifications } from '../../context/NotificationContext';
import { parseApiError } from '../../utils/apiError';
import { formatDateTime } from '../../features/placement/driveFormatters';
import {
  NOTIFICATION_TYPE_OPTIONS,
  formatRelativeTime,
} from '../../features/notification/notificationUtils';
import { NotificationTypePill } from '../../features/notification/NotificationTypeBadge';
import { AnnouncementFormModal } from '../../features/admin/AnnouncementFormModal';
import { AnnouncementDetailModal } from '../../features/admin/AnnouncementDetailModal';

const PAGE_SIZE = 10;

const INITIAL_AUDIT_FILTERS = {
  search: '',
  recipientRole: '',
  notificationType: '',
  isRead: '',
  recipientUserId: '',
};

export default function AdminAnnouncements() {
  const notifContext = useNotifications();
  const [activeTab, setActiveTab] = useState('announcements');

  // Announcements Tab State
  const [annPage, setAnnPage] = useState(0);
  const [annLoading, setAnnLoading] = useState(true);
  const [annError, setAnnError] = useState('');
  const [pagedAnnouncements, setPagedAnnouncements] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  // System Notification Log Tab State
  const [auditFilters, setAuditFilters] = useState(INITIAL_AUDIT_FILTERS);
  const [appliedAuditFilters, setAppliedAuditFilters] = useState(INITIAL_AUDIT_FILTERS);
  const [auditPage, setAuditPage] = useState(0);
  const [auditLoading, setAuditLoading] = useState(false);
  const [auditError, setAuditError] = useState('');
  const [pagedAudit, setPagedAudit] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  // Create & Detail Modals
  const [createOpen, setCreateOpen] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [formApiError, setFormApiError] = useState('');
  const [formFieldErrors, setFormFieldErrors] = useState({});
  const [selectedAnnouncement, setSelectedAnnouncement] = useState(null);

  const [actionSuccess, setActionSuccess] = useState('');

  const loadAnnouncements = useCallback(async () => {
    setAnnLoading(true);
    setAnnError('');
    try {
      const response = await notificationService.getAdminAnnouncements({
        page: annPage,
        size: PAGE_SIZE,
        sort: 'createdAt,desc',
      });
      setPagedAnnouncements(
        response || {
          content: [],
          page: 0,
          size: PAGE_SIZE,
          totalElements: 0,
          totalPages: 0,
          last: true,
        }
      );
    } catch (err) {
      setAnnError(parseApiError(err, 'Unable to load announcements').message);
      setPagedAnnouncements((prev) => ({ ...prev, content: [] }));
    } finally {
      setAnnLoading(false);
    }
  }, [annPage]);

  const loadSystemNotifications = useCallback(async () => {
    setAuditLoading(true);
    setAuditError('');

    const params = {
      page: auditPage,
      size: PAGE_SIZE,
      sort: 'createdAt,desc',
    };
    if (appliedAuditFilters.search.trim()) {
      params.search = appliedAuditFilters.search.trim();
    }
    if (appliedAuditFilters.recipientRole) {
      params.recipientRole = appliedAuditFilters.recipientRole;
    }
    if (appliedAuditFilters.notificationType) {
      params.notificationType = appliedAuditFilters.notificationType;
    }
    if (appliedAuditFilters.isRead === 'true') params.isRead = true;
    if (appliedAuditFilters.isRead === 'false') params.isRead = false;
    if (appliedAuditFilters.recipientUserId.trim()) {
      const uid = Number.parseInt(appliedAuditFilters.recipientUserId.trim(), 10);
      if (!Number.isNaN(uid)) params.recipientUserId = uid;
    }

    try {
      const response = await notificationService.getAdminNotifications(params);
      setPagedAudit(
        response || {
          content: [],
          page: 0,
          size: PAGE_SIZE,
          totalElements: 0,
          totalPages: 0,
          last: true,
        }
      );
    } catch (err) {
      setAuditError(parseApiError(err, 'Unable to load system notification log').message);
      setPagedAudit((prev) => ({ ...prev, content: [] }));
    } finally {
      setAuditLoading(false);
    }
  }, [appliedAuditFilters, auditPage]);

  useEffect(() => {
    loadAnnouncements();
  }, [loadAnnouncements]);

  useEffect(() => {
    if (activeTab === 'audit') {
      loadSystemNotifications();
    }
  }, [activeTab, loadSystemNotifications]);

  const handleCreateAnnouncement = async (payload) => {
    setSubmitting(true);
    setFormApiError('');
    setFormFieldErrors({});
    setActionSuccess('');

    try {
      const created = await notificationService.createAnnouncement(payload);
      setCreateOpen(false);
      setActionSuccess(
        `Announcement "${created.title}" broadcast to ${created.recipientCount} recipient${
          created.recipientCount === 1 ? '' : 's'
        }.`
      );
      setAnnPage(0);
      await loadAnnouncements();
      if (activeTab === 'audit') {
        await loadSystemNotifications();
      }
      await notifContext?.notifyChanged?.();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to send announcement');
      setFormApiError(parsed.message);
      setFormFieldErrors(parsed.validationErrors || {});
    } finally {
      setSubmitting(false);
    }
  };

  const announcements = pagedAnnouncements.content || [];
  const auditLogs = pagedAudit.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Megaphone className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Announcements & System Alerts
              </h1>
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Broadcast placement updates to targeted roles or users, review sent announcements, and audit system notification deliveries.
            </p>
          </div>

          <button
            type="button"
            onClick={() => {
              setFormApiError('');
              setFormFieldErrors({});
              setCreateOpen(true);
            }}
            className="inline-flex w-fit items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
          >
            <Plus className="h-4 w-4" />
            Create Announcement
          </button>
        </div>

        <div className="mt-5 flex flex-wrap gap-2 border-t border-slate-100 pt-4">
          <button
            type="button"
            onClick={() => setActiveTab('announcements')}
            className={`inline-flex items-center gap-1.5 rounded-lg px-4 py-2 text-xs font-semibold transition ${
              activeTab === 'announcements'
                ? 'bg-blue-700 text-white'
                : 'border border-slate-200 bg-slate-50 text-slate-700 hover:bg-slate-100'
            }`}
          >
            <Megaphone className="h-3.5 w-3.5" />
            Sent Announcements ({pagedAnnouncements.totalElements || 0})
          </button>

          <button
            type="button"
            onClick={() => setActiveTab('audit')}
            className={`inline-flex items-center gap-1.5 rounded-lg px-4 py-2 text-xs font-semibold transition ${
              activeTab === 'audit'
                ? 'bg-blue-700 text-white'
                : 'border border-slate-200 bg-slate-50 text-slate-700 hover:bg-slate-100'
            }`}
          >
            <Bell className="h-3.5 w-3.5" />
            System Delivery Log
          </button>
        </div>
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

      {activeTab === 'announcements' ? (
        <>
          {annError && (
            <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
              <div className="flex items-start gap-2">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <span>{annError}</span>
              </div>
              <button
                type="button"
                onClick={loadAnnouncements}
                className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
              >
                Retry
              </button>
            </div>
          )}

          {annLoading ? (
            <div className="space-y-3">
              {[1, 2, 3].map((i) => (
                <div key={i} className="h-24 animate-pulse rounded-xl border border-slate-200 bg-white" />
              ))}
            </div>
          ) : announcements.length === 0 ? (
            <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
              <Megaphone className="mx-auto h-9 w-9 text-slate-400" />
              <h2 className="mt-3 text-base font-semibold text-slate-900">
                No Announcements Sent Yet
              </h2>
              <p className="mt-1 text-sm text-slate-600">
                Broadcast a placement or general announcement to notify students, companies, or placement admins.
              </p>
            </div>
          ) : (
            <>
              <div className="space-y-3">
                {announcements.map((item) => (
                  <article
                    key={item.id}
                    className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
                  >
                    <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
                      <div className="min-w-0 space-y-1.5">
                        <div className="flex flex-wrap items-center gap-2.5">
                          <h2 className="text-base font-semibold text-slate-900">
                            {item.title}
                          </h2>
                          <NotificationTypePill notificationType={item.notificationType} />
                          <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700">
                            <Users className="h-3 w-3 text-slate-500" />
                            {item.recipientCount} delivered
                          </span>
                        </div>
                        <p className="line-clamp-2 text-xs text-slate-600">{item.message}</p>
                        <p className="text-[11px] text-slate-500">
                          Targets: <strong>{item.targetRoles || 'N/A'}</strong> · Sent by{' '}
                          {item.createdByName || `User #${item.createdByUserId}`} ·{' '}
                          {formatDateTime(item.createdAt)}
                        </p>
                      </div>

                      <button
                        type="button"
                        onClick={() => setSelectedAnnouncement(item)}
                        className="inline-flex w-fit shrink-0 items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                      >
                        <Eye className="h-3.5 w-3.5" />
                        View Details
                      </button>
                    </div>
                  </article>
                ))}
              </div>

              {pagedAnnouncements.totalPages > 1 && (
                <PaginationBar
                  page={pagedAnnouncements.page}
                  totalPages={pagedAnnouncements.totalPages}
                  totalElements={pagedAnnouncements.totalElements}
                  last={pagedAnnouncements.last}
                  onPrev={() => setAnnPage((p) => Math.max(0, p - 1))}
                  onNext={() => setAnnPage((p) => p + 1)}
                  unit="announcements"
                />
              )}
            </>
          )}
        </>
      ) : (
        <>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              setAuditPage(0);
              setAppliedAuditFilters({ ...auditFilters });
            }}
            className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm"
          >
            <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-5">
              <div>
                <label className="block text-xs font-medium text-slate-600">Search</label>
                <div className="relative mt-1">
                  <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
                  <input
                    type="text"
                    placeholder="Title or message..."
                    value={auditFilters.search}
                    onChange={(e) =>
                      setAuditFilters((prev) => ({ ...prev, search: e.target.value }))
                    }
                    className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600">
                  Recipient Role
                </label>
                <select
                  value={auditFilters.recipientRole}
                  onChange={(e) =>
                    setAuditFilters((prev) => ({ ...prev, recipientRole: e.target.value }))
                  }
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  <option value="">All Roles</option>
                  <option value="STUDENT">STUDENT</option>
                  <option value="COMPANY">COMPANY</option>
                  <option value="BRANCH_ADMIN">BRANCH_ADMIN</option>
                  <option value="SUPER_ADMIN">SUPER_ADMIN</option>
                </select>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600">Type</label>
                <select
                  value={auditFilters.notificationType}
                  onChange={(e) =>
                    setAuditFilters((prev) => ({
                      ...prev,
                      notificationType: e.target.value,
                    }))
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
                  value={auditFilters.isRead}
                  onChange={(e) =>
                    setAuditFilters((prev) => ({ ...prev, isRead: e.target.value }))
                  }
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  <option value="">All</option>
                  <option value="false">Unread</option>
                  <option value="true">Read</option>
                </select>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-600">
                  Recipient User ID
                </label>
                <input
                  type="number"
                  min={1}
                  placeholder="Any"
                  value={auditFilters.recipientUserId}
                  onChange={(e) =>
                    setAuditFilters((prev) => ({
                      ...prev,
                      recipientUserId: e.target.value,
                    }))
                  }
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </div>
            </div>

            <div className="mt-3 flex justify-end gap-2">
              <button
                type="button"
                onClick={() => {
                  setAuditFilters(INITIAL_AUDIT_FILTERS);
                  setAppliedAuditFilters(INITIAL_AUDIT_FILTERS);
                  setAuditPage(0);
                }}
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

          {auditError && (
            <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
              <div className="flex items-start gap-2">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <span>{auditError}</span>
              </div>
              <button
                type="button"
                onClick={loadSystemNotifications}
                className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
              >
                Retry
              </button>
            </div>
          )}

          {auditLoading ? (
            <div className="space-y-3">
              {[1, 2, 3].map((i) => (
                <div key={i} className="h-16 animate-pulse rounded-xl border border-slate-200 bg-white" />
              ))}
            </div>
          ) : auditLogs.length === 0 ? (
            <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
              <Bell className="mx-auto h-9 w-9 text-slate-400" />
              <h2 className="mt-3 text-base font-semibold text-slate-900">
                No System Notifications Matched
              </h2>
              <p className="mt-1 text-sm text-slate-600">
                Adjust filters to inspect system notification delivery records.
              </p>
            </div>
          ) : (
            <>
              <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-xs">
                    <thead className="bg-slate-50 text-left font-semibold uppercase tracking-wide text-slate-600">
                      <tr>
                        <th className="px-4 py-3">Recipient</th>
                        <th className="px-4 py-3">Notification</th>
                        <th className="px-4 py-3">Type</th>
                        <th className="px-4 py-3">Read Status</th>
                        <th className="px-4 py-3">Sent</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100">
                      {auditLogs.map((row) => (
                        <tr key={row.id} className="hover:bg-slate-50/70">
                          <td className="px-4 py-3">
                            <p className="font-semibold text-slate-900">{row.recipientName}</p>
                            <p className="text-slate-500">
                              {row.recipientEmail} · {row.recipientRole} (#{row.recipientUserId})
                            </p>
                          </td>
                          <td className="max-w-md px-4 py-3">
                            <p className="font-semibold text-slate-900">{row.title}</p>
                            <p className="line-clamp-2 text-slate-600">{row.message}</p>
                          </td>
                          <td className="px-4 py-3">
                            <NotificationTypePill notificationType={row.notificationType} />
                          </td>
                          <td className="px-4 py-3">
                            <span
                              className={`inline-flex rounded-full border px-2 py-0.5 text-[11px] font-semibold ${
                                row.isRead
                                  ? 'border-slate-200 bg-slate-100 text-slate-700'
                                  : 'border-blue-200 bg-blue-50 text-blue-700'
                              }`}
                            >
                              {row.isRead ? 'Read' : 'Unread'}
                            </span>
                          </td>
                          <td className="px-4 py-3 text-slate-600">
                            {formatRelativeTime(row.createdAt)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              </div>

              {pagedAudit.totalPages > 1 && (
                <PaginationBar
                  page={pagedAudit.page}
                  totalPages={pagedAudit.totalPages}
                  totalElements={pagedAudit.totalElements}
                  last={pagedAudit.last}
                  onPrev={() => setAuditPage((p) => Math.max(0, p - 1))}
                  onNext={() => setAuditPage((p) => p + 1)}
                  unit="records"
                />
              )}
            </>
          )}
        </>
      )}

      <AnnouncementFormModal
        open={createOpen}
        submitting={submitting}
        apiError={formApiError}
        apiFieldErrors={formFieldErrors}
        onClose={() => setCreateOpen(false)}
        onSubmit={handleCreateAnnouncement}
      />

      <AnnouncementDetailModal
        open={Boolean(selectedAnnouncement)}
        announcement={selectedAnnouncement}
        onClose={() => setSelectedAnnouncement(null)}
      />
    </div>
  );
}

function PaginationBar({ page, totalPages, totalElements, last, onPrev, onNext, unit }) {
  return (
    <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
      <span className="text-xs text-slate-600">
        Page <strong className="text-slate-900">{page + 1}</strong> of{' '}
        <strong className="text-slate-900">{totalPages}</strong> ({totalElements} {unit})
      </span>
      <div className="flex items-center gap-2">
        <button
          type="button"
          disabled={page === 0}
          onClick={onPrev}
          className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
        >
          <ChevronLeft className="h-3.5 w-3.5" />
          Previous
        </button>
        <button
          type="button"
          disabled={last}
          onClick={onNext}
          className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
        >
          Next
          <ChevronRight className="h-3.5 w-3.5" />
        </button>
      </div>
    </div>
  );
}
