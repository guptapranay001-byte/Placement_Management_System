import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  Award,
  Plus,
  Search,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Eye,
  Edit3,
  Send,
  FileText,
  Download,
  Trash2,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { offerService } from '../../services/offerService';
import { applicationService } from '../../services/applicationService';
import { placementService } from '../../services/placementService';
import { companyService } from '../../services/companyService';
import { useAuth } from '../../hooks/useAuth';
import { parseApiError, parseBlobApiError } from '../../utils/apiError';
import { fetchAllPages } from '../../utils/paginationUtils';
import {
  canManageOffersRole,
  canViewCompanyDirectoryRole,
  isSuperAdminRole,
} from '../../utils/roleRoutes';
import { getBranchLabel } from '../../features/admin/branchAdminUtils';
import {
  EMPLOYMENT_TYPE_OPTIONS,
  formatDate,
  formatDateTime,
  formatEnumLabel,
} from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  extractDownloadFilename,
  triggerBlobDownload,
} from '../../features/resume/resumeUtils';
import { canCreateOfferForApplicationStatus } from '../../features/company/recruitmentUtils';
import {
  OFFER_STATUS_OPTIONS,
  canReleaseOffer,
  canWithdrawOffer,
  isOfferEditable,
} from '../../features/company/offerUtils';
import { OfferFormModal } from '../../features/company/OfferFormModal';
import { OfferDetailsModal } from '../../features/company/OfferDetailsModal';

const PAGE_SIZE = 10;

const INITIAL_FILTERS = {
  search: '',
  companyId: '',
  driveId: '',
  studentId: '',
  status: '',
  employmentType: '',
  minCtcLpa: '',
  maxCtcLpa: '',
};

