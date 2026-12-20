import { useEffect, useState } from 'react';
import { Award, AlertTriangle, Loader2, X } from 'lucide-react';
import { EMPLOYMENT_TYPE_OPTIONS } from '../placement/driveFormatters';
import {
  buildOfferPayload,
  createEmptyOfferForm,
  mapOfferToForm,
  validateOfferForm,
} from './offerUtils';

export function OfferFormModal({
  open,
  mode = 'create',
  initialOffer = null,
  defaultApplicationId = '',
  selectedApplications = [],
  submitting = false,
  apiError = '',
  apiFieldErrors = {},
  onClose,
  onSubmit,
}) {
  const isEdit = mode === 'edit';

  const resolveDefaultApp = () =>
    selectedApplications.find(
      (app) => String(app.id) === String(defaultApplicationId)
    ) || null;

  const [form, setForm] = useState(() =>
    isEdit && initialOffer
      ? mapOfferToForm(initialOffer)
      : createEmptyOfferForm(resolveDefaultApp())
  );
  const [clientErrors, setClientErrors] = useState({});
  const [formError, setFormError] = useState('');

  useEffect(() => {
    if (!open) return;
    if (isEdit && initialOffer) {
      setForm(mapOfferToForm(initialOffer));
    } else {
      const matched = selectedApplications.find(
        (app) => String(app.id) === String(defaultApplicationId)
      );
      setForm(
        createEmptyOfferForm(
          matched ||
            (defaultApplicationId ? { id: defaultApplicationId, jobTitle: '' } : null)
        )
      );
    }
    setClientErrors({});
    setFormError('');
  }, [open, isEdit, initialOffer, defaultApplicationId, selectedApplications]);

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
  const err = (field) => mergedErrors[field];

  const handleFieldChange = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    setClientErrors((prev) => {
      if (!prev[field]) return prev;
      const next = { ...prev };
      delete next[field];
      return next;
    });
  };

  const handleSelectApplication = (appId) => {
    const app = selectedApplications.find((item) => String(item.id) === String(appId));
    setForm((prev) => ({
      ...prev,
      applicationId: appId,
      jobTitle: prev.jobTitle.trim() ? prev.jobTitle : app?.jobTitle || '',
    }));
    setClientErrors((prev) => {
      if (!prev.applicationId) return prev;
      const next = { ...prev };
      delete next.applicationId;
      return next;
    });
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');
    const errors = validateOfferForm(form, isEdit);
    if (Object.keys(errors).length > 0) {
      setClientErrors(errors);
      setFormError('Please correct the highlighted offer fields.');
      return;
    }

    await onSubmit?.(buildOfferPayload(form, isEdit), initialOffer?.id);
  };

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="offer-form-title"
      onClick={() => {
        if (!submitting) onClose?.();
      }}
    >
      <div
        className="flex max-h-[92vh] w-full max-w-3xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <Award className="h-5 w-5 text-blue-700" />
            <div>
              <h2 id="offer-form-title" className="text-base font-bold text-slate-900">
                {isEdit ? 'Edit Draft Offer' : 'Create Draft Placement Offer'}
              </h2>
              <p className="text-xs text-slate-500">
                {isEdit && initialOffer
                  ? `${initialOffer.studentName} · Offer #${initialOffer.id}`
                  : 'Create a draft offer for a SELECTED candidate, upload an offer letter, and release when ready.'}
              </p>
            </div>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Close offer form"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 space-y-4 overflow-y-auto px-6 py-5" noValidate>
          {(apiError || formError) && (
            <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
              <span>{apiError || formError}</span>
            </div>
          )}

          {!isEdit && (
            <div>
              <label className="block text-xs font-medium text-slate-700">
                Selected Application <span className="text-red-500">*</span>
              </label>
              <select
                value={form.applicationId}
                onChange={(e) => handleSelectApplication(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">Select a SELECTED candidate...</option>
                {selectedApplications.map((app) => (
                  <option key={app.id} value={app.id}>
                    {app.studentName} — {app.jobTitle} [App #{app.id}]
                  </option>
                ))}
              </select>
              {selectedApplications.length === 0 && (
                <p className="mt-1 text-xs text-amber-700">
                  No applications currently have SELECTED status. Mark an applicant SELECTED under Applicants first.
                </p>
              )}
              {err('applicationId') && (
                <p className="mt-1 text-xs text-red-600">{err('applicationId')}</p>
              )}
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div className="sm:col-span-2">
              <label className="block text-xs font-medium text-slate-700">
                Job Title <span className="text-red-500">*</span>
              </label>
              <input
                type="text"
                placeholder="e.g. Software Engineer"
                value={form.jobTitle}
                onChange={(e) => handleFieldChange('jobTitle', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('jobTitle') && (
                <p className="mt-1 text-xs text-red-600">{err('jobTitle')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Employment Type <span className="text-red-500">*</span>
              </label>
              <select
                value={form.employmentType}
                onChange={(e) => handleFieldChange('employmentType', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {EMPLOYMENT_TYPE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
              {err('employmentType') && (
                <p className="mt-1 text-xs text-red-600">{err('employmentType')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Work Location <span className="text-red-500">*</span>
              </label>
              <input
                type="text"
                placeholder="e.g. Bengaluru"
                value={form.workLocation}
                onChange={(e) => handleFieldChange('workLocation', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('workLocation') && (
                <p className="mt-1 text-xs text-red-600">{err('workLocation')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                CTC (LPA) <span className="text-red-500">*</span>
              </label>
              <input
                type="number"
                step="0.01"
                min="0.01"
                placeholder="e.g. 12.5"
                value={form.ctcLpa}
                onChange={(e) => handleFieldChange('ctcLpa', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('ctcLpa') && (
                <p className="mt-1 text-xs text-red-600">{err('ctcLpa')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Base Salary (INR)
              </label>
              <input
                type="number"
                step="0.01"
                min="0"
                placeholder="Optional"
                value={form.baseSalary}
                onChange={(e) => handleFieldChange('baseSalary', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('baseSalary') && (
                <p className="mt-1 text-xs text-red-600">{err('baseSalary')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Joining Bonus (INR)
              </label>
              <input
                type="number"
                step="0.01"
                min="0"
                placeholder="Optional"
                value={form.joiningBonus}
                onChange={(e) => handleFieldChange('joiningBonus', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('joiningBonus') && (
                <p className="mt-1 text-xs text-red-600">{err('joiningBonus')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Performance Bonus (INR)
              </label>
              <input
                type="number"
                step="0.01"
                min="0"
                placeholder="Optional"
                value={form.performanceBonus}
                onChange={(e) => handleFieldChange('performanceBonus', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('performanceBonus') && (
                <p className="mt-1 text-xs text-red-600">{err('performanceBonus')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Expected Joining Date <span className="text-red-500">*</span>
              </label>
              <input
                type="date"
                value={form.expectedJoiningDate}
                onChange={(e) => handleFieldChange('expectedJoiningDate', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('expectedJoiningDate') && (
                <p className="mt-1 text-xs text-red-600">{err('expectedJoiningDate')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Offer Expiry Deadline <span className="text-red-500">*</span>
              </label>
              <input
                type="datetime-local"
                value={form.offerExpiryDate}
                onChange={(e) => handleFieldChange('offerExpiryDate', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('offerExpiryDate') && (
                <p className="mt-1 text-xs text-red-600">{err('offerExpiryDate')}</p>
              )}
            </div>

            <div className="sm:col-span-2">
              <label className="block text-xs font-medium text-slate-700">
                Planned Release Date (Optional for Draft)
              </label>
              <input
                type="datetime-local"
                value={form.offerReleaseDate}
                onChange={(e) => handleFieldChange('offerReleaseDate', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('offerReleaseDate') && (
                <p className="mt-1 text-xs text-red-600">{err('offerReleaseDate')}</p>
              )}
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">
              Other Compensation Details
            </label>
            <textarea
              rows={2}
              placeholder="ESOPs, relocation allowance, medical insurance, etc."
              value={form.otherCompensationDetails}
              onChange={(e) =>
                handleFieldChange('otherCompensationDetails', e.target.value)
              }
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            />
            {err('otherCompensationDetails') && (
              <p className="mt-1 text-xs text-red-600">
                {err('otherCompensationDetails')}
              </p>
            )}
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">
              Recruiter Remarks
            </label>
            <textarea
              rows={2}
              placeholder="Notes regarding compensation or onboarding..."
              value={form.recruiterRemarks}
              onChange={(e) => handleFieldChange('recruiterRemarks', e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            />
            {err('recruiterRemarks') && (
              <p className="mt-1 text-xs text-red-600">{err('recruiterRemarks')}</p>
            )}
          </div>

          <div className="flex items-center justify-end gap-2.5 border-t border-slate-200 pt-4">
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
              disabled={submitting}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              {isEdit ? 'Save Draft Changes' : 'Create Draft Offer'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
