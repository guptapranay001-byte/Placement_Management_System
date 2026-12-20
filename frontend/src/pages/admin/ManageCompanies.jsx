import { useCallback, useEffect, useState } from 'react';
import {
  Building2,
  Plus,
  Search,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Eye,
  Edit3,
  Trash2,
  Power,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { companyService } from '../../services/companyService';
import { parseApiError } from '../../utils/apiError';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  COMPANY_SIZE_OPTIONS,
  formatCompanySize,
} from '../../features/company/companyFormUtils';
import { VERIFICATION_STATUS_OPTIONS } from '../../features/admin/adminUtils';
import { CompanyFormModal } from '../../features/admin/CompanyFormModal';
import { CompanyDetailsModal } from '../../features/admin/CompanyDetailsModal';

const PAGE_SIZE = 10;

const INITIAL_FILTERS = {
  search: '',
  industry: '',
  location: '',
  companySize: '',
  verificationStatus: '',
};

export default function ManageCompanies() {
  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pagedCompanies, setPagedCompanies] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  // Details & Verification modal
  const [detailOpen, setDetailOpen] = useState(false);
  const [selectedCompanyId, setSelectedCompanyId] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [detailData, setDetailData] = useState(null);
  const [busyAction, setBusyAction] = useState('');
  const [verificationError, setVerificationError] = useState('');

  // Create / Edit modal
  const [formOpen, setFormOpen] = useState(false);
  const [formMode, setFormMode] = useState('create');
  const [editingCompany, setEditingCompany] = useState(null);
  const [loadingEdit, setLoadingEdit] = useState(false);
  const [submittingForm, setSubmittingForm] = useState(false);
  const [formApiError, setFormApiError] = useState('');
  const [formFieldErrors, setFormFieldErrors] = useState({});

  // Delete & Account Status confirmation
  const [deleteTarget, setDeleteTarget] = useState(null);
  const [accountStatusTarget, setAccountStatusTarget] = useState(null);

  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const loadCompanies = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'updatedAt,desc',
    };
    if (appliedFilters.search.trim()) params.search = appliedFilters.search.trim();
    if (appliedFilters.industry.trim()) params.industry = appliedFilters.industry.trim();
    if (appliedFilters.location.trim()) params.location = appliedFilters.location.trim();
    if (appliedFilters.companySize) params.companySize = appliedFilters.companySize;
    if (appliedFilters.verificationStatus) {
      params.verificationStatus = appliedFilters.verificationStatus;
    }

    try {
      const response = await companyService.listCompanies(params);
      setPagedCompanies(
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
      const parsed = parseApiError(err, 'Unable to load partner companies');
      setError(parsed.message);
      setPagedCompanies((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, page]);

  useEffect(() => {
    loadCompanies();
  }, [loadCompanies]);

  const fetchCompanyDetails = useCallback(async (companyId) => {
    setDetailLoading(true);
    setDetailError('');
    try {
      const details = await companyService.getCompanyById(companyId);
      setDetailData(details);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load company details');
      setDetailError(parsed.message);
      setDetailData(null);
    } finally {
      setDetailLoading(false);
    }
  }, []);

  const handleOpenDetails = (companyId) => {
    setSelectedCompanyId(companyId);
    setVerificationError('');
    setDetailOpen(true);
    fetchCompanyDetails(companyId);
  };

  const handleOpenCreateModal = () => {
    setFormMode('create');
    setEditingCompany(null);
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);
  };

  const handleOpenEditModal = async (companyOrId) => {
    setFormMode('edit');
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);

    if (typeof companyOrId === 'object' && companyOrId.recruiterInfo) {
      setEditingCompany(companyOrId);
      setLoadingEdit(false);
      return;
    }

    const id = typeof companyOrId === 'object' ? companyOrId.id : companyOrId;
    setEditingCompany(null);
    setLoadingEdit(true);
    try {
      const full = await companyService.getCompanyById(id);
      setEditingCompany(full);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load company profile for editing');
      setFormApiError(parsed.message);
    } finally {
      setLoadingEdit(false);
    }
  };

  const handleSubmitForm = async (payload, companyId) => {
    setSubmittingForm(true);
    setFormApiError('');
    setFormFieldErrors({});
    setActionSuccess('');
    setActionError('');

    try {
      const saved =
        formMode === 'edit'
          ? await companyService.updateCompanyByAdmin(companyId, payload)
          : await companyService.createCompanyByAdmin(payload);

      setFormOpen(false);
      setEditingCompany(null);
      if (detailOpen && selectedCompanyId === saved.id) {
        setDetailData(saved);
      }
      setActionSuccess(
        formMode === 'edit'
          ? `Company profile for ${saved.companyName} updated.`
          : `Company record created for ${saved.companyName}.`
      );
      await loadCompanies();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to save company profile');
      setFormApiError(parsed.message);
      setFormFieldErrors(parsed.validationErrors || {});
    } finally {
      setSubmittingForm(false);
    }
  };

  const handleUpdateVerification = async (companyId, payload) => {
    setBusyAction('verification');
    setVerificationError('');
    setActionSuccess('');

    try {
      const updated = await companyService.updateCompanyVerification(companyId, payload);
      setDetailData(updated);
      setActionSuccess(
        `${updated.companyName} verification updated to ${updated.verificationStatus}.`
      );
      await loadCompanies();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update company verification');
      setVerificationError(parsed.message);
    } finally {
      setBusyAction('');
    }
  };

  const handleUpdateAccountStatus = async (companyId, enabled) => {
    setBusyAction('accountStatus');
    setActionError('');
    setActionSuccess('');
    setVerificationError('');

    try {
      const updated = await companyService.updateCompanyAccountStatus(companyId, enabled);
      if (detailOpen && selectedCompanyId === companyId) {
        setDetailData(updated);
      }
      setActionSuccess(
        `${updated.companyName} account ${updated.accountEnabled ? 'activated' : 'deactivated'}.`
      );
      setAccountStatusTarget(null);
      await loadCompanies();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update company account status');
      if (detailOpen && selectedCompanyId === companyId) {
        setVerificationError(parsed.message);
      } else {
        setActionError(parsed.message);
      }
      setAccountStatusTarget(null);
    } finally {
      setBusyAction('');
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setBusyAction('delete');
    setActionError('');
    setActionSuccess('');

    try {
      await companyService.deleteCompanyByAdmin(deleteTarget.id);
      setActionSuccess(`Company profile "${deleteTarget.companyName}" deleted.`);
      if (detailOpen && selectedCompanyId === deleteTarget.id) {
        setDetailOpen(false);
        setSelectedCompanyId(null);
        setDetailData(null);
      }
      setDeleteTarget(null);
      await loadCompanies();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to delete company record');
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

  const companies = pagedCompanies.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Building2 className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Manage Companies
              </h1>
              {!loading && (
                <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                  {pagedCompanies.totalElements || 0} companies
                </span>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Review recruiting partners, approve or reject company verification requests, and maintain recruiter details.
            </p>
          </div>

          <button
            type="button"
            onClick={handleOpenCreateModal}
            className="inline-flex w-fit items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
          >
            <Plus className="h-4 w-4" />
            Create Company Profile
          </button>
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-6">
            <div className="lg:col-span-2">
              <label className="block text-xs font-medium text-slate-600">Search</label>
              <div className="relative mt-1">
                <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
                <input
                  type="text"
                  placeholder="Company name, recruiter, or email..."
                  value={filters.search}
                  onChange={(e) => setFilters((prev) => ({ ...prev, search: e.target.value }))}
                  className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Industry</label>
              <input
                type="text"
                placeholder="e.g. FinTech"
                value={filters.industry}
                onChange={(e) => setFilters((prev) => ({ ...prev, industry: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Location</label>
              <input
                type="text"
                placeholder="e.g. Pune"
                value={filters.location}
                onChange={(e) => setFilters((prev) => ({ ...prev, location: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Company Size</label>
              <select
                value={filters.companySize}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, companySize: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Sizes</option>
                {COMPANY_SIZE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Verification</label>
              <select
                value={filters.verificationStatus}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, verificationStatus: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {VERIFICATION_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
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
            onClick={loadCompanies}
            className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
          >
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <div className="space-y-3">
          {[1, 2, 3, 4].map((i) => (
            <div key={i} className="h-16 animate-pulse rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : companies.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <Building2 className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Companies Found
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            No company profiles matched the current filters.
          </p>
        </div>
      ) : (
        <>
          <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wide text-slate-600">
                  <tr>
                    <th className="px-4 py-3">Company</th>
                    <th className="px-4 py-3">Location & Size</th>
                    <th className="px-4 py-3">Recruiter Contact</th>
                    <th className="px-4 py-3">Verification</th>
                    <th className="px-4 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {companies.map((co) => (
                    <tr key={co.id} className="hover:bg-slate-50/70">
                      <td className="px-4 py-3">
                        <p className="font-semibold text-slate-900">{co.companyName}</p>
                        <p className="text-xs text-slate-500">
                          {co.industry} · {co.contactEmail}
                        </p>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-700">
                        <p className="font-medium text-slate-900">{co.location}</p>
                        <p className="text-slate-500">{formatCompanySize(co.companySize)}</p>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-700">
                        <p className="font-medium text-slate-900">{co.recruiterName || 'N/A'}</p>
                        <p className="text-slate-500">{co.recruiterEmail || 'N/A'}</p>
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex flex-wrap items-center gap-1.5">
                          <StatusBadge status={co.verificationStatus} />
                          <span
                            className={`rounded-full px-2 py-0.5 text-[11px] font-semibold ${
                              co.accountEnabled !== false
                                ? 'bg-emerald-50 text-emerald-700'
                                : 'bg-rose-50 text-rose-700'
                            }`}
                          >
                            {co.accountEnabled !== false ? 'Active' : 'Disabled'}
                          </span>
                        </div>
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex items-center justify-end gap-1.5">
                          <button
                            type="button"
                            onClick={() => handleOpenDetails(co.id)}
                            title="View & Verify"
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                          >
                            <Eye className="h-3.5 w-3.5" />
                            Review
                          </button>
                          <button
                            type="button"
                            onClick={() =>
                              setAccountStatusTarget({
                                company: co,
                                nextEnabled: co.accountEnabled === false,
                              })
                            }
                            title={
                              co.accountEnabled !== false
                                ? 'Deactivate Account'
                                : 'Activate Account'
                            }
                            className={`rounded-lg border bg-white p-1.5 ${
                              co.accountEnabled !== false
                                ? 'border-amber-200 text-amber-700 hover:bg-amber-50'
                                : 'border-emerald-200 text-emerald-700 hover:bg-emerald-50'
                            }`}
                          >
                            <Power className="h-3.5 w-3.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => handleOpenEditModal(co.id)}
                            title="Edit Company"
                            className="rounded-lg border border-slate-300 bg-white p-1.5 text-slate-700 hover:bg-slate-50"
                          >
                            <Edit3 className="h-3.5 w-3.5" />
                          </button>
                          <button
                            type="button"
                            onClick={() => setDeleteTarget(co)}
                            title="Delete Company"
                            className="rounded-lg border border-red-200 bg-white p-1.5 text-red-700 hover:bg-red-50"
                          >
                            <Trash2 className="h-3.5 w-3.5" />
                          </button>
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {pagedCompanies.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedCompanies.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedCompanies.totalPages}</strong> (
                {pagedCompanies.totalElements} companies)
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
                  disabled={pagedCompanies.last}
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

      <CompanyDetailsModal
        open={detailOpen}
        loading={detailLoading}
        error={detailError}
        company={detailData}
        busyAction={busyAction}
        verificationError={verificationError}
        onClose={() => {
          setDetailOpen(false);
          setSelectedCompanyId(null);
          setDetailData(null);
          setVerificationError('');
        }}
        onRetry={() => selectedCompanyId && fetchCompanyDetails(selectedCompanyId)}
        onEditCompany={(co) => handleOpenEditModal(co)}
        onUpdateVerification={handleUpdateVerification}
        onUpdateAccountStatus={handleUpdateAccountStatus}
        onRequestDelete={(co) => setDeleteTarget(co)}
      />

      <CompanyFormModal
        open={formOpen}
        mode={formMode}
        initialCompany={editingCompany}
        loadingInitial={loadingEdit}
        submitting={submittingForm}
        apiError={formApiError}
        apiFieldErrors={formFieldErrors}
        onClose={() => {
          setFormOpen(false);
          setEditingCompany(null);
        }}
        onSubmit={handleSubmitForm}
      />

      <ConfirmDialog
        open={Boolean(deleteTarget)}
        title="Delete Company Profile"
        description={
          deleteTarget
            ? `Permanently delete the company profile for ${deleteTarget.companyName}? This action cannot be undone.`
            : ''
        }
        confirmLabel="Yes, Delete Company"
        variant="danger"
        confirmLoading={busyAction === 'delete'}
        onConfirm={handleConfirmDelete}
        onCancel={() => {
          if (busyAction !== 'delete') setDeleteTarget(null);
        }}
      />

      <ConfirmDialog
        open={Boolean(accountStatusTarget)}
        title={
          accountStatusTarget?.nextEnabled
            ? 'Activate Company Account'
            : 'Deactivate Company Account'
        }
        description={
          accountStatusTarget
            ? accountStatusTarget.nextEnabled
              ? `Re-enable login access for ${accountStatusTarget.company.companyName}?`
              : `Disable login access for ${accountStatusTarget.company.companyName} and revoke active refresh tokens? Existing company and drive records will be preserved.`
            : ''
        }
        confirmLabel={accountStatusTarget?.nextEnabled ? 'Activate' : 'Deactivate'}
        variant={accountStatusTarget?.nextEnabled ? 'primary' : 'danger'}
        confirmLoading={busyAction === 'accountStatus'}
        onConfirm={() =>
          accountStatusTarget &&
          handleUpdateAccountStatus(
            accountStatusTarget.company.id,
            accountStatusTarget.nextEnabled
          )
        }
        onCancel={() => {
          if (busyAction !== 'accountStatus') setAccountStatusTarget(null);
        }}
      />
    </div>
  );
}