export default function AdminOffers() {
  const { user } = useAuth();
  const isSuperAdmin = isSuperAdminRole(user?.role);
  const canManageOffers = canManageOffersRole(user?.role);
  const canViewCompanies = canViewCompanyDirectoryRole(user?.role);
  const assignedBranchLabel = user?.branch ? getBranchLabel(user.branch) : 'Assigned Branch';

  const [searchParams, setSearchParams] = useSearchParams();
  const initialQueryAppId = searchParams.get('applicationId') || '';

  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pagedOffers, setPagedOffers] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  const [companyOptions, setCompanyOptions] = useState([]);
  const [driveOptions, setDriveOptions] = useState([]);
  const [selectedApplications, setSelectedApplications] = useState([]);

  // Create / Edit modal state
  const [formOpen, setFormOpen] = useState(canManageOffers && Boolean(initialQueryAppId));
  const [formMode, setFormMode] = useState('create');
  const [editingOffer, setEditingOffer] = useState(null);
  const [submittingForm, setSubmittingForm] = useState(false);
  const [formApiError, setFormApiError] = useState('');
  const [formFieldErrors, setFormFieldErrors] = useState({});

  // Details & Letter state
  const [detailOpen, setDetailOpen] = useState(false);
  const [selectedOfferId, setSelectedOfferId] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [detailData, setDetailData] = useState(null);
  const [busyAction, setBusyAction] = useState('');
  const [letterUploadProgress, setLetterUploadProgress] = useState(0);
  const [letterError, setLetterError] = useState('');

  // Lifecycle Confirmations
  const [releaseTarget, setReleaseTarget] = useState(null);
  const [withdrawTarget, setWithdrawTarget] = useState(null);
  const [withdrawRemarks, setWithdrawRemarks] = useState('');
  const [deleteTarget, setDeleteTarget] = useState(null);

  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const loadReferenceOptions = useCallback(async () => {
    const companiesPromise = canViewCompanies
      ? fetchAllPages((pageParams) => companyService.listCompanies(pageParams))
      : Promise.resolve([]);
    const selectedAppsPromise = canManageOffers
      ? fetchAllPages((pageParams) =>
          applicationService.getAdminApplications({ ...pageParams, status: 'SELECTED' })
        )
      : Promise.resolve([]);
    const [coRes, drRes, appRes] = await Promise.allSettled([
      companiesPromise,
      fetchAllPages((pageParams) => placementService.getDrives(pageParams)),
      selectedAppsPromise,
    ]);
    setCompanyOptions(coRes.status === 'fulfilled' ? coRes.value || [] : []);
    setDriveOptions(drRes.status === 'fulfilled' ? drRes.value || [] : []);
    const allApps = appRes.status === 'fulfilled' ? appRes.value || [] : [];
    setSelectedApplications(
      allApps.filter((app) => canCreateOfferForApplicationStatus(app.status))
    );
  }, [canManageOffers, canViewCompanies]);

  const loadOffers = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'updatedAt,desc',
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
    if (appliedFilters.employmentType) params.employmentType = appliedFilters.employmentType;
    if (appliedFilters.minCtcLpa.trim()) {
      const minCtc = Number(appliedFilters.minCtcLpa.trim());
      if (!Number.isNaN(minCtc)) params.minCtcLpa = minCtc;
    }
    if (appliedFilters.maxCtcLpa.trim()) {
      const maxCtc = Number(appliedFilters.maxCtcLpa.trim());
      if (!Number.isNaN(maxCtc)) params.maxCtcLpa = maxCtc;
    }

    try {
      const response = await offerService.getAdminOffers(params);
      setPagedOffers(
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
      const parsed = parseApiError(err, 'Unable to load placement offers');
      setError(parsed.message);
      setPagedOffers((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, isSuperAdmin, page]);

  useEffect(() => {
    loadReferenceOptions();
  }, [loadReferenceOptions]);

  useEffect(() => {
    loadOffers();
  }, [loadOffers]);

  const fetchOfferDetails = useCallback(async (offerId) => {
    setDetailLoading(true);
    setDetailError('');
    setLetterError('');
    try {
      const details = await offerService.getAdminOfferById(offerId);
      setDetailData(details);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load offer details');
      setDetailError(parsed.message);
      setDetailData(null);
    } finally {
      setDetailLoading(false);
    }
  }, []);

  const handleOpenDetails = (offerId) => {
    setSelectedOfferId(offerId);
    setDetailOpen(true);
    fetchOfferDetails(offerId);
  };

  const handleOpenCreateModal = () => {
    setFormMode('create');
    setEditingOffer(null);
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);
  };

  const handleOpenEditModal = async (offer) => {
    setFormApiError('');
    setFormFieldErrors({});
    let fullOffer = offer;
    if (offer.baseSalary === undefined) {
      try {
        fullOffer = await offerService.getAdminOfferById(offer.id);
      } catch {
        // Fallback to summary fields
      }
    }
    setFormMode('edit');
    setEditingOffer(fullOffer);
    setFormOpen(true);
  };

  const handleCloseForm = () => {
    setFormOpen(false);
    setEditingOffer(null);
    setFormApiError('');
    setFormFieldErrors({});
    if (searchParams.has('applicationId')) {
      const next = new URLSearchParams(searchParams);
      next.delete('applicationId');
      setSearchParams(next, { replace: true });
    }
  };

  const handleSubmitForm = async (payload, offerId) => {
    setSubmittingForm(true);
    setFormApiError('');
    setFormFieldErrors({});
    setActionSuccess('');
    setActionError('');

    try {
      const saved =
        formMode === 'edit'
          ? await offerService.updateAdminOffer(offerId, payload)
          : await offerService.createAdminOffer(payload);

      setActionSuccess(
        formMode === 'edit'
          ? `Draft offer #${saved.id} for ${saved.studentName} updated.`
          : `Draft offer created for ${saved.studentName} (${saved.jobTitle}).`
      );
      handleCloseForm();
      if (detailOpen && selectedOfferId === saved.id) {
        setDetailData(saved);
      }
      await loadOffers();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to save placement offer');
      setFormApiError(parsed.message);
      setFormFieldErrors(parsed.validationErrors || {});
    } finally {
      setSubmittingForm(false);
    }
  };

  const handleConfirmRelease = async () => {
    if (!releaseTarget) return;
    setBusyAction('release');
    setActionError('');
    setActionSuccess('');

    try {
      const released = await offerService.releaseAdminOffer(releaseTarget.id);
      setActionSuccess(
        `Offer #${released.id} for ${released.studentName} released to candidate.`
      );
      setReleaseTarget(null);
      if (detailOpen && selectedOfferId === released.id) {
        setDetailData(released);
      }
      await loadOffers();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to release offer');
      setActionError(parsed.message);
      setReleaseTarget(null);
    } finally {
      setBusyAction('');
    }
  };

  const handleConfirmWithdraw = async () => {
    if (!withdrawTarget) return;
    setBusyAction('withdraw');
    setActionError('');
    setActionSuccess('');

    try {
      const payload = withdrawRemarks.trim()
        ? { remarks: withdrawRemarks.trim() }
        : {};
      const withdrawn = await offerService.withdrawAdminOffer(
        withdrawTarget.id,
        payload
      );
      setActionSuccess(
        `Offer #${withdrawn.id} for ${withdrawn.studentName} withdrawn.`
      );
      setWithdrawTarget(null);
      setWithdrawRemarks('');
      if (detailOpen && selectedOfferId === withdrawn.id) {
        setDetailData(withdrawn);
      }
      await loadOffers();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to withdraw offer');
      setActionError(parsed.message);
      setWithdrawTarget(null);
    } finally {
      setBusyAction('');
    }
  };

  const handleConfirmDeleteDraft = async () => {
    if (!deleteTarget) return;
    setBusyAction('delete');
    setActionError('');
    setActionSuccess('');

    try {
      await offerService.deleteAdminDraftOffer(deleteTarget.id);
      setActionSuccess(
        `Draft offer #${deleteTarget.id} for ${deleteTarget.studentName} deleted.`
      );
      if (detailOpen && selectedOfferId === deleteTarget.id) {
        setDetailOpen(false);
        setSelectedOfferId(null);
        setDetailData(null);
      }
      setDeleteTarget(null);
      await loadOffers();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to delete draft offer');
      setActionError(parsed.message);
      setDeleteTarget(null);
    } finally {
      setBusyAction('');
    }
  };

  const handleUploadOfferLetter = async (offerId, file) => {
    setBusyAction('upload');
    setLetterUploadProgress(0);
    setLetterError('');
    setActionSuccess('');

    try {
      const updated = await offerService.uploadAdminOfferLetter(offerId, file, {
        onUploadProgress: (progressEvent) => {
          if (progressEvent.total && progressEvent.total > 0) {
            setLetterUploadProgress(
              Math.min(100, Math.round((progressEvent.loaded * 100) / progressEvent.total))
            );
          }
        },
      });
      setDetailData(updated);
      setActionSuccess(
        `Offer letter "${updated.offerLetterOriginalFilename}" uploaded for Offer #${updated.id}.`
      );
      await loadOffers();
      return true;
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to upload offer letter PDF');
      setLetterError(parsed.message);
      return false;
    } finally {
      setBusyAction('');
      setLetterUploadProgress(0);
    }
  };

  const handleDownloadOfferLetter = async (offer) => {
    setBusyAction('download');
    setLetterError('');
    setActionError('');

    try {
      const response = await offerService.downloadAdminOfferLetter(offer.id);
      const filename = extractDownloadFilename(
        response.headers,
        offer.offerLetterOriginalFilename || `offer-${offer.id}-letter.pdf`
      );
      triggerBlobDownload(response.data, filename);
    } catch (err) {
      const parsed = await parseBlobApiError(err, 'Unable to download offer letter PDF');
      if (detailOpen) {
        setLetterError(parsed.message);
      } else {
        setActionError(parsed.message);
      }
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

  const offers = pagedOffers.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Award className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {canManageOffers ? 'Manage Placement Offers' : 'Placement Offers (Read-Only)'}
              </h1>
              {!loading && (
                <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                  {pagedOffers.totalElements || 0} offers
                </span>
              )}
              {!isSuperAdmin && (
                <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700">
                  Branch: {assignedBranchLabel}
                </span>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              {canManageOffers
                ? 'Administer campus placement offers across companies, manage offer letter PDFs, release drafts, and track student acceptance states.'
                : `View placement offers and download offer letter PDFs for students in ${assignedBranchLabel}. Offer modifications are restricted to Super Admin.`}
            </p>
          </div>

          {canManageOffers && (
            <button
              type="button"
              onClick={handleOpenCreateModal}
              className="inline-flex w-fit items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              <Plus className="h-4 w-4" />
              Create Draft Offer
            </button>
          )}
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-7">
            <div className="lg:col-span-2">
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
                {OFFER_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Type</label>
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
              <label className="block text-xs font-medium text-slate-600">Student ID</label>
              <input
                type="number"
                min={1}
                placeholder="Any"
                value={filters.studentId}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, studentId: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>
          </div>

          <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <label className="text-xs font-medium text-slate-600">CTC Range (LPA):</label>
              <input
                type="number"
                step="0.5"
                min="0"
                placeholder="Min"
                value={filters.minCtcLpa}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, minCtcLpa: e.target.value }))
                }
                className="w-20 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              <span className="text-xs text-slate-400">–</span>
              <input
                type="number"
                step="0.5"
                min="0"
                placeholder="Max"
                value={filters.maxCtcLpa}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, maxCtcLpa: e.target.value }))
                }
                className="w-20 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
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
              onClick={loadOffers}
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
      ) : offers.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <Award className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Placement Offers Found
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            Create a draft offer for a SELECTED candidate or adjust filters.
          </p>
        </div>
      ) : (
        <>
          <div className="space-y-3">
            {offers.map((item) => (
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
                      <span className="rounded-md bg-blue-50 px-2 py-0.5 text-xs font-semibold text-blue-800">
                        {item.ctcLpa} LPA
                      </span>
                    </div>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
                      <span className="font-semibold text-slate-800">
                        {item.companyName} — {item.jobTitle}
                      </span>
                      <span>{formatEnumLabel(item.employmentType)}</span>
                      <span>{item.workLocation}</span>
                      <span>Joining: {formatDate(item.expectedJoiningDate)}</span>
                      <span>Expires: {formatDateTime(item.offerExpiryDate)}</span>
                    </div>

                    <p className="inline-flex items-center gap-1.5 text-[11px] text-slate-500">
                      <FileText className="h-3 w-3 text-slate-400" />
                      {item.offerLetterAvailable
                        ? 'Offer letter uploaded'
                        : 'No offer letter uploaded'}
                    </p>
                  </div>

                  <div className="flex shrink-0 flex-wrap items-center gap-2">
                    <button
                      type="button"
                      onClick={() => handleOpenDetails(item.id)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <Eye className="h-3.5 w-3.5" />
                      Details & Letter
                    </button>
                    {canManageOffers && isOfferEditable(item.status) && (
                      <button
                        type="button"
                        onClick={() => handleOpenEditModal(item)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                      >
                        <Edit3 className="h-3.5 w-3.5" />
                        Edit
                      </button>
                    )}
                    {canManageOffers && canReleaseOffer(item.status) && (
                      <button
                        type="button"
                        onClick={() => setReleaseTarget(item)}
                        className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-700 px-3 py-2 text-xs font-semibold text-white hover:bg-emerald-800"
                      >
                        <Send className="h-3.5 w-3.5" />
                        Release
                      </button>
                    )}
                    {item.offerLetterAvailable && (
                      <button
                        type="button"
                        disabled={Boolean(busyAction)}
                        onClick={() => handleDownloadOfferLetter(item)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                      >
                        <Download className="h-3.5 w-3.5" />
                        PDF
                      </button>
                    )}
                    {canManageOffers && canWithdrawOffer(item.status) && (
                      <button
                        type="button"
                        onClick={() => {
                          setWithdrawRemarks('');
                          setWithdrawTarget(item);
                        }}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3 py-2 text-xs font-semibold text-red-700 hover:bg-red-50"
                      >
                        <RotateCcw className="h-3.5 w-3.5" />
                        Withdraw
                      </button>
                    )}
                    {canManageOffers && isOfferEditable(item.status) && (
                      <button
                        type="button"
                        onClick={() => setDeleteTarget(item)}
                        title="Delete Draft Offer"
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

          {pagedOffers.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedOffers.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedOffers.totalPages}</strong> (
                {pagedOffers.totalElements} offers)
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
                  disabled={pagedOffers.last}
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

      {canManageOffers && (
        <OfferFormModal
          open={formOpen}
          mode={formMode}
          initialOffer={editingOffer}
          defaultApplicationId={initialQueryAppId}
          selectedApplications={selectedApplications}
          submitting={submittingForm}
          apiError={formApiError}
          apiFieldErrors={formFieldErrors}
          onClose={handleCloseForm}
          onSubmit={handleSubmitForm}
        />
      )}

      <OfferDetailsModal
        open={detailOpen}
        loading={detailLoading}
        error={detailError}
        offer={detailData}
        busyAction={busyAction}
        letterUploadProgress={letterUploadProgress}
        letterError={letterError}
        readOnly={!canManageOffers}
        onClose={() => {
          setDetailOpen(false);
          setSelectedOfferId(null);
          setDetailData(null);
          setLetterError('');
        }}
        onRetry={() => selectedOfferId && fetchOfferDetails(selectedOfferId)}
        onEditDraft={canManageOffers ? (item) => handleOpenEditModal(item) : undefined}
        onRequestRelease={canManageOffers ? (item) => setReleaseTarget(item) : undefined}
        onRequestWithdraw={
          canManageOffers
            ? (item) => {
                setWithdrawRemarks('');
                setWithdrawTarget(item);
              }
            : undefined
        }
        onUploadOfferLetter={canManageOffers ? handleUploadOfferLetter : undefined}
        onDownloadOfferLetter={handleDownloadOfferLetter}
        onDeleteDraft={canManageOffers ? (item) => setDeleteTarget(item) : undefined}
      />

      {canManageOffers && (
        <>
          <ConfirmDialog
            open={Boolean(releaseTarget)}
            title="Release Placement Offer"
            description={
              releaseTarget
                ? `Release ${releaseTarget.jobTitle} offer (${releaseTarget.ctcLpa} LPA) for ${releaseTarget.companyName} to ${releaseTarget.studentName}?`
                : ''
            }
            confirmLabel="Release Offer"
            variant="primary"
            confirmLoading={busyAction === 'release'}
            onConfirm={handleConfirmRelease}
            onCancel={() => {
              if (busyAction !== 'release') setReleaseTarget(null);
            }}
          />

          <ConfirmDialog
            open={Boolean(withdrawTarget)}
            title="Withdraw Placement Offer"
            description={
              withdrawTarget
                ? `Withdraw ${withdrawTarget.jobTitle} offer for ${withdrawTarget.studentName}?`
                : ''
            }
            confirmLabel="Yes, Withdraw Offer"
            variant="danger"
            confirmLoading={busyAction === 'withdraw'}
            onConfirm={handleConfirmWithdraw}
            onCancel={() => {
              if (busyAction !== 'withdraw') {
                setWithdrawTarget(null);
                setWithdrawRemarks('');
              }
            }}
          >
            <div>
              <label className="block text-xs font-medium text-slate-700">
                Withdrawal Remarks (Optional)
              </label>
              <textarea
                rows={2}
                maxLength={1000}
                placeholder="Reason for withdrawing offer..."
                value={withdrawRemarks}
                onChange={(e) => setWithdrawRemarks(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>
          </ConfirmDialog>

          <ConfirmDialog
            open={Boolean(deleteTarget)}
            title="Delete Draft Offer"
            description={
              deleteTarget
                ? `Permanently delete draft offer #${deleteTarget.id} (${deleteTarget.jobTitle}) for ${deleteTarget.studentName} and remove any uploaded offer letter?`
                : ''
            }
            confirmLabel="Yes, Delete Draft"
            variant="danger"
            confirmLoading={busyAction === 'delete'}
            onConfirm={handleConfirmDeleteDraft}
            onCancel={() => {
              if (busyAction !== 'delete') setDeleteTarget(null);
            }}
          />
        </>
      )}
    </div>
  );
}
