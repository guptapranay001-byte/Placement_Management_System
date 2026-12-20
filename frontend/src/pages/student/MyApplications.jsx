import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Briefcase,
  Building2,
  CalendarClock,
  ChevronLeft,
  ChevronRight,
  CheckCircle2,
  Compass,
  Eye,
  FileText,
  RotateCcw,
  AlertTriangle,
  ArrowRight,
  ArrowUpDown,
} from 'lucide-react';
import { applicationService } from '../../services/applicationService';
import {
  formatDateTime,
  sanitizeStudentActionError,
} from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  APPLICATION_STATUS_OPTIONS,
  canWithdrawApplication,
  getApplicationNextStep,
  getWithdrawRestrictionMessage,
} from '../../features/application/applicationUtils';
import { ApplicationDetailsModal } from '../../features/application/ApplicationDetailsModal';

const PAGE_SIZE = 10;

export default function MyApplications() {
  const [statusFilter, setStatusFilter] = useState('');
  const [sortOrder, setSortOrder] = useState('appliedAt,desc');
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [profileMissing, setProfileMissing] = useState(false);
  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const [pagedApps, setPagedApps] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  // Details modal state
  const [detailModalOpen, setDetailModalOpen] = useState(false);
  const [selectedAppId, setSelectedAppId] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [detailData, setDetailData] = useState(null);

  // Withdraw confirmation state
  const [withdrawTarget, setWithdrawTarget] = useState(null);
  const [withdrawing, setWithdrawing] = useState(false);

  const loadApplications = useCallback(async () => {
    setLoading(true);
    setError('');
    setProfileMissing(false);

    const params = {
      page,
      size: PAGE_SIZE,
      sort: sortOrder,
    };
    if (statusFilter) {
      params.status = statusFilter;
    }

    try {
      const response = await applicationService.getMyApplications(params);
      setPagedApps(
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
      if (err?.response?.status === 404) {
        setProfileMissing(true);
      } else {
        setError(sanitizeStudentActionError(err, 'Unable to load your applications'));
      }
      setPagedApps((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [page, sortOrder, statusFilter]);

  useEffect(() => {
    loadApplications();
  }, [loadApplications]);

  const fetchApplicationDetails = useCallback(async (applicationId) => {
    setDetailLoading(true);
    setDetailError('');
    try {
      const details = await applicationService.getMyApplicationById(applicationId);
      setDetailData(details);
    } catch (err) {
      setDetailError(sanitizeStudentActionError(err, 'Unable to load application details'));
      setDetailData(null);
    } finally {
      setDetailLoading(false);
    }
  }, []);

  const handleOpenDetails = (applicationId) => {
    setSelectedAppId(applicationId);
    setDetailData(null);
    setDetailModalOpen(true);
    fetchApplicationDetails(applicationId);
  };

  const handleCloseDetails = () => {
    setDetailModalOpen(false);
    setSelectedAppId(null);
    setDetailData(null);
    setDetailError('');
  };

  const handleConfirmWithdraw = async () => {
    if (!withdrawTarget) return;
    setWithdrawing(true);
    setActionError('');
    setActionSuccess('');

    try {
      const updated = await applicationService.withdrawApplication(withdrawTarget.id);
      setActionSuccess(
        `Application for ${updated.jobTitle || withdrawTarget.jobTitle} at ${
          updated.companyName || withdrawTarget.companyName
        } has been withdrawn.`
      );
      setWithdrawTarget(null);

      if (detailModalOpen && selectedAppId === updated.id) {
        setDetailData(updated);
      }
      await loadApplications();
    } catch (err) {
      setActionError(sanitizeStudentActionError(err, 'Unable to withdraw application'));
      setWithdrawTarget(null);
    } finally {
      setWithdrawing(false);
    }
  };

  const handleStatusChange = (nextStatus) => {
    setStatusFilter(nextStatus);
    setPage(0);
  };

  if (profileMissing) {
    return (
      <div className="mx-auto max-w-3xl rounded-xl border border-amber-200 bg-amber-50 p-6 shadow-sm">
        <div className="flex items-start gap-3">
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" />
          <div>
            <h1 className="text-base font-semibold text-amber-950">
              Complete Your Student Profile First
            </h1>
            <p className="mt-1 text-sm text-amber-900">
              Create your student profile before browsing drives, submitting applications, and tracking application progress.
            </p>
            <Link
              to="/student/profile"
              className="mt-4 inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              Create Profile
              <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const applications = pagedApps.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      {/* Header & Filters */}
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Briefcase className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                My Applications
              </h1>
              {!loading && (
                <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                  {pagedApps.totalElements || 0} total
                </span>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Monitor your placement drive applications, review decision notes, and manage active submissions.
            </p>
          </div>

          <Link
            to="/student/drives"
            className="inline-flex w-fit items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
          >
            <Compass className="h-4 w-4" />
            Browse Open Drives
          </Link>
        </div>

        <div className="mt-5 flex flex-col gap-3 border-t border-slate-100 pt-4 lg:flex-row lg:items-center lg:justify-between">
          <div className="flex flex-wrap items-center gap-2">
            {APPLICATION_STATUS_OPTIONS.map((option) => {
              const active = statusFilter === option.value;
              return (
                <button
                  key={option.value || 'ALL'}
                  type="button"
                  onClick={() => handleStatusChange(option.value)}
                  className={`rounded-full border px-3 py-1.5 text-xs font-semibold transition ${
                    active
                      ? 'border-blue-700 bg-blue-700 text-white'
                      : 'border-slate-200 bg-slate-50 text-slate-700 hover:border-slate-300 hover:bg-slate-100'
                  }`}
                >
                  {option.label}
                </button>
              );
            })}
          </div>

          <div className="flex items-center gap-2">
            <ArrowUpDown className="h-3.5 w-3.5 text-slate-500" />
            <label htmlFor="applications-sort" className="text-xs font-medium text-slate-600">
              Sort:
            </label>
            <select
              id="applications-sort"
              value={sortOrder}
              onChange={(e) => {
                setSortOrder(e.target.value);
                setPage(0);
              }}
              className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-medium text-slate-800 focus:border-blue-600 focus:outline-none"
            >
              <option value="appliedAt,desc">Newest First</option>
              <option value="appliedAt,asc">Oldest First</option>
            </select>
          </div>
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

      {actionError && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{actionError}</span>
          </div>
          <button
            type="button"
            onClick={() => setActionError('')}
            className="text-xs font-semibold text-red-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {error && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={loadApplications}
            className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
          >
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <div className="space-y-3">
          {[1, 2, 3, 4].map((item) => (
            <div
              key={item}
              className="h-32 animate-pulse rounded-xl border border-slate-200 bg-white p-5"
            />
          ))}
        </div>
      ) : applications.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <Briefcase className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            {statusFilter ? 'No Applications Match This Status' : 'No Applications Submitted Yet'}
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            {statusFilter
              ? 'Try selecting another application status filter to view your records.'
              : 'Explore currently open placement drives and submit your first application.'}
          </p>
          <div className="mt-4 flex justify-center gap-2">
            {statusFilter ? (
              <button
                type="button"
                onClick={() => handleStatusChange('')}
                className="rounded-lg border border-slate-300 px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                Show All Applications
              </button>
            ) : (
              <Link
                to="/student/drives"
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
              >
                Browse Open Drives
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            )}
          </div>
        </div>
      ) : (
        <>
          <div className="space-y-3">
            {applications.map((app) => {
              const withdrawable = canWithdrawApplication(app.status);
              const restrictionMsg = getWithdrawRestrictionMessage(app.status);
              const nextStep = getApplicationNextStep(app.status);

              return (
                <article
                  key={app.id}
                  className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
                >
                  <div className="flex flex-col gap-4 md:flex-row md:items-center md:justify-between">
                    <div className="min-w-0 space-y-2">
                      <div className="flex flex-wrap items-center gap-2.5">
                        <h2 className="text-base font-semibold text-slate-900">
                          {app.jobTitle}
                        </h2>
                        <StatusBadge status={app.status} />
                      </div>

                      <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-slate-600">
                        <span className="inline-flex items-center gap-1 font-medium text-slate-800">
                          <Building2 className="h-3.5 w-3.5 text-slate-400" />
                          {app.companyName}
                        </span>
                        <span className="inline-flex items-center gap-1">
                          <CalendarClock className="h-3.5 w-3.5 text-slate-400" />
                          Applied: {formatDateTime(app.appliedAt)}
                        </span>
                        {app.withdrawnAt && (
                          <span className="inline-flex items-center gap-1 text-slate-500">
                            Withdrawn: {formatDateTime(app.withdrawnAt)}
                          </span>
                        )}
                        <span className="inline-flex items-center gap-1">
                          <FileText className="h-3.5 w-3.5 text-slate-400" />
                          {app.resumeAvailable
                            ? app.resumeOriginalFilename || 'Resume attached'
                            : 'No resume attached'}
                        </span>
                      </div>

                      {nextStep && (
                        <p className="text-xs text-slate-500">{nextStep}</p>
                      )}

                      {app.rejectionReason && (
                        <p className="rounded-lg border border-red-100 bg-red-50 px-3 py-1.5 text-xs text-red-800">
                          <strong className="font-semibold">Decision note:</strong>{' '}
                          {app.rejectionReason}
                        </p>
                      )}
                    </div>

                    <div className="flex shrink-0 flex-wrap items-center gap-2">
                      {app.driveId && (
                        <Link
                          to={`/student/drives/${app.driveId}`}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-blue-200 bg-blue-50 px-3 py-2 text-xs font-semibold text-blue-800 hover:bg-blue-100"
                        >
                          View Drive
                        </Link>
                      )}
                      <button
                        type="button"
                        onClick={() => handleOpenDetails(app.id)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                      >
                        <Eye className="h-3.5 w-3.5" />
                        View Details
                      </button>

                      {withdrawable ? (
                        <button
                          type="button"
                          onClick={() => setWithdrawTarget(app)}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50"
                        >
                          <RotateCcw className="h-3.5 w-3.5" />
                          Withdraw
                        </button>
                      ) : (
                        <span
                          title={restrictionMsg}
                          className="inline-flex cursor-not-allowed items-center gap-1 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-medium text-slate-400"
                        >
                          Withdraw Unavailable
                        </span>
                      )}
                    </div>
                  </div>
                </article>
              );
            })}
          </div>

          {pagedApps.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedApps.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedApps.totalPages}</strong> (
                {pagedApps.totalElements} applications)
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
                  disabled={pagedApps.last}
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

      <ApplicationDetailsModal
        open={detailModalOpen}
        loading={detailLoading}
        error={detailError}
        application={detailData}
        withdrawing={withdrawing}
        onClose={handleCloseDetails}
        onRetry={() => selectedAppId && fetchApplicationDetails(selectedAppId)}
        onRequestWithdraw={(app) => setWithdrawTarget(app)}
      />

      <ConfirmDialog
        open={Boolean(withdrawTarget)}
        title="Withdraw Application"
        description={
          withdrawTarget
            ? `Are you sure you want to withdraw your application for ${withdrawTarget.jobTitle} at ${withdrawTarget.companyName}? Withdrawn applications cannot be reopened.`
            : ''
        }
        confirmLabel="Yes, Withdraw Application"
        cancelLabel="Keep Application"
        variant="danger"
        confirmLoading={withdrawing}
        onConfirm={handleConfirmWithdraw}
        onCancel={() => {
          if (!withdrawing) setWithdrawTarget(null);
        }}
      />
    </div>
  );
}
