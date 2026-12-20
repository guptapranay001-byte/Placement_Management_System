import { useCallback, useEffect, useState } from 'react';
import {
  Building2,
  AlertTriangle,
  Loader2,
  Search,
  UserCheck,
  RefreshCw,
  ChevronLeft,
  ChevronRight,
  X,
} from 'lucide-react';
import { companyService } from '../../services/companyService';
import { parseApiError } from '../../utils/apiError';
import { CompanyDetailsSection } from '../company/CompanyDetailsSection';
import { RecruiterDetailsSection } from '../company/RecruiterDetailsSection';
import {
  buildCompanyProfilePayload,
  createEmptyCompanyForm,
  mapCompanyProfileToForm,
  validateCompanyProfileForm,
} from '../company/companyFormUtils';
import { buildUnprofiledCompanyParams, validateAdminUserId } from './adminUtils';

export function CompanyFormModal({
  open,
  mode = 'create',
  initialCompany = null,
  loadingInitial = false,
  submitting = false,
  apiError = '',
  apiFieldErrors = {},
  onClose,
  onSubmit,
}) {
  const isEdit = mode === 'edit';

  const [userId, setUserId] = useState('');
  const [form, setForm] = useState(() => createEmptyCompanyForm());
  const [clientErrors, setClientErrors] = useState({});
  const [formError, setFormError] = useState('');

  // Unprofiled COMPANY user selector state (create mode only)
  const [unprofiledSearch, setUnprofiledSearch] = useState('');
  const [unprofiledPage, setUnprofiledPage] = useState(0);
  const [unprofiledUsers, setUnprofiledUsers] = useState([]);
  const [unprofiledMeta, setUnprofiledMeta] = useState({ totalPages: 0, last: true, totalElements: 0 });
  const [unprofiledLoading, setUnprofiledLoading] = useState(false);
  const [unprofiledError, setUnprofiledError] = useState('');
  const [selectedUnprofiledUser, setSelectedUnprofiledUser] = useState(null);

  useEffect(() => {
    if (!open) return;
    if (isEdit && initialCompany) {
      setForm(mapCompanyProfileToForm(initialCompany));
      setUserId(initialCompany.userId ? String(initialCompany.userId) : '');
    } else {
      setUserId('');
      setForm(createEmptyCompanyForm());
    }
    setUnprofiledSearch('');
    setUnprofiledPage(0);
    setUnprofiledUsers([]);
    setUnprofiledMeta({ totalPages: 0, last: true, totalElements: 0 });
    setUnprofiledError('');
    setSelectedUnprofiledUser(null);
    setClientErrors({});
    setFormError('');
  }, [open, isEdit, initialCompany]);

  const fetchUnprofiledUsers = useCallback(async () => {
    if (!open || isEdit) return;
    setUnprofiledLoading(true);
    setUnprofiledError('');
    try {
      const params = buildUnprofiledCompanyParams({
        page: unprofiledPage,
        size: 10,
        sort: 'createdAt,desc',
        search: unprofiledSearch,
      });
      const response = await companyService.listUnprofiledUsers(params);
      setUnprofiledUsers(response?.content || []);
      setUnprofiledMeta({
        totalPages: response?.totalPages || 0,
        last: response?.last ?? true,
        totalElements: response?.totalElements || 0,
      });
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load unprofiled company accounts');
      setUnprofiledError(parsed.message);
      setUnprofiledUsers([]);
    } finally {
      setUnprofiledLoading(false);
    }
  }, [open, isEdit, unprofiledPage, unprofiledSearch]);

  useEffect(() => {
    if (!open || isEdit) return undefined;
    const timer = setTimeout(() => {
      fetchUnprofiledUsers();
    }, 200);
    return () => clearTimeout(timer);
  }, [open, isEdit, fetchUnprofiledUsers]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !submitting) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, submitting, onClose]);

  if (!open) return null;

  const mergedErrors = { ...clientErrors, ...apiFieldErrors };

  const clearErrorKey = (key) => {
    setClientErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const handleCompanyFieldChange = (field, value) => {
    setForm((prev) => ({
      ...prev,
      [field]: value,
    }));
    clearErrorKey(field);
  };

  const handleRecruiterFieldChange = (field, value) => {
    setForm((prev) => ({
      ...prev,
      recruiterInfo: {
        ...prev.recruiterInfo,
        [field]: value,
      },
    }));
    clearErrorKey(`recruiterInfo.${field}`);
    clearErrorKey(field);
  };

  const handleSelectUnprofiledUser = (candidate) => {
    if (!candidate) return;
    setSelectedUnprofiledUser(candidate);
    setUserId(String(candidate.userId));
    clearErrorKey('userId');
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return;
    setFormError('');

    const errors = validateCompanyProfileForm(form, { includeRecruiter: true });
    if (!isEdit) {
      const userIdErr = validateAdminUserId(userId);
      if (userIdErr) errors.userId = userIdErr;
    }

    if (Object.keys(errors).length > 0) {
      setClientErrors(errors);
      setFormError('Please correct the highlighted company and recruiter fields.');
      return;
    }

    const payload = buildCompanyProfilePayload(form);
    if (!isEdit) {
      payload.userId = Number.parseInt(userId.trim(), 10);
    }

    await onSubmit?.(payload, initialCompany?.id);
  };

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="admin-company-form-title"
      onClick={() => {
        if (!submitting) onClose?.();
      }}
    >
      <div
        className="flex max-h-[92vh] w-full max-w-5xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-slate-50 shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 bg-white px-6 py-4">
          <div className="flex items-center gap-2.5">
            <Building2 className="h-5 w-5 text-blue-700" />
            <div>
              <h2 id="admin-company-form-title" className="text-base font-bold text-slate-900">
                {isEdit ? 'Edit Company Profile' : 'Create Company Profile'}
              </h2>
              <p className="text-xs text-slate-500">
                {isEdit && initialCompany
                  ? `${initialCompany.companyName} (ID #${initialCompany.id})`
                  : 'Link an existing registered COMPANY user ID to a partner company record.'}
              </p>
            </div>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Close company form"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 space-y-5 overflow-y-auto p-6" noValidate>
          {loadingInitial ? (
            <div className="animate-pulse space-y-4">
              <div className="h-44 rounded-xl bg-white" />
              <div className="h-44 rounded-xl bg-white" />
            </div>
          ) : (
            <>
              {(apiError || formError) && (
                <div className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-xs text-red-800">
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                  <span>{apiError || formError}</span>
                </div>
              )}

              {!isEdit && (
                <section className="space-y-4 rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
                  <div>
                    <h3 className="text-sm font-semibold text-slate-900">
                      Select Registered Company Account <span className="text-red-500">*</span>
                    </h3>
                    <p className="text-xs text-slate-500">
                      Search registered COMPANY accounts without an existing profile, or enter a user ID manually.
                    </p>
                  </div>

                  <div className="relative">
                    <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
                    <input
                      type="text"
                      aria-label="Search unprofiled company accounts"
                      placeholder="Search by recruiter/company name or email..."
                      value={unprofiledSearch}
                      onChange={(e) => {
                        setUnprofiledSearch(e.target.value);
                        setUnprofiledPage(0);
                      }}
                      className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                    />
                  </div>

                  {unprofiledLoading ? (
                    <div className="animate-pulse space-y-2">
                      <div className="h-10 rounded-lg bg-slate-100" />
                      <div className="h-10 rounded-lg bg-slate-100" />
                    </div>
                  ) : unprofiledError ? (
                    <div className="flex items-center justify-between gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-xs text-red-800">
                      <span>{unprofiledError}</span>
                      <button
                        type="button"
                        onClick={fetchUnprofiledUsers}
                        className="inline-flex items-center gap-1 rounded bg-red-700 px-2.5 py-1 font-semibold text-white hover:bg-red-800"
                      >
                        <RefreshCw className="h-3 w-3" />
                        Retry
                      </button>
                    </div>
                  ) : unprofiledUsers.length === 0 ? (
                    <p className="rounded-lg border border-dashed border-slate-200 bg-slate-50 px-3 py-3 text-xs text-slate-500">
                      No unprofiled COMPANY accounts found for the current search.
                    </p>
                  ) : (
                    <>
                      <div className="max-h-48 divide-y divide-slate-100 overflow-y-auto rounded-lg border border-slate-200">
                        {unprofiledUsers.map((candidate) => {
                          const isSelected = String(candidate.userId) === String(userId).trim();
                          return (
                            <button
                              key={candidate.userId}
                              type="button"
                              onClick={() => handleSelectUnprofiledUser(candidate)}
                              className={`flex w-full items-center justify-between gap-3 px-3 py-2.5 text-left text-xs transition ${
                                isSelected
                                  ? 'bg-blue-50 text-blue-900'
                                  : 'bg-white text-slate-700 hover:bg-slate-50'
                              }`}
                            >
                              <div className="min-w-0">
                                <p className="truncate font-semibold text-slate-900">
                                  {candidate.fullName}
                                </p>
                                <p className="truncate text-[11px] text-slate-500">
                                  {candidate.email}
                                </p>
                              </div>
                              <div className="flex shrink-0 items-center gap-2">
                                <span
                                  className={`rounded px-2 py-0.5 text-[10px] font-semibold ${
                                    candidate.enabled
                                      ? 'bg-emerald-50 text-emerald-700'
                                      : 'bg-rose-50 text-rose-700'
                                  }`}
                                >
                                  {candidate.enabled ? 'Active' : 'Disabled'}
                                </span>
                                <span className="font-mono text-[11px] text-slate-500">
                                  #{candidate.userId}
                                </span>
                              </div>
                            </button>
                          );
                        })}
                      </div>
                      {unprofiledMeta.totalPages > 1 && (
                        <div className="flex items-center justify-between text-xs text-slate-600">
                          <span>
                            Page {unprofiledPage + 1} of {unprofiledMeta.totalPages} ({unprofiledMeta.totalElements} accounts)
                          </span>
                          <div className="flex items-center gap-1.5">
                            <button
                              type="button"
                              disabled={unprofiledPage === 0}
                              onClick={() => setUnprofiledPage((p) => Math.max(0, p - 1))}
                              className="inline-flex items-center gap-1 rounded border border-slate-300 px-2 py-1 hover:bg-slate-50 disabled:opacity-50"
                            >
                              <ChevronLeft className="h-3 w-3" />
                              Prev
                            </button>
                            <button
                              type="button"
                              disabled={unprofiledMeta.last}
                              onClick={() => setUnprofiledPage((p) => p + 1)}
                              className="inline-flex items-center gap-1 rounded border border-slate-300 px-2 py-1 hover:bg-slate-50 disabled:opacity-50"
                            >
                              Next
                              <ChevronRight className="h-3 w-3" />
                            </button>
                          </div>
                        </div>
                      )}
                    </>
                  )}

                  {selectedUnprofiledUser && (
                    <div className="flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-900">
                      <UserCheck className="h-4 w-4 shrink-0 text-emerald-700" />
                      <span>
                        Selected: <strong>{selectedUnprofiledUser.fullName}</strong> (
                        {selectedUnprofiledUser.email}) · User ID #{selectedUnprofiledUser.userId}
                      </span>
                    </div>
                  )}

                  <div className="border-t border-slate-100 pt-3">
                    <label className="block text-xs font-medium text-slate-700">
                      Registered Company User ID (auto-filled or manual) <span className="text-red-500">*</span>
                    </label>
                    <input
                      type="number"
                      min={1}
                      placeholder="Enter existing COMPANY account user ID (e.g. 3)"
                      value={userId}
                      onChange={(e) => {
                        const nextVal = e.target.value;
                        setUserId(nextVal);
                        if (
                          selectedUnprofiledUser &&
                          String(selectedUnprofiledUser.userId) !== String(nextVal).trim()
                        ) {
                          setSelectedUnprofiledUser(null);
                        }
                        clearErrorKey('userId');
                      }}
                      className="mt-1 w-full max-w-sm rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                    />
                    {mergedErrors.userId && (
                      <p className="mt-1 text-xs text-red-600">{mergedErrors.userId}</p>
                    )}
                  </div>
                </section>
              )}

              <CompanyDetailsSection
                form={form}
                fieldErrors={mergedErrors}
                onChange={handleCompanyFieldChange}
              />

              <RecruiterDetailsSection
                recruiterInfo={form.recruiterInfo}
                fieldErrors={mergedErrors}
                onChange={handleRecruiterFieldChange}
                showIndependentSave={false}
              />
            </>
          )}

          <div className="flex items-center justify-end gap-2.5 border-t border-slate-200 bg-white px-6 py-4 -mx-6 -mb-6">
            <button
              type="button"
              disabled={submitting}
              onClick={onClose}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting || loadingInitial}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              {isEdit ? 'Save Company Changes' : 'Create Company Profile'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
