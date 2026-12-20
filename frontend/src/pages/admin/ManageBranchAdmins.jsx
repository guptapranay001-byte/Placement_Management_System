import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  ChevronLeft,
  ChevronRight,
  Edit3,
  Filter,
  GitBranch,
  Plus,
  Power,
  RotateCcw,
  Search,
  ShieldCheck,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { adminUserService } from '../../services/adminUserService';
import { parseApiError } from '../../utils/apiError';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  ADMIN_ENABLED_FILTER_OPTIONS,
  ADMIN_ROLE_FILTER_OPTIONS,
  FOUNDATION_BRANCH_OPTIONS,
  getBranchLabel,
} from '../../features/admin/branchAdminUtils';
import { BranchAdminFormModal } from '../../features/admin/BranchAdminFormModal';
import { BranchAdminBranchModal } from '../../features/admin/BranchAdminBranchModal';
import { formatDateTime } from '../../features/placement/driveFormatters';

const PAGE_SIZE = 10;

const INITIAL_FILTERS = {
  search: '',
  role: 'BRANCH_ADMIN',
  branch: '',
  enabled: '',
};

export default function ManageBranchAdmins() {
  const { user: currentUser } = useAuth();

  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pagedAdmins, setPagedAdmins] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  // Create / Edit Modal
  const [formOpen, setFormOpen] = useState(false);
  const [formMode, setFormMode] = useState('create');
  const [editingAdmin, setEditingAdmin] = useState(null);
  const [submittingForm, setSubmittingForm] = useState(false);
  const [formApiError, setFormApiError] = useState('');
  const [formFieldErrors, setFormFieldErrors] = useState({});

  // Branch reassignment modal
  const [branchModalAdmin, setBranchModalAdmin] = useState(null);
  const [branchError, setBranchError] = useState('');
  const [branchBusy, setBranchBusy] = useState(false);

  // Status toggle confirmation
  const [statusTarget, setStatusTarget] = useState(null);
  const [statusBusy, setStatusBusy] = useState(false);

  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const loadAdmins = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'createdAt,desc',
    };
    if (appliedFilters.search.trim()) params.search = appliedFilters.search.trim();
    if (appliedFilters.role) params.role = appliedFilters.role;
    if (appliedFilters.branch) params.branch = appliedFilters.branch;
    if (appliedFilters.enabled === 'true') params.enabled = true;
    if (appliedFilters.enabled === 'false') params.enabled = false;

    try {
      const response = await adminUserService.listAdminUsers(params);
      setPagedAdmins(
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
      const parsed = parseApiError(err, 'Unable to load admin accounts');
      setError(parsed.message);
      setPagedAdmins((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, page]);

  useEffect(() => {
    loadAdmins();
  }, [loadAdmins]);

  const handleOpenCreate = () => {
    setFormMode('create');
    setEditingAdmin(null);
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);
  };

  const handleOpenEdit = async (adminItem) => {
    setFormMode('edit');
    setEditingAdmin(adminItem);
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);
    try {
      const fresh = await adminUserService.getAdminUserById(adminItem.id);
      setEditingAdmin(fresh);
    } catch {
      // Keep row snapshot if detail refresh fails
    }
  };

  const handleFormSubmit = async (payload) => {
    setSubmittingForm(true);
    setFormApiError('');
    setFormFieldErrors({});
    setActionSuccess('');
    setActionError('');

    try {
      if (formMode === 'create') {
        const created = await adminUserService.createBranchAdmin(payload);
        setFormOpen(false);
        setActionSuccess(
          `Created BRANCH_ADMIN account for ${created.fullName} (${created.branch}).`
        );
        setPage(0);
      } else if (editingAdmin) {
        const updated = await adminUserService.updateBranchAdmin(editingAdmin.id, payload);
        setFormOpen(false);
        setActionSuccess(
          `Updated ${updated.fullName} (${updated.branch}).`
        );
      }
      await loadAdmins();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to save Branch Admin account');
      setFormApiError(parsed.message);
      setFormFieldErrors(parsed.validationErrors || {});
    } finally {
      setSubmittingForm(false);
    }
  };

  const handleBranchReassign = async (userId, nextBranch) => {
    setBranchBusy(true);
    setBranchError('');
    setActionSuccess('');
    setActionError('');
    try {
      const updated = await adminUserService.changeBranch(userId, nextBranch);
      setBranchModalAdmin(null);
      setActionSuccess(
        `Assigned ${updated.fullName} to ${updated.branch}. Active refresh tokens revoked.`
      );
      await loadAdmins();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to reassign branch');
      setBranchError(parsed.message);
    } finally {
      setBranchBusy(false);
    }
  };

  const handleConfirmStatusChange = async () => {
    if (!statusTarget) return;
    const nextEnabled = !statusTarget.enabled;
    setStatusBusy(true);
    setActionSuccess('');
    setActionError('');
    try {
      const updated = await adminUserService.updateStatus(statusTarget.id, nextEnabled);
      setStatusTarget(null);
      setActionSuccess(
        `${updated.fullName} is now ${updated.enabled ? 'enabled' : 'disabled'}.`
      );
      await loadAdmins();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update admin account status');
      setStatusTarget(null);
      setActionError(parsed.message);
    } finally {
      setStatusBusy(false);
    }
  };

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
              Super Admin Governance
            </p>
            <h1 className="mt-1 flex items-center gap-2 text-2xl font-bold text-slate-900">
              <ShieldCheck className="h-6 w-6 text-blue-700" />
              Manage Branch Admins
            </h1>
            <p className="mt-1 text-sm text-slate-600">
              Provision and govern department-scoped JECRC Foundation BRANCH_ADMIN accounts.
            </p>
          </div>

          <button
            type="button"
            onClick={handleOpenCreate}
            className="inline-flex items-center justify-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2.5 text-xs font-semibold text-white hover:bg-blue-800"
          >
            <Plus className="h-4 w-4" />
            Create Branch Admin
          </button>
        </div>
      </section>

      {actionSuccess && (
        <div
          role="status"
          className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800"
        >
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
          <span>{actionSuccess}</span>
        </div>
      )}

      {actionError && (
        <div
          role="alert"
          className="flex items-center gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700"
        >
          <AlertTriangle className="h-4 w-4 shrink-0 text-red-600" />
          <span>{actionError}</span>
        </div>
      )}

      {/* Search and Filters */}
      <form
        onSubmit={(e) => {
          e.preventDefault();
          setPage(0);
          setAppliedFilters({ ...filters });
        }}
        className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm"
      >
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-5">
          <div className="lg:col-span-2">
            <label htmlFor="admin-search" className="block text-xs font-medium text-slate-600">
              Search Name or Email
            </label>
            <div className="relative mt-1">
              <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
              <input
                id="admin-search"
                type="text"
                placeholder="Search by full name or email..."
                value={filters.search}
                onChange={(e) => setFilters((prev) => ({ ...prev, search: e.target.value }))}
                className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>
          </div>

          <div>
            <label htmlFor="admin-role-filter" className="block text-xs font-medium text-slate-600">
              Admin Role
            </label>
            <select
              id="admin-role-filter"
              value={filters.role}
              onChange={(e) => setFilters((prev) => ({ ...prev, role: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            >
              {ADMIN_ROLE_FILTER_OPTIONS.map((opt) => (
                <option key={opt.value || 'ALL_ROLES'} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="admin-branch-filter" className="block text-xs font-medium text-slate-600">
              Branch
            </label>
            <select
              id="admin-branch-filter"
              value={filters.branch}
              onChange={(e) => setFilters((prev) => ({ ...prev, branch: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            >
              <option value="">All Branches</option>
              {FOUNDATION_BRANCH_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.value}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="admin-status-filter" className="block text-xs font-medium text-slate-600">
              Account Status
            </label>
            <select
              id="admin-status-filter"
              value={filters.enabled}
              onChange={(e) => setFilters((prev) => ({ ...prev, enabled: e.target.value }))}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            >
              {ADMIN_ENABLED_FILTER_OPTIONS.map((opt) => (
                <option key={opt.value || 'ALL_STATUS'} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>
        </div>

        <div className="mt-4 flex flex-wrap items-center justify-end gap-2">
          <button
            type="button"
            onClick={() => {
              setFilters(INITIAL_FILTERS);
              setAppliedFilters(INITIAL_FILTERS);
              setPage(0);
            }}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
          >
            <RotateCcw className="h-3.5 w-3.5" />
            Reset
          </button>
          <button
            type="submit"
            className="inline-flex items-center gap-1.5 rounded-lg bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-slate-800"
          >
            <Filter className="h-3.5 w-3.5" />
            Apply Filters
          </button>
        </div>
      </form>

      {/* Admin Accounts Table */}
      <section className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
        {loading ? (
          <div className="space-y-3 p-6">
            {[1, 2, 3].map((row) => (
              <div key={row} className="h-12 animate-pulse rounded-lg bg-slate-100" />
            ))}
          </div>
        ) : error ? (
          <div className="p-6 text-sm text-red-700">
            <p className="font-semibold">Unable to load administrator records</p>
            <p className="mt-1">{error}</p>
            <button
              type="button"
              onClick={loadAdmins}
              className="mt-3 rounded-lg bg-red-700 px-4 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
            >
              Retry
            </button>
          </div>
        ) : pagedAdmins.content.length === 0 ? (
          <div className="px-6 py-12 text-center text-sm text-slate-500">
            No administrator accounts matched the current filters.
          </div>
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-left text-sm">
                <thead className="bg-slate-50 text-xs font-semibold uppercase tracking-wide text-slate-600">
                  <tr>
                    <th className="px-5 py-3">Administrator</th>
                    <th className="px-5 py-3">Role</th>
                    <th className="px-5 py-3">Assigned Branch</th>
                    <th className="px-5 py-3">Status</th>
                    <th className="px-5 py-3">Created</th>
                    <th className="px-5 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {pagedAdmins.content.map((item) => {
                    const isBranchAdmin = item.role === 'BRANCH_ADMIN';
                    const isSelf = currentUser?.id === item.id;
                    return (
                      <tr key={item.id} className="hover:bg-slate-50/70">
                        <td className="px-5 py-3.5">
                          <p className="font-semibold text-slate-900">
                            {item.fullName}
                            {isSelf && (
                              <span className="ml-2 rounded-full bg-slate-100 px-2 py-0.5 text-[10px] font-semibold text-slate-600">
                                You
                              </span>
                            )}
                          </p>
                          <p className="text-xs text-slate-500">{item.email}</p>
                        </td>

                        <td className="px-5 py-3.5">
                          <span
                            className={`inline-flex rounded-full border px-2.5 py-0.5 text-xs font-semibold ${
                              item.role === 'SUPER_ADMIN'
                                ? 'border-purple-200 bg-purple-50 text-purple-700'
                                : 'border-blue-200 bg-blue-50 text-blue-700'
                            }`}
                          >
                            {item.role}
                          </span>
                        </td>

                        <td className="px-5 py-3.5 text-xs text-slate-700">
                          {item.branch ? (
                            <span className="font-medium">{getBranchLabel(item.branch)}</span>
                          ) : (
                            <span className="text-slate-500">All 8 Foundation Branches</span>
                          )}
                        </td>

                        <td className="px-5 py-3.5">
                          <span
                            className={`inline-flex rounded-full border px-2.5 py-0.5 text-xs font-semibold ${
                              item.enabled
                                ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
                                : 'border-red-200 bg-red-50 text-red-700'
                            }`}
                          >
                            {item.enabled ? 'ACTIVE' : 'DISABLED'}
                          </span>
                        </td>

                        <td className="px-5 py-3.5 text-xs text-slate-500">
                          {formatDateTime(item.createdAt)}
                        </td>

                        <td className="px-5 py-3.5">
                          {isBranchAdmin ? (
                            <div className="flex flex-wrap items-center justify-end gap-2">
                              <button
                                type="button"
                                onClick={() => handleOpenEdit(item)}
                                className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                              >
                                <Edit3 className="h-3.5 w-3.5" />
                                Edit
                              </button>
                              <button
                                type="button"
                                onClick={() => {
                                  setBranchError('');
                                  setBranchModalAdmin(item);
                                }}
                                className="inline-flex items-center gap-1 rounded-lg border border-indigo-200 bg-indigo-50 px-2.5 py-1.5 text-xs font-semibold text-indigo-700 hover:bg-indigo-100"
                              >
                                <GitBranch className="h-3.5 w-3.5" />
                                Branch
                              </button>
                              <button
                                type="button"
                                onClick={() => setStatusTarget(item)}
                                className={`inline-flex items-center gap-1 rounded-lg border px-2.5 py-1.5 text-xs font-semibold ${
                                  item.enabled
                                    ? 'border-red-200 bg-red-50 text-red-700 hover:bg-red-100'
                                    : 'border-emerald-200 bg-emerald-50 text-emerald-700 hover:bg-emerald-100'
                                }`}
                              >
                                <Power className="h-3.5 w-3.5" />
                                {item.enabled ? 'Disable' : 'Enable'}
                              </button>
                            </div>
                          ) : (
                            <span className="block text-right text-xs text-slate-400">
                              Protected
                            </span>
                          )}
                        </td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>

            {pagedAdmins.totalPages > 1 && (
              <div className="flex items-center justify-between border-t border-slate-200 px-5 py-3 text-xs text-slate-600">
                <span>
                  Page {pagedAdmins.page + 1} of {pagedAdmins.totalPages} ·{' '}
                  {pagedAdmins.totalElements} account{pagedAdmins.totalElements === 1 ? '' : 's'}
                </span>
                <div className="flex items-center gap-2">
                  <button
                    type="button"
                    disabled={pagedAdmins.page <= 0}
                    onClick={() => setPage((p) => Math.max(0, p - 1))}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    <ChevronLeft className="h-3.5 w-3.5" />
                    Previous
                  </button>
                  <button
                    type="button"
                    disabled={pagedAdmins.last}
                    onClick={() => setPage((p) => p + 1)}
                    className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    Next
                    <ChevronRight className="h-3.5 w-3.5" />
                  </button>
                </div>
              </div>
            )}
          </>
        )}
      </section>

      <BranchAdminFormModal
        open={formOpen}
        mode={formMode}
        initialAdmin={editingAdmin}
        submitting={submittingForm}
        apiError={formApiError}
        apiFieldErrors={formFieldErrors}
        onClose={() => {
          if (!submittingForm) setFormOpen(false);
        }}
        onSubmit={handleFormSubmit}
      />

      <BranchAdminBranchModal
        open={Boolean(branchModalAdmin)}
        targetAdmin={branchModalAdmin}
        submitting={branchBusy}
        apiError={branchError}
        onClose={() => {
          if (!branchBusy) setBranchModalAdmin(null);
        }}
        onConfirmBranchChange={handleBranchReassign}
      />

      <ConfirmDialog
        open={Boolean(statusTarget)}
        variant={statusTarget?.enabled ? 'danger' : 'primary'}
        title={
          statusTarget?.enabled
            ? `Disable ${statusTarget?.fullName}?`
            : `Enable ${statusTarget?.fullName}?`
        }
        description={
          statusTarget?.enabled
            ? `This BRANCH_ADMIN (${statusTarget?.branch}) will lose dashboard access immediately and all active refresh tokens will be revoked.`
            : `This BRANCH_ADMIN (${statusTarget?.branch}) will regain access to the Admin Portal.`
        }
        confirmLabel={statusTarget?.enabled ? 'Disable Account' : 'Enable Account'}
        confirmLoading={statusBusy}
        onCancel={() => {
          if (!statusBusy) setStatusTarget(null);
        }}
        onConfirm={handleConfirmStatusChange}
      />
    </div>
  );
}
