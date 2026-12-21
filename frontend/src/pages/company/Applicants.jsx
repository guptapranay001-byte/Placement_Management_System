import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Users,
  Search,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Eye,
  CalendarPlus,
  Award,
  FileText,
  GraduationCap,
  AlertTriangle,
  CheckCircle2,
  ArrowRight,
} from 'lucide-react';
import { applicationService } from '../../services/applicationService';
import { parseApiError } from '../../utils/apiError';
import { fetchAllPages } from '../../utils/paginationUtils';
import { formatDateTime } from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';
import { APPLICATION_STATUS_OPTIONS } from '../../features/application/applicationUtils';
import {
  canCreateOfferForApplicationStatus,
  canScheduleInterviewForApplicationStatus,
  dedupeDrivesFromApplications,
} from '../../features/company/recruitmentUtils';
import { ApplicantDetailsModal } from '../../features/company/ApplicantDetailsModal';

const PAGE_SIZE = 10;

const INITIAL_FILTERS = {
  search: '',
  driveId: '',
  status: '',
  branch: '',
  graduationYear: '',
};

export default function Applicants() {
  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [profileMissing, setProfileMissing] = useState(false);

  const [pagedApps, setPagedApps] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });
  const [driveOptions, setDriveOptions] = useState([]);

  const [selectedApplication, setSelectedApplication] = useState(null);
  const [detailOpen, setDetailOpen] = useState(false);
  const [updatingStatus, setUpdatingStatus] = useState(false);
  const [statusError, setStatusError] = useState('');
  const [actionSuccess, setActionSuccess] = useState('');

  const loadDriveOptions = useCallback(async () => {
    try {
      const allApps = await fetchAllPages((pageParams) =>
        applicationService.getCompanyApplications(pageParams)
      );
      setDriveOptions(dedupeDrivesFromApplications(allApps));
    } catch {
      setDriveOptions([]);
    }
  }, []);

  const loadApplicants = useCallback(async () => {
    setLoading(true);
    setError('');
    setProfileMissing(false);

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'appliedAt,desc',
    };
    if (appliedFilters.status) params.status = appliedFilters.status;
    if (appliedFilters.search.trim()) params.search = appliedFilters.search.trim();
    if (appliedFilters.branch.trim()) params.branch = appliedFilters.branch.trim();
    if (appliedFilters.graduationYear.trim()) {
      const yr = Number.parseInt(appliedFilters.graduationYear.trim(), 10);
      if (!Number.isNaN(yr)) params.graduationYear = yr;
    }

    try {
      const response = appliedFilters.driveId
        ? await applicationService.getCompanyDriveApplications(
            Number(appliedFilters.driveId),
            params
          )
        : await applicationService.getCompanyApplications(params);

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
      const parsed = parseApiError(err, 'Unable to load applicants');
      if (parsed.status === 404 && parsed.message?.toLowerCase().includes('company profile')) {
        setProfileMissing(true);
      } else {
        setError(parsed.message);
      }
      setPagedApps((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, page]);

  useEffect(() => {
    loadDriveOptions();
  }, [loadDriveOptions]);

  useEffect(() => {
    loadApplicants();
  }, [loadApplicants]);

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

  const handleOpenDetails = (app) => {
    setSelectedApplication(app);
    setStatusError('');
    setDetailOpen(true);
  };

  const handleSubmitStatusUpdate = async (applicationId, payload) => {
    setUpdatingStatus(true);
    setStatusError('');
    setActionSuccess('');

    try {
      const updated = await applicationService.updateCompanyApplicationStatus(
        applicationId,
        payload
      );
      setSelectedApplication(updated);
      setActionSuccess(
        `Updated ${updated.studentName}'s application status to ${updated.status}.`
      );
      await loadApplicants();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update application status');
      setStatusError(parsed.message);
    } finally {
      setUpdatingStatus(false);
    }
  };

  if (profileMissing) {
    return (
      <div className="mx-auto max-w-3xl rounded-xl border border-amber-200 bg-amber-50 p-6 shadow-sm">
        <div className="flex items-start gap-3">
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" />
          <div>
            <h1 className="text-base font-semibold text-amber-950">
              Company Profile Required
            </h1>
            <p className="mt-1 text-sm text-amber-900">
              Create your company profile before reviewing applicants on your placement drives.
            </p>
            <Link
              to="/company/profile"
              className="mt-4 inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              Create Company Profile
              <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const applicants = pagedApps.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      {/* Header & Filters */}
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Users className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Drive Applicants
              </h1>
              {!loading && (
                <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                  {pagedApps.totalElements || 0} applicant
                  {pagedApps.totalElements === 1 ? '' : 's'}
                </span>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Screen applicants across your company placement drives, review academic profiles, and update review stages.
            </p>
          </div>
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-6">
            <div className="lg:col-span-2">
              <label className="block text-xs font-medium text-slate-600">
                Search Candidate
              </label>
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

            <div>
              <label className="block text-xs font-medium text-slate-600">
                Placement Drive
              </label>
              <select
                value={filters.driveId}
                onChange={(e) => setFilters((prev) => ({ ...prev, driveId: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Owned Drives</option>
                {driveOptions.map((opt) => (
                  <option key={opt.driveId} value={opt.driveId}>
                    {opt.jobTitle} (#{opt.driveId})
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
                {APPLICATION_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Branch</label>
              <input
                type="text"
                placeholder="e.g. CSE"
                value={filters.branch}
                onChange={(e) => setFilters((prev) => ({ ...prev, branch: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Batch Year</label>
              <input
                type="number"
                min={2000}
                max={2100}
                placeholder="e.g. 2027"
                value={filters.graduationYear}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, graduationYear: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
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

      {error && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={loadApplicants}
            className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
          >
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <div className="space-y-3">
          {[1, 2, 3, 4].map((i) => (
            <div
              key={i}
              className="h-32 animate-pulse rounded-xl border border-slate-200 bg-white p-5"
            />
          ))}
        </div>
      ) : applicants.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <Users className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">No Applicants Found</h2>
          <p className="mt-1 text-sm text-slate-600">
            No applications matched the selected filters for your company placement drives.
          </p>
          {(appliedFilters.search ||
            appliedFilters.driveId ||
            appliedFilters.status ||
            appliedFilters.branch ||
            appliedFilters.graduationYear) && (
            <button
              type="button"
              onClick={handleResetFilters}
              className="mt-4 rounded-lg border border-slate-300 px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Clear Filters
            </button>
          )}
        </div>
      ) : (
        <>
          <div className="space-y-3">
            {applicants.map((app) => (
              <article
                key={app.id}
                className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
              >
                <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                  <div className="min-w-0 space-y-2">
                    <div className="flex flex-wrap items-center gap-2.5">
                      <h2 className="text-base font-semibold text-slate-900">
                        {app.studentName}
                      </h2>
                      <StatusBadge status={app.status} />
                      <span className="rounded-md bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-700">
                        {app.jobTitle}
                      </span>
                    </div>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
                      <span>{app.studentEmail}</span>
                      <span>Roll: {app.enrollmentNumber || 'N/A'}</span>
                      <span className="inline-flex items-center gap-1">
                        <GraduationCap className="h-3.5 w-3.5 text-slate-400" />
                        {app.branch || 'N/A'}
                        {app.graduationYear ? ` (${app.graduationYear})` : ''} · CGPA{' '}
                        {app.cgpa ?? 'N/A'} · Backlogs {app.activeBacklogs ?? 0}
                      </span>
                      <span className="inline-flex items-center gap-1">
                        <FileText className="h-3.5 w-3.5 text-slate-400" />
                        {app.resumeAvailable
                          ? app.resumeOriginalFilename || 'Resume attached'
                          : 'No resume'}
                      </span>
                    </div>

                    <p className="text-[11px] text-slate-500">
                      Applied on {formatDateTime(app.appliedAt)}
                      {app.remarks ? ` · Remarks: ${app.remarks}` : ''}
                    </p>
                  </div>

                  <div className="flex shrink-0 flex-wrap items-center gap-2">
                    <button
                      type="button"
                      onClick={() => handleOpenDetails(app)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <Eye className="h-3.5 w-3.5" />
                      Review Candidate
                    </button>

                    {canScheduleInterviewForApplicationStatus(app.status) && (
                      <Link
                        to={`/company/interviews?applicationId=${app.id}`}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-purple-300 bg-purple-50 px-3 py-2 text-xs font-semibold text-purple-800 hover:bg-purple-100"
                      >
                        <CalendarPlus className="h-3.5 w-3.5" />
                        Interview
                      </Link>
                    )}

                    {canCreateOfferForApplicationStatus(app.status) && (
                      <Link
                        to={`/company/offers?applicationId=${app.id}`}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-300 bg-emerald-50 px-3 py-2 text-xs font-semibold text-emerald-800 hover:bg-emerald-100"
                      >
                        <Award className="h-3.5 w-3.5" />
                        Create Offer
                      </Link>
                    )}
                  </div>
                </div>
              </article>
            ))}
          </div>

          {pagedApps.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedApps.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedApps.totalPages}</strong> (
                {pagedApps.totalElements} applicants)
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

      <ApplicantDetailsModal
        open={detailOpen}
        application={selectedApplication}
        updatingStatus={updatingStatus}
        statusError={statusError}
        onClose={() => {
          setDetailOpen(false);
          setSelectedApplication(null);
          setStatusError('');
        }}
        onSubmitStatusUpdate={handleSubmitStatusUpdate}
      />
    </div>
  );
}
