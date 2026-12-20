import { useEffect, useState } from 'react';
import { Building2, AlertTriangle, Loader2, X } from 'lucide-react';
import { CompanyDetailsSection } from '../company/CompanyDetailsSection';
import { RecruiterDetailsSection } from '../company/RecruiterDetailsSection';
import {
  buildCompanyProfilePayload,
  createEmptyCompanyForm,
  mapCompanyProfileToForm,
  validateCompanyProfileForm,
} from '../company/companyFormUtils';
import { validateAdminUserId } from './adminUtils';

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

  useEffect(() => {
    if (!open) return;
    if (isEdit && initialCompany) {
      setForm(mapCompanyProfileToForm(initialCompany));
      setUserId(initialCompany.userId ? String(initialCompany.userId) : '');
    } else {
      setUserId('');
      setForm(createEmptyCompanyForm());
    }
    setClientErrors({});
    setFormError('');
  }, [open, isEdit, initialCompany]);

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

  const handleSubmit = async (e) => {
    e.preventDefault();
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
                <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
                  <label className="block text-sm font-medium text-slate-700">
                    Registered Company User ID <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="number"
                    min={1}
                    placeholder="Enter existing COMPANY account user ID (e.g. 3)"
                    value={userId}
                    onChange={(e) => {
                      setUserId(e.target.value);
                      clearErrorKey('userId');
                    }}
                    className="mt-1 w-full max-w-sm rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  <p className="mt-1 text-xs text-slate-500">
                    The backend links company records to an existing registered user account with COMPANY role.
                  </p>
                  {mergedErrors.userId && (
                    <p className="mt-1 text-xs text-red-600">{mergedErrors.userId}</p>
                  )}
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
