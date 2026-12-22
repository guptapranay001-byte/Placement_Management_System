import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Calendar,
  Plus,
  Search,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Eye,
  Edit3,
  Award,
  Trash2,
  Video,
  MapPin,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { interviewService } from '../../services/interviewService';
import { applicationService } from '../../services/applicationService';
import { placementService } from '../../services/placementService';
import { companyService } from '../../services/companyService';
import { useAuth } from '../../hooks/useAuth';
import { parseApiError } from '../../utils/apiError';
import { fetchAllPages } from '../../utils/paginationUtils';
import {
  canDeleteInterviewsRole,
  canViewCompanyDirectoryRole,
  isSuperAdminRole,
} from '../../utils/roleRoutes';
import { getBranchLabel } from '../../features/admin/branchAdminUtils';
import { formatDateTime, formatEnumLabel } from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import { canScheduleInterviewForApplicationStatus } from '../../features/company/recruitmentUtils';
import {
  INTERVIEW_MODE_OPTIONS,
  INTERVIEW_STATUS_OPTIONS,
  INTERVIEW_TYPE_OPTIONS,
  canInterviewAcceptFeedback,
  isInterviewScheduleEditable,
} from '../../features/company/interviewUtils';
import { InterviewFormModal } from '../../features/company/InterviewFormModal';
import { InterviewFeedbackModal } from '../../features/company/InterviewFeedbackModal';
import { InterviewDetailsModal } from '../../features/company/InterviewDetailsModal';

const PAGE_SIZE = 10;

const INITIAL_FILTERS = {
  search: '',
  companyId: '',
  driveId: '',
  studentId: '',
  status: '',
  interviewType: '',
  interviewMode: '',
};

