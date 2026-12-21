import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Briefcase,
  Plus,
  Search,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Eye,
  Edit3,
  Trash2,
  ClipboardCheck,
  Users,
  AlertTriangle,
  CheckCircle2,
  Lock,
} from 'lucide-react';
import { placementService } from '../../services/placementService';
import { companyService } from '../../services/companyService';
import { useAuth } from '../../hooks/useAuth';
import { parseApiError } from '../../utils/apiError';
import { fetchAllPages } from '../../utils/paginationUtils';
import { canManageDrivesRole } from '../../utils/roleRoutes';
import { getBranchLabel } from '../../features/admin/branchAdminUtils';
import {
  EMPLOYMENT_TYPE_OPTIONS,
  WORK_MODE_OPTIONS,
  formatCompensation,
  formatDateTime,
  formatEnumLabel,
} from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  DRIVE_STATUS_OPTIONS,
  buildAdminDriveListParams,
  isDriveEditable,
  resolveAdminDriveError,
} from '../../features/admin/driveUtils';
import { DriveFormModal } from '../../features/admin/DriveFormModal';
import { AdminDriveDetailsModal } from '../../features/admin/AdminDriveDetailsModal';

const PAGE_SIZE = 10;

const INITIAL_FILTERS = {
  search: '',
  companyId: '',
  status: '',
  workMode: '',
  employmentType: '',
  branch: '',
  graduationYear: '',
  minCtcLpa: '',
};

