import { useCallback, useEffect, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import {
  FileText,
  Search,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Eye,
  CalendarPlus,
  Award,
  GraduationCap,
  Building2,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { applicationService } from '../../services/applicationService';
import { placementService } from '../../services/placementService';
import { companyService } from '../../services/companyService';
import { resumeService } from '../../services/resumeService';
import { useAuth } from '../../hooks/useAuth';
import { parseApiError, parseBlobApiError } from '../../utils/apiError';
import { fetchAllPages } from '../../utils/paginationUtils';
import {
  canManageOffersRole,
  canViewCompanyDirectoryRole,
  isSuperAdminRole,
} from '../../utils/roleRoutes';
import { getBranchLabel } from '../../features/admin/branchAdminUtils';
import { formatDateTime } from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';
import { APPLICATION_STATUS_OPTIONS } from '../../features/application/applicationUtils';
import {
  canCreateOfferForApplicationStatus,
  canScheduleInterviewForApplicationStatus,
} from '../../features/company/recruitmentUtils';
import {
  extractDownloadFilename,
  triggerBlobDownload,
} from '../../features/resume/resumeUtils';
import { ApplicantDetailsModal } from '../../features/company/ApplicantDetailsModal';

const PAGE_SIZE = 10;

export default function AdminApplications() {
  const { user } = useAuth();
  const isSuperAdmin = isSuperAdminRole(user?.role);
  const canViewCompanies = canViewCompanyDirectoryRole(user?.role);
  const canManageOffers = canManageOffersRole(user?.role);
  const assignedBranchLabel = user?.branch ? getBranchLabel(user.branch) : 'Assigned Branch';

  const [searchParams] = useSearchParams();
  const initialDriveId = searchParams.get('driveId') || '';

  const initialFilterState = {
    search: '',
    driveId: initialDriveId,
    companyId: '',
    studentId: '',
    status: '',
    branch: '',
    graduationYear: '',
  };

  const [filters, setFilters] = useState(initialFilterState);
  const [appliedFilters, setAppliedFilters] = useState(initialFilterState);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pagedApps, setPagedApps] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  const [driveOptions, setDriveOptions] = useState([]);
  const [companyOptions, setCompanyOptions] = useState([]);

  const [selectedApplication, setSelectedApplication] = useState(null);
  const [detailOpen, setDetailOpen] = useState(false);
  const [updatingStatus, setUpdatingStatus] = useState(false);
  const [statusError, setStatusError] = useState('');
  const [downloadingResume, setDownloadingResume] = useState(false);
  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const loadDropdownOptions = useCallback(async () => {
    const drivesPromise = fetchAllPages((pageParams) => placementService.getDrives(pageParams));
    const companiesPromise = canViewCompanies
      ? fetchAllPages((pageParams) => companyService.listCompanies(pageParams))
      : Promise.resolve([]);
    const [drivesRes, companiesRes] = await Promise.allSettled([
      drivesPromise,
      companiesPromise,
    ]);
    setDriveOptions(drivesRes.status === 'fulfilled' ? drivesRes.value || [] : []);
    setCompanyOptions(companiesRes.status === 'fulfilled' ? companiesRes.value || [] : []);
  }, [canViewCompanies]);

  const loadApplications = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'appliedAt,desc',
    };
    if (appliedFilters.status) params.status = appliedFilters.status;
    if (appliedFilters.search.trim()) params.search = appliedFilters.search.trim();
    if (isSuperAdmin && appliedFilters.branch.trim()) {
      params.branch = appliedFilters.branch.trim();
    }
    if (appliedFilters.graduationYear.trim()) {
      const yr = Number.parseInt(appliedFilters.graduationYear.trim(), 10);
      if (!Number.isNaN(yr)) params.graduationYear = yr;
    }

    const effectiveCompanyId = isSuperAdmin ? appliedFilters.companyId : '';
    const useDriveEndpoint =
      Boolean(appliedFilters.driveId) &&
      !effectiveCompanyId &&
      !appliedFilters.studentId;

    if (!useDriveEndpoint) {
      if (appliedFilters.driveId) params.driveId = Number(appliedFilters.driveId);
      if (effectiveCompanyId) params.companyId = Number(effectiveCompanyId);
      if (appliedFilters.studentId.trim()) {
        const sId = Number.parseInt(appliedFilters.studentId.trim(), 10);
        if (!Number.isNaN(sId)) params.studentId = sId;
      }
    }

    try {
      const response = useDriveEndpoint
        ? await applicationService.getAdminDriveApplicants(
            Number(appliedFilters.driveId),
            params
          )
        : await applicationService.getAdminApplications(params);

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
      const parsed = parseApiError(err, 'Unable to load applications');
      setError(parsed.message);
      setPagedApps((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, isSuperAdmin, page]);

  useEffect(() => {
    loadDropdownOptions();
  }, [loadDropdownOptions]);

  useEffect(() => {
    loadApplications();
  }, [loadApplications]);

  const handleOpenDetails = async (appSummary) => {
    setSelectedApplication(appSummary);
    setStatusError('');
    setDetailOpen(true);
    try {
      const full = await applicationService.getAdminApplicationById(appSummary.id);
      setSelectedApplication(full);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to refresh full application details');
      setStatusError(parsed.message);
    }
  };

  const handleSubmitStatusUpdate = async (applicationId, payload) => {
    setUpdatingStatus(true);
    setStatusError('');
    setActionSuccess('');

    try {
      const updated = await applicationService.updateAdminApplicationStatus(
        applicationId,
        payload
      );
      setSelectedApplication(updated);
      setActionSuccess(
        `Updated ${updated.studentName}'s application status to ${updated.status}.`
      );
      await loadApplications();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update application status');
      setStatusError(parsed.message);
    } finally {
      setUpdatingStatus(false);
    }
  };

  const handleDownloadResume = async (application) => {
    if (!application?.studentId || downloadingResume) return;
    setDownloadingResume(true);
    setStatusError('');
    setActionError('');

    try {
      const response = await resumeService.downloadStudentResumeByAdmin(
        application.studentId
      );
      const filename = extractDownloadFilename(
        response.headers,
        application.resumeOriginalFilename || `student-${application.studentId}-resume.pdf`
      );
      triggerBlobDownload(response.data, filename);
    } catch (err) {
      const parsed = await parseBlobApiError(err, 'Unable to download student resume');
      setStatusError(parsed.message);
    } finally {
      setDownloadingResume(false);
    }
  };

  const handleApplyFilters = (e) => {
    e.preventDefault();
    setPage(0);
    setAppliedFilters({ ...filters });
  };

  const handleResetFilters = () => {
    const empty = {
      search: '',
      driveId: '',
      companyId: '',
      studentId: '',
      status: '',
      branch: '',
      graduationYear: '',
    };
    setFilters(empty);
    setAppliedFilters(empty);
    setPage(0);
  };

  const applications = pagedApps.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <FileText className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Manage Applications
              </h1>
              {!loading && (
                <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                  {pagedApps.totalElements || 0} applications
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
                ? 'Monitor applications across all drives and companies, inspect student academic snapshots, and update application stages.'
                : `Review and update applications for students in ${assignedBranchLabel}.`}
            </p>
          </div>
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-7">
            <div className="lg:col-span-2">
              <label className="block text-xs font-medium text-slate-600">
                Search Student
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
              <label className="block text-xs font-medium text-slate-600">Drive</label>
              <select
                value={filters.driveId}
                onChange={(e) => setFilters((prev) => ({ ...prev, driveId: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Drives</option>
                {driveOptions.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.jobTitle} — {d.companyName} (#{d.id})
                  </option>
                ))}
              </select>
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
              {isSuperAdmin ? (
                <input
                  type="text"
                  placeholder="e.g. CSE"
                  value={filters.branch}
                  onChange={(e) => setFilters((prev) => ({ ...prev, branch: e.target.value }))}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              ) : (
                <div className="mt-1 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm font-medium text-slate-700">
                  {assignedBranchLabel}
                </div>
              )}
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
              onClick={loadApplications}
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
            <div key={i} className="h-28 animate-pulse rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : applications.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <FileText className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Applications Found
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            No student applications matched the current filters.
          </p>
        </div>
      ) : (
        <>
          <div className="space-y-3">
            {applications.map((app) => (
              <article
                key={app.id}
                className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
              >
                <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                  <div className="min-w-0 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2.5">
                      <h2 className="text-base font-semibold text-slate-900">
                        {app.studentName}
                      </h2>
                      <StatusBadge status={app.status} />
                      <span className="inline-flex items-center gap-1 rounded-md bg-slate-100 px-2 py-0.5 text-xs font-medium text-slate-700">
                        <Building2 className="h-3 w-3 text-slate-500" />
                        {app.companyName} — {app.jobTitle}
                      </span>
                    </div>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
                      <span>{app.studentEmail}</span>
                      <span>Roll: {app.enrollmentNumber || 'N/A'}</span>
                      <span className="inline-flex items-center gap-1">
                        <GraduationCap className="h-3.5 w-3.5 text-slate-400" />
                        {app.branch} ({app.graduationYear}) · CGPA {app.cgpa ?? 'N/A'}
                      </span>
                      <span>Applied: {formatDateTime(app.appliedAt)}</span>
                    </div>
                  </div>

                  <div className="flex shrink-0 flex-wrap items-center gap-2">
                    <button
                      type="button"
                      onClick={() => handleOpenDetails(app)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <Eye className="h-3.5 w-3.5" />
                      Inspect & Update
                    </button>
                    {canScheduleInterviewForApplicationStatus(app.status) && (
                      <Link
                        to={`/admin/interviews?applicationId=${app.id}`}
                        className="inline-flex items-center gap-1 rounded-lg border border-purple-300 bg-purple-50 px-3 py-2 text-xs font-semibold text-purple-800 hover:bg-purple-100"
                      >
                        <CalendarPlus className="h-3.5 w-3.5" />
                        Interview
                      </Link>
                    )}
                    {canManageOffers && canCreateOfferForApplicationStatus(app.status) && (
                      <Link
                        to={`/admin/offers?applicationId=${app.id}`}
                        className="inline-flex items-center gap-1 rounded-lg border border-emerald-300 bg-emerald-50 px-3 py-2 text-xs font-semibold text-emerald-800 hover:bg-emerald-100"
                      >
                        <Award className="h-3.5 w-3.5" />
                        Offer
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
        interviewBasePath="/admin/interviews"
        offerBasePath={canManageOffers ? '/admin/offers' : null}
        allowResumeDownload
        downloadingResume={downloadingResume}
        onDownloadResume={handleDownloadResume}
      />
    </div>
  );
}