export default function AdminInterviews() {
  const { user } = useAuth();
  const isSuperAdmin = isSuperAdminRole(user?.role);
  const canDeleteInterviews = canDeleteInterviewsRole(user?.role);
  const canViewCompanies = canViewCompanyDirectoryRole(user?.role);
  const assignedBranchLabel = user?.branch ? getBranchLabel(user.branch) : 'Assigned Branch';

  const [searchParams, setSearchParams] = useSearchParams();
  const initialQueryAppId = searchParams.get('applicationId') || '';

  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pagedInterviews, setPagedInterviews] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  const [companyOptions, setCompanyOptions] = useState([]);
  const [driveOptions, setDriveOptions] = useState([]);
  const [eligibleApplications, setEligibleApplications] = useState([]);

  // Create / Edit modal state
  const [formOpen, setFormOpen] = useState(Boolean(initialQueryAppId));
  const [formMode, setFormMode] = useState('create');
  const [editingInterview, setEditingInterview] = useState(null);
  const [submittingForm, setSubmittingForm] = useState(false);
  const [formApiError, setFormApiError] = useState('');
  const [formFieldErrors, setFormFieldErrors] = useState({});

  // Details modal state
  const [detailOpen, setDetailOpen] = useState(false);
  const [selectedInterviewId, setSelectedInterviewId] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [detailData, setDetailData] = useState(null);
  const [updatingStatus, setUpdatingStatus] = useState(false);
  const [statusError, setStatusError] = useState('');

  // Feedback modal state
  const [feedbackOpen, setFeedbackOpen] = useState(false);
  const [feedbackTarget, setFeedbackTarget] = useState(null);
  const [submittingFeedback, setSubmittingFeedback] = useState(false);
  const [feedbackApiError, setFeedbackApiError] = useState('');
  const [feedbackFieldErrors, setFeedbackFieldErrors] = useState({});

  // Delete confirmation
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [deleting, setDeleting] = useState(false);

  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const loadReferenceOptions = useCallback(async () => {
    const companiesPromise = canViewCompanies
      ? fetchAllPages((pageParams) => companyService.listCompanies(pageParams))
      : Promise.resolve([]);
    const [coRes, drRes, appRes] = await Promise.allSettled([
      companiesPromise,
      fetchAllPages((pageParams) => placementService.getDrives(pageParams)),
      fetchAllPages((pageParams) => applicationService.getAdminApplications(pageParams)),
    ]);
    setCompanyOptions(coRes.status === 'fulfilled' ? coRes.value || [] : []);
    setDriveOptions(drRes.status === 'fulfilled' ? drRes.value || [] : []);
    const allApps = appRes.status === 'fulfilled' ? appRes.value || [] : [];
    setEligibleApplications(
      allApps.filter((app) => canScheduleInterviewForApplicationStatus(app.status))
    );
  }, [canViewCompanies]);

  const loadInterviews = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'scheduledAt,asc',
    };
    if (appliedFilters.search.trim()) params.search = appliedFilters.search.trim();
    if (isSuperAdmin && appliedFilters.companyId) {
      params.companyId = Number(appliedFilters.companyId);
    }
    if (appliedFilters.driveId) params.driveId = Number(appliedFilters.driveId);
    if (appliedFilters.studentId.trim()) {
      const sId = Number.parseInt(appliedFilters.studentId.trim(), 10);
      if (!Number.isNaN(sId)) params.studentId = sId;
    }
    if (appliedFilters.status) params.status = appliedFilters.status;
    if (appliedFilters.interviewType) params.interviewType = appliedFilters.interviewType;
    if (appliedFilters.interviewMode) params.interviewMode = appliedFilters.interviewMode;

    try {
      const response = await interviewService.getAdminInterviews(params);
      setPagedInterviews(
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
      const parsed = parseApiError(err, 'Unable to load interviews');
      setError(parsed.message);
      setPagedInterviews((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, isSuperAdmin, page]);

  useEffect(() => {
    loadReferenceOptions();
  }, [loadReferenceOptions]);

  useEffect(() => {
    loadInterviews();
  }, [loadInterviews]);

  const fetchInterviewDetails = useCallback(async (interviewId) => {
    setDetailLoading(true);
    setDetailError('');
    try {
      const details = await interviewService.getAdminInterviewById(interviewId);
      setDetailData(details);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load interview details');
      setDetailError(parsed.message);
      setDetailData(null);
    } finally {
      setDetailLoading(false);
    }
  }, []);

  const handleOpenDetails = (interviewId) => {
    setSelectedInterviewId(interviewId);
    setStatusError('');
    setDetailOpen(true);
    fetchInterviewDetails(interviewId);
  };

  const handleOpenCreateModal = () => {
    setFormMode('create');
    setEditingInterview(null);
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);
  };

  const handleOpenEditModal = async (interview) => {
    setFormApiError('');
    setFormFieldErrors({});
    let fullRecord = interview;
    if (!interview.internalRemarks && !interview.interviewerEmail) {
      try {
        fullRecord = await interviewService.getAdminInterviewById(interview.id);
      } catch {
        // Fallback to summary fields
      }
    }
    setFormMode('edit');
    setEditingInterview(fullRecord);
    setFormOpen(true);
  };

  const handleCloseForm = () => {
    setFormOpen(false);
    setEditingInterview(null);
    setFormApiError('');
    setFormFieldErrors({});
    if (searchParams.has('applicationId')) {
      const next = new URLSearchParams(searchParams);
      next.delete('applicationId');
      setSearchParams(next, { replace: true });
    }
  };

  const handleSubmitForm = async (payload, interviewId) => {
    setSubmittingForm(true);
    setFormApiError('');
    setFormFieldErrors({});
    setActionSuccess('');

    try {
      const saved =
        formMode === 'edit'
          ? await interviewService.updateAdminInterview(interviewId, payload)
          : await interviewService.scheduleAdminInterview(payload);

      setActionSuccess(
        formMode === 'edit'
          ? `Interview "${saved.roundName}" for ${saved.studentName} updated.`
          : `Interview "${saved.roundName}" scheduled for ${saved.studentName}.`
      );
      handleCloseForm();
      if (detailOpen && selectedInterviewId === saved.id) {
        setDetailData(saved);
      }
      await loadInterviews();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to save interview');
      setFormApiError(parsed.message);
      setFormFieldErrors(parsed.validationErrors || {});
    } finally {
      setSubmittingForm(false);
    }
  };

  const handleUpdateStatus = async (interviewId, payload) => {
    setUpdatingStatus(true);
    setStatusError('');
    setActionSuccess('');

    try {
      const updated = await interviewService.updateAdminInterviewStatus(
        interviewId,
        payload
      );
      setDetailData(updated);
      setActionSuccess(
        `Interview "${updated.roundName}" status updated to ${updated.status}.`
      );
      await loadInterviews();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update interview status');
      setStatusError(parsed.message);
    } finally {
      setUpdatingStatus(false);
    }
  };

  const handleOpenFeedback = async (interview) => {
    setFeedbackApiError('');
    setFeedbackFieldErrors({});
    let fullRecord = interview;
    if (interview.feedbackSubmitted && !interview.feedback) {
      try {
        fullRecord = await interviewService.getAdminInterviewById(interview.id);
      } catch {
        // Proceed cleanly
      }
    }
    setFeedbackTarget(fullRecord);
    setFeedbackOpen(true);
  };

  const handleSubmitFeedback = async (interviewId, payload) => {
    setSubmittingFeedback(true);
    setFeedbackApiError('');
    setFeedbackFieldErrors({});
    setActionSuccess('');

    try {
      const updated = await interviewService.submitAdminInterviewFeedback(
        interviewId,
        payload
      );
      setFeedbackOpen(false);
      setFeedbackTarget(null);
      if (detailOpen && selectedInterviewId === updated.id) {
        setDetailData(updated);
      }
      setActionSuccess(
        `Feedback submitted for ${updated.studentName} (${updated.roundName}).`
      );
      await loadInterviews();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to submit interview feedback');
      setFeedbackApiError(parsed.message);
      setFeedbackFieldErrors(parsed.validationErrors || {});
    } finally {
      setSubmittingFeedback(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setDeleting(true);
    setActionError('');
    setActionSuccess('');

    try {
      await interviewService.deleteAdminInterview(deleteTarget.id);
      setActionSuccess(
        `Interview "${deleteTarget.roundName}" for ${deleteTarget.studentName} deleted.`
      );
      if (detailOpen && selectedInterviewId === deleteTarget.id) {
        setDetailOpen(false);
        setSelectedInterviewId(null);
        setDetailData(null);
      }
      setDeleteTarget(null);
      await loadInterviews();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to delete interview');
      setActionError(parsed.message);
      setDeleteTarget(null);
    } finally {
      setDeleting(false);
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

  const interviews = pagedInterviews.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Calendar className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Manage Interviews
              </h1>
              {!loading && (
                <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                  {pagedInterviews.totalElements || 0} interviews
                </span>
              )}
              {!isSuperAdmin && (
                <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700">
                  Branch: {assignedBranchLabel}
                </span>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              {isSuperAdmin
                ? 'Coordinate interview schedules across companies and drives, moderate statuses, record feedback, or delete cancelled rounds.'
                : `Schedule, reschedule, update statuses, and record interview feedback for students in ${assignedBranchLabel}.`}
            </p>
          </div>

          <button
            type="button"
            onClick={handleOpenCreateModal}
            className="inline-flex w-fit items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
          >
            <Plus className="h-4 w-4" />
            Schedule Interview
          </button>
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-6">
            <div>
              <label className="block text-xs font-medium text-slate-600">Search</label>
              <div className="relative mt-1">
                <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
                <input
                  type="text"
                  placeholder="Student name or email..."
                  value={filters.search}
                  onChange={(e) => setFilters((prev) => ({ ...prev, search: e.target.value }))}
                  className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </div>
            </div>

            {isSuperAdmin && (
              <div>
                <label className="block text-xs font-medium text-slate-600">Company</label>
                <select
                  value={filters.companyId}
                  onChange={(e) =>
                    setFilters((prev) => ({ ...prev, companyId: e.target.value }))
                  }
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  <option value="">All Companies</option>
                  {companyOptions.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.companyName}
                    </option>
                  ))}
                </select>
              </div>
            )}

            <div>
              <label className="block text-xs font-medium text-slate-600">Drive</label>
              <select
                value={filters.driveId}
                onChange={(e) => setFilters((prev) => ({ ...prev, driveId: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Drives</option>
                {driveOptions.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.jobTitle} ({d.companyName})
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Status</label>
              <select
                value={filters.status}
                onChange={(e) => setFilters((prev) => ({ ...prev, status: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {INTERVIEW_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Type</label>
              <select
                value={filters.interviewType}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, interviewType: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Types</option>
                {INTERVIEW_TYPE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Mode</label>
              <select
                value={filters.interviewMode}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, interviewMode: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Modes</option>
                {INTERVIEW_MODE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <label className="text-xs font-medium text-slate-600">Student ID:</label>
              <input
                type="number"
                min={1}
                placeholder="Any"
                value={filters.studentId}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, studentId: e.target.value }))
                }
                className="w-24 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div className="flex gap-2">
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
              onClick={loadInterviews}
              className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
            >
              Retry
            </button>
          )}
        </div>
      )}

      {loading ? (
        <div className="space-y-3">
          {[1, 2, 3].map((i) => (
            <div key={i} className="h-28 animate-pulse rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : interviews.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <Calendar className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Interviews Found
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            Schedule an interview for an eligible application or adjust filters.
          </p>
        </div>
      ) : (
        <>
          <div className="space-y-3">
            {interviews.map((item) => (
              <article
                key={item.id}
                className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
              >
                <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                  <div className="min-w-0 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2.5">
                      <h2 className="text-base font-semibold text-slate-900">
                        {item.studentName}
                      </h2>
                      <StatusBadge status={item.status} />
                      <span className="rounded-md bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-700">
                        Round {item.roundNumber}: {item.roundName}
                      </span>
                      {item.feedbackSubmitted && item.recommendation && (
                        <StatusBadge status={item.recommendation} />
                      )}
                    </div>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
                      <span className="font-semibold text-slate-800">
                        {item.companyName} — {item.jobTitle}
                      </span>
                      <span>{formatEnumLabel(item.interviewType)}</span>
                      <span>
                        {formatDateTime(item.scheduledAt)} ({item.durationMinutes} min)
                      </span>
                      {item.interviewMode === 'ONLINE' ? (
                        <span className="inline-flex items-center gap-1">
                          <Video className="h-3.5 w-3.5 text-slate-400" />
                          Online
                        </span>
                      ) : (
                        <span className="inline-flex items-center gap-1">
                          <MapPin className="h-3.5 w-3.5 text-slate-400" />
                          {item.interviewLocation || 'Offline'}
                        </span>
                      )}
                    </div>
                  </div>

                  <div className="flex shrink-0 flex-wrap items-center gap-2">
                    <button
                      type="button"
                      onClick={() => handleOpenDetails(item.id)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <Eye className="h-3.5 w-3.5" />
                      Details / Status
                    </button>
                    {isInterviewScheduleEditable(item.status) && (
                      <button
                        type="button"
                        onClick={() => handleOpenEditModal(item)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                      >
                        <Edit3 className="h-3.5 w-3.5" />
                        Reschedule
                      </button>
                    )}
                    {canInterviewAcceptFeedback(item.status) && (
                      <button
                        type="button"
                        onClick={() => handleOpenFeedback(item)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-blue-300 bg-blue-50 px-3 py-2 text-xs font-semibold text-blue-800 hover:bg-blue-100"
                      >
                        <Award className="h-3.5 w-3.5" />
                        Feedback
                      </button>
                    )}
                    {canDeleteInterviews && (
                      <button
                        type="button"
                        onClick={() => setDeleteTarget(item)}
                        title="Delete Interview"
                        className="rounded-lg border border-red-200 bg-white p-2 text-red-700 hover:bg-red-50"
                      >
                        <Trash2 className="h-3.5 w-3.5" />
                      </button>
                    )}
                  </div>
                </div>
              </article>
            ))}
          </div>

          {pagedInterviews.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedInterviews.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedInterviews.totalPages}</strong> (
                {pagedInterviews.totalElements} interviews)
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
                  disabled={pagedInterviews.last}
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

      <InterviewFormModal
        open={formOpen}
        mode={formMode}
        initialInterview={editingInterview}
        defaultApplicationId={initialQueryAppId}
        eligibleApplications={eligibleApplications}
        submitting={submittingForm}
        apiError={formApiError}
        apiFieldErrors={formFieldErrors}
        onClose={handleCloseForm}
        onSubmit={handleSubmitForm}
      />

      <InterviewDetailsModal
        open={detailOpen}
        loading={detailLoading}
        error={detailError}
        interview={detailData}
        updatingStatus={updatingStatus}
        statusError={statusError}
        onClose={() => {
          setDetailOpen(false);
          setSelectedInterviewId(null);
          setDetailData(null);
          setStatusError('');
        }}
        onRetry={() => selectedInterviewId && fetchInterviewDetails(selectedInterviewId)}
        onOpenEdit={(item) => handleOpenEditModal(item)}
        onOpenFeedback={(item) => handleOpenFeedback(item)}
        onUpdateStatus={handleUpdateStatus}
        onDeleteInterview={canDeleteInterviews ? (item) => setDeleteTarget(item) : undefined}
      />

      <InterviewFeedbackModal
        open={feedbackOpen}
        interview={feedbackTarget}
        submitting={submittingFeedback}
        apiError={feedbackApiError}
        apiFieldErrors={feedbackFieldErrors}
        onClose={() => {
          setFeedbackOpen(false);
          setFeedbackTarget(null);
        }}
        onSubmit={handleSubmitFeedback}
      />

      {canDeleteInterviews && (
        <ConfirmDialog
          open={Boolean(deleteTarget)}
          title="Delete Interview Record"
          description={
            deleteTarget
              ? `Permanently delete interview "${deleteTarget.roundName}" for ${deleteTarget.studentName}?`
              : ''
          }
          confirmLabel="Yes, Delete Interview"
          variant="danger"
          confirmLoading={deleting}
          onConfirm={handleConfirmDelete}
          onCancel={() => {
            if (!deleting) setDeleteTarget(null);
          }}
        />
      )}
    </div>
  );
}