export default function ManageDrives() {
  const { role, isBranchAdmin, branch } = useAuth();
  const canManageDrives = canManageDrivesRole(role);

  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pagedDrives, setPagedDrives] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  const [verifiedCompanies, setVerifiedCompanies] = useState([]);
  const [allCompanies, setAllCompanies] = useState([]);

  // Create / Edit modal
  const [formOpen, setFormOpen] = useState(false);
  const [formMode, setFormMode] = useState('create');
  const [editingDrive, setEditingDrive] = useState(null);
  const [loadingEdit, setLoadingEdit] = useState(false);
  const [submittingForm, setSubmittingForm] = useState(false);
  const [formApiError, setFormApiError] = useState('');
  const [formFieldErrors, setFormFieldErrors] = useState({});

  // Details modal
  const [detailOpen, setDetailOpen] = useState(false);
  const [selectedDriveId, setSelectedDriveId] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [detailData, setDetailData] = useState(null);
  const [busyAction, setBusyAction] = useState('');
  const [statusError, setStatusError] = useState('');

  // Delete dialog
  const [deleteTarget, setDeleteTarget] = useState(null);

  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const loadCompaniesForDropdown = useCallback(async () => {
    if (!canManageDrives) {
      setAllCompanies([]);
      setVerifiedCompanies([]);
      return;
    }
    try {
      const list = await fetchAllPages((pageParams) => companyService.listCompanies(pageParams));
      setAllCompanies(list);
      setVerifiedCompanies(list.filter((c) => c.verificationStatus === 'VERIFIED'));
    } catch {
      setAllCompanies([]);
      setVerifiedCompanies([]);
    }
  }, [canManageDrives]);

  const loadDrives = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = buildAdminDriveListParams({
      page,
      size: PAGE_SIZE,
      sort: 'updatedAt,desc',
      filters: appliedFilters,
      isBranchAdmin,
    });

    try {
      const response = await placementService.getDrives(params);
      setPagedDrives(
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
      setError(resolveAdminDriveError(err, 'Unable to load placement drives'));
      setPagedDrives((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, isBranchAdmin, page]);

  useEffect(() => {
    loadCompaniesForDropdown();
  }, [loadCompaniesForDropdown]);

  useEffect(() => {
    loadDrives();
  }, [loadDrives]);

  const fetchDriveDetails = useCallback(async (driveId) => {
    setDetailLoading(true);
    setDetailError('');
    try {
      const details = await placementService.getDriveById(driveId);
      setDetailData(details);
    } catch (err) {
      setDetailError(resolveAdminDriveError(err, 'Unable to load placement drive details'));
      setDetailData(null);
    } finally {
      setDetailLoading(false);
    }
  }, []);

  const handleOpenDetails = (driveId) => {
    setSelectedDriveId(driveId);
    setStatusError('');
    setDetailOpen(true);
    fetchDriveDetails(driveId);
  };

  const handleOpenCreateModal = () => {
    if (!canManageDrives) return;
    setFormMode('create');
    setEditingDrive(null);
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);
  };

  const handleOpenEditModal = async (driveOrId) => {
    if (!canManageDrives) return;
    setFormMode('edit');
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);

    if (typeof driveOrId === 'object' && driveOrId.jobDescription) {
      setEditingDrive(driveOrId);
      setLoadingEdit(false);
      return;
    }

    const id = typeof driveOrId === 'object' ? driveOrId.id : driveOrId;
    setEditingDrive(null);
    setLoadingEdit(true);
    try {
      const full = await placementService.getDriveById(id);
      setEditingDrive(full);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load placement drive for editing');
      setFormApiError(parsed.message);
    } finally {
      setLoadingEdit(false);
    }
  };

  const handleSubmitForm = async (payload, driveId) => {
    if (!canManageDrives) return;
    setSubmittingForm(true);
    setFormApiError('');
    setFormFieldErrors({});
    setActionSuccess('');
    setActionError('');

    try {
      const saved =
        formMode === 'edit'
          ? await placementService.updateDrive(driveId, payload)
          : await placementService.createDrive(payload);

      setFormOpen(false);
      setEditingDrive(null);
      if (detailOpen && selectedDriveId === saved.id) {
        setDetailData(saved);
      }
      setActionSuccess(
        formMode === 'edit'
          ? `Placement drive "${saved.jobTitle}" updated.`
          : `Placement drive "${saved.jobTitle}" for ${saved.companyName} created.`
      );
      await loadDrives();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to save placement drive');
      setFormApiError(parsed.message);
      setFormFieldErrors(parsed.validationErrors || {});
    } finally {
      setSubmittingForm(false);
    }
  };

  const handleUpdateStatus = async (driveId, status) => {
    if (!canManageDrives) return;
    setBusyAction('status');
    setStatusError('');
    setActionSuccess('');

    try {
      const updated = await placementService.updateDriveStatus(driveId, { status });
      setDetailData(updated);
      setActionSuccess(`Drive "${updated.jobTitle}" status updated to ${updated.status}.`);
      await loadDrives();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update drive status');
      setStatusError(parsed.message);
    } finally {
      setBusyAction('');
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget || !canManageDrives) return;
    setBusyAction('delete');
    setActionError('');
    setActionSuccess('');

    try {
      await placementService.deleteDrive(deleteTarget.id);
      setActionSuccess(`Placement drive "${deleteTarget.jobTitle}" deleted.`);
      if (detailOpen && selectedDriveId === deleteTarget.id) {
        setDetailOpen(false);
        setSelectedDriveId(null);
        setDetailData(null);
      }
      setDeleteTarget(null);
      await loadDrives();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to delete placement drive');
      setActionError(parsed.message);
      setDeleteTarget(null);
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

  const drives = pagedDrives.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <Briefcase className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Manage Placement Drives
              </h1>
              {!loading && (
                <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                  {pagedDrives.totalElements || 0} drives
                </span>
              )}
              {isBranchAdmin && (
                <span className="inline-flex items-center gap-1 rounded-full border border-indigo-200 bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-800">
                  <Lock className="h-3 w-3" />
                  Branch Scope: {branch ? getBranchLabel(branch) : 'Assigned Branch'}
                </span>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              {canManageDrives
                ? 'Create drives for verified companies, configure eligibility cutoffs, control drive lifecycles, and inspect applicants or attendance.'
                : `View placement drives open to your department branch${branch ? ` (${branch})` : ''}.`}
            </p>
          </div>

          {canManageDrives && (
            <button
              type="button"
              onClick={handleOpenCreateModal}
              className="inline-flex w-fit items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              <Plus className="h-4 w-4" />
              Create Placement Drive
            </button>
          )}
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <div>
              <label className="block text-xs font-medium text-slate-600">Search</label>
              <div className="relative mt-1">
                <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
                <input
                  type="text"
                  placeholder="Role, company, or location..."
                  value={filters.search}
                  onChange={(e) => setFilters((prev) => ({ ...prev, search: e.target.value }))}
                  className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </div>
            </div>

            {!isBranchAdmin && canManageDrives && (
              <div>
                <label className="block text-xs font-medium text-slate-600">Company</label>
                <select
                  value={filters.companyId}
                  onChange={(e) => setFilters((prev) => ({ ...prev, companyId: e.target.value }))}
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  <option value="">All Companies</option>
                  {allCompanies.map((c) => (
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
                {DRIVE_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Employment Type</label>
              <select
                value={filters.employmentType}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, employmentType: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Types</option>
                {EMPLOYMENT_TYPE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Work Mode</label>
              <select
                value={filters.workMode}
                onChange={(e) => setFilters((prev) => ({ ...prev, workMode: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Modes</option>
                {WORK_MODE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            {isBranchAdmin ? (
              <div>
                <label className="block text-xs font-medium text-slate-600">
                  Assigned Branch Scope
                </label>
                <div className="mt-1 flex items-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm font-medium text-slate-700">
                  <Lock className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                  <span>{branch || 'Assigned Branch'} (Read-Only)</span>
                </div>
              </div>
            ) : (
              <div>
                <label className="block text-xs font-medium text-slate-600">Eligible Branch</label>
                <input
                  type="text"
                  placeholder="e.g. CSE"
                  value={filters.branch}
                  onChange={(e) => setFilters((prev) => ({ ...prev, branch: e.target.value }))}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </div>
            )}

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

            <div>
              <label className="block text-xs font-medium text-slate-600">Min CTC (LPA)</label>
              <input
                type="number"
                step="0.5"
                min="0"
                placeholder="e.g. 8"
                value={filters.minCtcLpa}
                onChange={(e) => setFilters((prev) => ({ ...prev, minCtcLpa: e.target.value }))}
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
            onClick={loadDrives}
            className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
          >
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <div className="space-y-3">
          {[1, 2, 3].map((i) => (
            <div key={i} className="h-24 animate-pulse rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : drives.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <Briefcase className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Placement Drives Found
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            {canManageDrives
              ? 'Create a placement drive for a verified company or adjust your active filters.'
              : 'No placement drives matched your department scope or active filters.'}
          </p>
        </div>
      ) : (
        <>
          <div className="space-y-3">
            {drives.map((drive) => (
              <article
                key={drive.id}
                className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
              >
                <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                  <div className="min-w-0 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2.5">
                      <h2 className="text-base font-semibold text-slate-900">
                        {drive.jobTitle}
                      </h2>
                      <StatusBadge status={drive.status} />
                      <span className="rounded-md bg-blue-50 px-2 py-0.5 text-xs font-semibold text-blue-800">
                        {formatCompensation(drive)}
                      </span>
                    </div>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
                      <span className="font-semibold text-slate-800">{drive.companyName}</span>
                      <span>
                        {drive.jobLocation} · {formatEnumLabel(drive.workMode)} ·{' '}
                        {formatEnumLabel(drive.employmentType)}
                      </span>
                      <span>
                        Min CGPA {drive.minCgpa} · Backlogs &le; {drive.maxActiveBacklogs}
                      </span>
                      <span>{drive.vacancies} vacancies</span>
                    </div>

                    <p className="text-[11px] text-slate-500">
                      Branches: {(drive.eligibleBranches || []).join(', ')} · Batches:{' '}
                      {(drive.eligibleGraduationYears || []).join(', ')} · Closes:{' '}
                      {formatDateTime(drive.applicationClosingDate)}
                    </p>
                  </div>

                  <div className="flex shrink-0 flex-wrap items-center gap-2">
                    <button
                      type="button"
                      onClick={() => handleOpenDetails(drive.id)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <Eye className="h-3.5 w-3.5" />
                      {canManageDrives ? 'Manage' : 'View Details'}
                    </button>
                    {canManageDrives && (
                      <>
                        <Link
                          to={`/admin/applications?driveId=${drive.id}`}
                          className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                        >
                          <Users className="h-3.5 w-3.5" />
                          Applicants
                        </Link>
                        <Link
                          to={`/admin/attendance?driveId=${drive.id}`}
                          className="inline-flex items-center gap-1 rounded-lg border border-emerald-300 bg-emerald-50 px-3 py-2 text-xs font-semibold text-emerald-800 hover:bg-emerald-100"
                        >
                          <ClipboardCheck className="h-3.5 w-3.5" />
                          Attendance
                        </Link>
                        {isDriveEditable(drive.status) && (
                          <button
                            type="button"
                            onClick={() => handleOpenEditModal(drive.id)}
                            title="Edit Drive"
                            className="rounded-lg border border-slate-300 bg-white p-2 text-slate-700 hover:bg-slate-50"
                          >
                            <Edit3 className="h-3.5 w-3.5" />
                          </button>
                        )}
                        <button
                          type="button"
                          onClick={() => setDeleteTarget(drive)}
                          title="Delete Drive"
                          className="rounded-lg border border-red-200 bg-white p-2 text-red-700 hover:bg-red-50"
                        >
                          <Trash2 className="h-3.5 w-3.5" />
                        </button>
                      </>
                    )}
                  </div>
                </div>
              </article>
            ))}
          </div>

          {pagedDrives.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedDrives.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedDrives.totalPages}</strong> (
                {pagedDrives.totalElements} drives)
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
                  disabled={pagedDrives.last}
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

      {canManageDrives && (
        <DriveFormModal
          open={formOpen}
          mode={formMode}
          initialDrive={editingDrive}
          verifiedCompanies={verifiedCompanies}
          loadingInitial={loadingEdit}
          submitting={submittingForm}
          apiError={formApiError}
          apiFieldErrors={formFieldErrors}
          onClose={() => {
            setFormOpen(false);
            setEditingDrive(null);
          }}
          onSubmit={handleSubmitForm}
        />
      )}

      <AdminDriveDetailsModal
        open={detailOpen}
        loading={detailLoading}
        error={detailError}
        drive={detailData}
        canManage={canManageDrives}
        busyAction={busyAction}
        statusError={statusError}
        onClose={() => {
          setDetailOpen(false);
          setSelectedDriveId(null);
          setDetailData(null);
          setStatusError('');
        }}
        onRetry={() => selectedDriveId && fetchDriveDetails(selectedDriveId)}
        onEditDrive={(d) => handleOpenEditModal(d)}
        onUpdateStatus={handleUpdateStatus}
        onRequestDelete={(d) => setDeleteTarget(d)}
      />

      {canManageDrives && (
        <ConfirmDialog
          open={Boolean(deleteTarget)}
          title="Delete Placement Drive"
          description={
            deleteTarget
              ? `Permanently delete placement drive "${deleteTarget.jobTitle}" for ${deleteTarget.companyName}? This action cannot be undone.`
              : ''
          }
          confirmLabel="Yes, Delete Drive"
          variant="danger"
          confirmLoading={busyAction === 'delete'}
          onConfirm={handleConfirmDelete}
          onCancel={() => {
            if (busyAction !== 'delete') setDeleteTarget(null);
          }}
        />
      )}
    </div>
  );
}
