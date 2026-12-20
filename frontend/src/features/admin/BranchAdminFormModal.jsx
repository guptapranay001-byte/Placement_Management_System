import { useEffect, useState } from 'react';
import { AlertTriangle, Eye, EyeOff, Loader2, Shield, X } from 'lucide-react';
import {
  FOUNDATION_BRANCH_OPTIONS,
  validateBranchAdminForm,
} from './branchAdminUtils';

const EMPTY_FORM = {
  fullName: '',
  email: '',
  password: '',
  branch: 'IT',
};

export function BranchAdminFormModal({
  open,
  mode = 'create',
  initialAdmin = null,
  submitting = false,
  apiError = '',
  apiFieldErrors = {},
  onClose,
  onSubmit,
}) {
  const isEdit = mode === 'edit';

  const [form, setForm] = useState(EMPTY_FORM);
  const [showPassword, setShowPassword] = useState(false);
  const [clientErrors, setClientErrors] = useState({});
  const [formError, setFormError] = useState('');

  useEffect(() => {
    if (!open) return;
    if (isEdit && initialAdmin) {
      setForm({
        fullName: initialAdmin.fullName || '',
        email: initialAdmin.email || '',
        password: '',
        branch: initialAdmin.branch || 'IT',
      });
    } else {
      setForm(EMPTY_FORM);
    }
    setShowPassword(false);
    setClientErrors({});
    setFormError('');
  }, [open, isEdit, initialAdmin]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (event) => {
      if (event.key === 'Escape' && !submitting) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, submitting, onClose]);

  if (!open) return null;

  const mergedErrors = { ...clientErrors, ...apiFieldErrors };
  const err = (field) => mergedErrors[field];

  const handleChange = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    if (clientErrors[field]) {
      setClientErrors((prev) => {
        const next = { ...prev };
        delete next[field];
        return next;
      });
    }
    if (formError) setFormError('');
  };

  const handleSubmit = (event) => {
    event.preventDefault();
    setFormError('');

    const errors = validateBranchAdminForm(form, mode);
    if (Object.keys(errors).length > 0) {
      setClientErrors(errors);
      setFormError('Please correct the highlighted fields before saving.');
      return;
    }

    const payload = {
      fullName: form.fullName.trim(),
      email: form.email.trim(),
      branch: form.branch,
      ...(isEdit
        ? form.password.length > 0
          ? { password: form.password }
          : {}
        : { password: form.password }),
    };
    onSubmit?.(payload);
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="branch-admin-modal-title"
      onClick={() => {
        if (!submitting) onClose?.();
      }}
    >
      <div
        className="w-full max-w-lg rounded-xl border border-slate-200 bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between border-b border-slate-200 px-6 py-4">
          <div className="flex items-center gap-3">
            <div className="flex h-10 w-10 items-center justify-center rounded-lg border border-blue-200 bg-blue-50 text-blue-700">
              <Shield className="h-5 w-5" />
            </div>
            <div>
              <h2 id="branch-admin-modal-title" className="text-base font-bold text-slate-900">
                {isEdit ? 'Edit Branch Admin' : 'Create Branch Admin'}
              </h2>
              <p className="text-xs text-slate-500">
                Role is locked to BRANCH_ADMIN · Institution: JECRC Foundation
              </p>
            </div>
          </div>

          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700 disabled:opacity-50"
          >
            <X className="h-4 w-4" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="space-y-4 px-6 py-5">
          {(apiError || formError) && (
            <div
              role="alert"
              className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-700"
            >
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
              <span>{apiError || formError}</span>
            </div>
          )}

          <div>
            <label htmlFor="ba-full-name" className="block text-xs font-semibold text-slate-700">
              Full Name <span className="text-red-500">*</span>
            </label>
            <input
              id="ba-full-name"
              type="text"
              value={form.fullName}
              onChange={(e) => handleChange('fullName', e.target.value)}
              placeholder="e.g. Dr. Meera Nair"
              className={`mt-1 w-full rounded-lg border px-3 py-2 text-sm text-slate-900 focus:outline-none ${
                err('fullName')
                  ? 'border-red-400 focus:border-red-600'
                  : 'border-slate-300 focus:border-blue-600'
              }`}
            />
            {err('fullName') && <p className="mt-1 text-xs text-red-600">{err('fullName')}</p>}
          </div>

          <div>
            <label htmlFor="ba-email" className="block text-xs font-semibold text-slate-700">
              Email Address <span className="text-red-500">*</span>
            </label>
            <input
              id="ba-email"
              type="email"
              value={form.email}
              onChange={(e) => handleChange('email', e.target.value)}
              placeholder="name@jecrc.ac.in"
              className={`mt-1 w-full rounded-lg border px-3 py-2 text-sm text-slate-900 focus:outline-none ${
                err('email')
                  ? 'border-red-400 focus:border-red-600'
                  : 'border-slate-300 focus:border-blue-600'
              }`}
            />
            {err('email') && <p className="mt-1 text-xs text-red-600">{err('email')}</p>}
          </div>

          <div>
            <label htmlFor="ba-branch" className="block text-xs font-semibold text-slate-700">
              Assigned Department Branch <span className="text-red-500">*</span>
            </label>
            <select
              id="ba-branch"
              value={form.branch}
              onChange={(e) => handleChange('branch', e.target.value)}
              className={`mt-1 w-full rounded-lg border bg-white px-3 py-2 text-sm text-slate-900 focus:outline-none ${
                err('branch')
                  ? 'border-red-400 focus:border-red-600'
                  : 'border-slate-300 focus:border-blue-600'
              }`}
            >
              {FOUNDATION_BRANCH_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
            {err('branch') && <p className="mt-1 text-xs text-red-600">{err('branch')}</p>}
          </div>

          <div>
            <label htmlFor="ba-password" className="block text-xs font-semibold text-slate-700">
              {isEdit ? 'New Password (optional)' : 'Initial Password'}{' '}
              {!isEdit && <span className="text-red-500">*</span>}
            </label>
            <div className="relative mt-1">
              <input
                id="ba-password"
                type={showPassword ? 'text' : 'password'}
                value={form.password}
                onChange={(e) => handleChange('password', e.target.value)}
                autoComplete="new-password"
                placeholder={isEdit ? 'Leave blank to keep existing password' : 'Minimum 8 characters'}
                className={`w-full rounded-lg border py-2 pr-10 pl-3 text-sm text-slate-900 focus:outline-none ${
                  err('password')
                    ? 'border-red-400 focus:border-red-600'
                    : 'border-slate-300 focus:border-blue-600'
                }`}
              />
              <button
                type="button"
                onClick={() => setShowPassword((prev) => !prev)}
                aria-label={showPassword ? 'Hide password' : 'Show password'}
                className="absolute inset-y-0 right-0 flex items-center px-3 text-slate-500 hover:text-slate-800"
              >
                {showPassword ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
              </button>
            </div>
            {err('password') && <p className="mt-1 text-xs text-red-600">{err('password')}</p>}
          </div>

          {isEdit && (
            <p className="rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-xs text-amber-800">
              Changing this administrator&apos;s email, password, or assigned branch will automatically
              revoke their existing refresh tokens.
            </p>
          )}

          <div className="flex items-center justify-end gap-2.5 border-t border-slate-100 pt-4">
            <button
              type="button"
              disabled={submitting}
              onClick={onClose}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:bg-blue-400"
            >
              {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              {isEdit ? 'Save Changes' : 'Create Branch Admin'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
