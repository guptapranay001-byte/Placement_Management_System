import { useEffect, useState } from 'react';
import { Briefcase, AlertTriangle, Loader2, X } from 'lucide-react';
import {
  EMPLOYMENT_TYPE_OPTIONS,
  WORK_MODE_OPTIONS,
} from '../placement/driveFormatters';
import {
  DRIVE_BRANCH_OPTIONS,
  CREATE_DRIVE_STATUS_OPTIONS,
  DRIVE_STATUS_OPTIONS,
  buildDrivePayload,
  clearEligibleBranches,
  createEmptyDriveForm,
  mapDriveResponseToForm,
  normalizeEligibleBranches,
  selectAllEligibleBranches,
  toggleEligibleBranch,
  validateDriveForm,
} from './driveUtils';

export function DriveFormModal({
  open,
  mode = 'create',
  initialDrive = null,
  verifiedCompanies = [],
  loadingInitial = false,
  submitting = false,
  apiError = '',
  apiFieldErrors = {},
  onClose,
  onSubmit,
}) {
  const isEdit = mode === 'edit';

  const [form, setForm] = useState(() => createEmptyDriveForm());
  const [clientErrors, setClientErrors] = useState({});
  const [dismissedApiFields, setDismissedApiFields] = useState({});
  const [formError, setFormError] = useState('');

  useEffect(() => {
    setDismissedApiFields({});
  }, [apiFieldErrors]);

  useEffect(() => {
    if (!open) return;
    if (isEdit && initialDrive) {
      setForm(mapDriveResponseToForm(initialDrive));
    } else {
      setForm(createEmptyDriveForm());
    }
    setClientErrors({});
    setDismissedApiFields({});
    setFormError('');
  }, [open, isEdit, initialDrive]);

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

  const err = (field) =>
    clientErrors[field] || (!dismissedApiFields[field] ? apiFieldErrors[field] : '');
  const selectedBranches = normalizeEligibleBranches(form.eligibleBranches);
  const allBranchesSelected = selectedBranches.length === DRIVE_BRANCH_OPTIONS.length;

  const statusOptions = isEdit
    ? DRIVE_STATUS_OPTIONS.filter((o) => o.value)
    : CREATE_DRIVE_STATUS_OPTIONS;

  const handleChange = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    setClientErrors((prev) => {
      if (!prev[field]) return prev;
      const next = { ...prev };
      delete next[field];
      return next;
    });
    setDismissedApiFields((prev) => {
      if (!apiFieldErrors[field] || prev[field]) return prev;
      return { ...prev, [field]: true };
    });
  };

  const handleToggleBranch = (branchCode) => {
    handleChange('eligibleBranches', toggleEligibleBranch(form.eligibleBranches, branchCode));
  };

  const handleSelectAllBranches = () => {
    handleChange('eligibleBranches', selectAllEligibleBranches());
  };

  const handleClearAllBranches = () => {
    handleChange('eligibleBranches', clearEligibleBranches());
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');
    const errors = validateDriveForm(form, isEdit);
    if (Object.keys(errors).length > 0) {
      setClientErrors(errors);
      setFormError('Please correct the highlighted placement drive fields.');
      return;
    }

    await onSubmit?.(buildDrivePayload(form), initialDrive?.id);
  };

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="drive-form-title"
      onClick={() => {
        if (!submitting) onClose?.();
      }}
    >
      <div
        className="flex max-h-[92vh] w-full max-w-4xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <Briefcase className="h-5 w-5 text-blue-700" />
            <div>
              <h2 id="drive-form-title" className="text-base font-bold text-slate-900">
                {isEdit ? 'Edit Placement Drive' : 'Create Placement Drive'}
              </h2>
              <p className="text-xs text-slate-500">
                {isEdit && initialDrive
                  ? `${initialDrive.jobTitle} — ${initialDrive.companyName}`
                  : 'Only verified partner companies can conduct placement drives.'}
              </p>
            </div>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Close drive form"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 space-y-4 overflow-y-auto px-6 py-5" noValidate>
          {loadingInitial ? (
            <div className="animate-pulse space-y-4">
              <div className="h-32 rounded-lg bg-slate-100" />
              <div className="h-44 rounded-lg bg-slate-100" />
            </div>
          ) : (
            <>
              {(apiError || formError) && (
                <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-4 py-3 text-xs text-red-800">
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                  <span>{apiError || formError}</span>
                </div>
              )}

              <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
                <div className="sm:col-span-2">
                  <label className="block text-xs font-medium text-slate-700">
                    Verified Company <span className="text-red-500">*</span>
                  </label>
                  <select
                    value={form.companyId}
                    onChange={(e) => handleChange('companyId', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  >
                    <option value="">Select verified partner company...</option>
                    {verifiedCompanies.map((co) => (
                      <option key={co.id} value={co.id}>
                        {co.companyName} ({co.location}) [ID #{co.id}]
                      </option>
                    ))}
                  </select>
                  {verifiedCompanies.length === 0 && (
                    <p className="mt-1 text-xs text-amber-700">
                      No VERIFIED companies found. Approve a company profile under Manage Companies first.
                    </p>
                  )}
                  {err('companyId') && (
                    <p className="mt-1 text-xs text-red-600">{err('companyId')}</p>
                  )}
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Drive Status
                  </label>
                  <select
                    value={form.status}
                    onChange={(e) => handleChange('status', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  >
                    {statusOptions.map((opt) => (
                      <option key={opt.value} value={opt.value}>
                        {opt.label}
                      </option>
                    ))}
                  </select>
                  {err('status') && (
                    <p className="mt-1 text-xs text-red-600">{err('status')}</p>
                  )}
                </div>

                <div className="sm:col-span-2">
                  <label className="block text-xs font-medium text-slate-700">
                    Job Title <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="text"
                    placeholder="e.g. Software Development Engineer"
                    value={form.jobTitle}
                    onChange={(e) => handleChange('jobTitle', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('jobTitle') && (
                    <p className="mt-1 text-xs text-red-600">{err('jobTitle')}</p>
                  )}
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Job Location <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="text"
                    placeholder="e.g. Bengaluru"
                    value={form.jobLocation}
                    onChange={(e) => handleChange('jobLocation', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('jobLocation') && (
                    <p className="mt-1 text-xs text-red-600">{err('jobLocation')}</p>
                  )}
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Work Mode <span className="text-red-500">*</span>
                  </label>
                  <select
                    value={form.workMode}
                    onChange={(e) => handleChange('workMode', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  >
                    {WORK_MODE_OPTIONS.map((opt) => (
                      <option key={opt.value} value={opt.value}>
                        {opt.label}
                      </option>
                    ))}
                  </select>
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Employment Type <span className="text-red-500">*</span>
                  </label>
                  <select
                    value={form.employmentType}
                    onChange={(e) => handleChange('employmentType', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  >
                    {EMPLOYMENT_TYPE_OPTIONS.map((opt) => (
                      <option key={opt.value} value={opt.value}>
                        {opt.label}
                      </option>
                    ))}
                  </select>
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Vacancies <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="number"
                    min={1}
                    max={10000}
                    value={form.vacancies}
                    onChange={(e) => handleChange('vacancies', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('vacancies') && (
                    <p className="mt-1 text-xs text-red-600">{err('vacancies')}</p>
                  )}
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    CTC (LPA)
                  </label>
                  <input
                    type="number"
                    step="0.01"
                    min="0"
                    max="500"
                    placeholder="e.g. 12.5"
                    value={form.ctcLpa}
                    onChange={(e) => handleChange('ctcLpa', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('ctcLpa') && (
                    <p className="mt-1 text-xs text-red-600">{err('ctcLpa')}</p>
                  )}
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Monthly Stipend (INR)
                  </label>
                  <input
                    type="number"
                    step="100"
                    min="0"
                    placeholder="e.g. 45000"
                    value={form.stipendMonthly}
                    onChange={(e) => handleChange('stipendMonthly', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('stipendMonthly') && (
                    <p className="mt-1 text-xs text-red-600">{err('stipendMonthly')}</p>
                  )}
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Salary Breakdown Notes
                  </label>
                  <input
                    type="text"
                    placeholder="e.g. Fixed + joining bonus"
                    value={form.salaryDetails}
                    onChange={(e) => handleChange('salaryDetails', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Min CGPA <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="number"
                    step="0.01"
                    min="0"
                    max="10"
                    value={form.minCgpa}
                    onChange={(e) => handleChange('minCgpa', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('minCgpa') && (
                    <p className="mt-1 text-xs text-red-600">{err('minCgpa')}</p>
                  )}
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Max Active Backlogs <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="number"
                    min={0}
                    max={50}
                    value={form.maxActiveBacklogs}
                    onChange={(e) => handleChange('maxActiveBacklogs', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('maxActiveBacklogs') && (
                    <p className="mt-1 text-xs text-red-600">{err('maxActiveBacklogs')}</p>
                  )}
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Eligible Batch Years <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="text"
                    placeholder="e.g. 2026, 2027"
                    value={form.eligibleGraduationYearsText}
                    onChange={(e) =>
                      handleChange('eligibleGraduationYearsText', e.target.value)
                    }
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('eligibleGraduationYears') && (
                    <p className="mt-1 text-xs text-red-600">
                      {err('eligibleGraduationYears')}
                    </p>
                  )}
                </div>

                <fieldset
                  aria-invalid={Boolean(err('eligibleBranches'))}
                  aria-describedby={
                    err('eligibleBranches') ? 'drive-eligible-branches-error' : undefined
                  }
                  className={`sm:col-span-3 rounded-xl border p-4 ${
                    err('eligibleBranches')
                      ? 'border-red-300 bg-red-50/30'
                      : 'border-slate-200 bg-slate-50/60'
                  }`}
                >
                  <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
                    <div>
                      <legend className="text-xs font-semibold text-slate-800">
                        Eligible Branches <span className="text-red-500">*</span>
                      </legend>
                      <p className="text-[11px] text-slate-500">
                        Select one or more official JECRC Foundation branches (CSE and CSAI are independent).
                      </p>
                    </div>

                    <div className="flex flex-wrap items-center gap-2">
                      <span
                        data-testid="selected-branches-count"
                        className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700"
                      >
                        {selectedBranches.length} of {DRIVE_BRANCH_OPTIONS.length} selected
                      </span>
                      <button
                        type="button"
                        disabled={submitting || allBranchesSelected}
                        onClick={handleSelectAllBranches}
                        className="rounded-lg border border-slate-300 bg-white px-2.5 py-1 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                      >
                        Select All
                      </button>
                      <button
                        type="button"
                        disabled={submitting || selectedBranches.length === 0}
                        onClick={handleClearAllBranches}
                        className="rounded-lg border border-slate-300 bg-white px-2.5 py-1 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-50"
                      >
                        Clear All
                      </button>
                    </div>
                  </div>

                  <div className="mt-3 grid grid-cols-1 gap-2 sm:grid-cols-2 lg:grid-cols-4">
                    {DRIVE_BRANCH_OPTIONS.map((branchOption) => {
                      const isChecked = selectedBranches.includes(branchOption.value);
                      const [, fullName] = branchOption.label.split(' — ');
                      const inputId = `drive-branch-${branchOption.value}`;

                      return (
                        <label
                          key={branchOption.value}
                          htmlFor={inputId}
                          className={`flex cursor-pointer items-start gap-2.5 rounded-lg border px-3 py-2 text-xs transition ${
                            isChecked
                              ? 'border-blue-600 bg-blue-50/70 text-blue-950'
                              : 'border-slate-200 bg-white text-slate-700 hover:border-slate-300'
                          } ${submitting ? 'cursor-not-allowed opacity-60' : ''}`}
                        >
                          <input
                            id={inputId}
                            type="checkbox"
                            name="eligibleBranches"
                            value={branchOption.value}
                            checked={isChecked}
                            disabled={submitting}
                            onChange={() => handleToggleBranch(branchOption.value)}
                            className="mt-0.5 h-4 w-4 shrink-0 rounded border-slate-300 text-blue-700 focus:ring-blue-600"
                          />
                          <span className="min-w-0">
                            <span className="block font-semibold text-slate-900">
                              {branchOption.value}
                            </span>
                            {fullName && (
                              <span className="block text-[11px] leading-snug text-slate-500">
                                {fullName}
                              </span>
                            )}
                          </span>
                        </label>
                      );
                    })}
                  </div>

                  <div className="mt-3 flex flex-wrap items-center gap-1.5 border-t border-slate-200/80 pt-2.5 text-xs">
                    <span className="font-medium text-slate-600">Selected:</span>
                    {selectedBranches.length === 0 ? (
                      <span className="text-slate-400">No branches selected</span>
                    ) : (
                      selectedBranches.map((code) => (
                        <span
                          key={code}
                          className="rounded-md border border-blue-200 bg-blue-50 px-2 py-0.5 text-[11px] font-semibold text-blue-800"
                        >
                          {code}
                        </span>
                      ))
                    )}
                  </div>

                  {err('eligibleBranches') && (
                    <p
                      id="drive-eligible-branches-error"
                      role="alert"
                      className="mt-2 text-xs text-red-600"
                    >
                      {err('eligibleBranches')}
                    </p>
                  )}
                </fieldset>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Required Skills (comma-separated)
                  </label>
                  <input
                    type="text"
                    placeholder="e.g. Java, SQL, Spring Boot"
                    value={form.requiredSkillsText}
                    onChange={(e) => handleChange('requiredSkillsText', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Application Opening Date <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="datetime-local"
                    value={form.applicationOpeningDate}
                    onChange={(e) => handleChange('applicationOpeningDate', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('applicationOpeningDate') && (
                    <p className="mt-1 text-xs text-red-600">
                      {err('applicationOpeningDate')}
                    </p>
                  )}
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-700">
                    Application Closing Date <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="datetime-local"
                    value={form.applicationClosingDate}
                    onChange={(e) => handleChange('applicationClosingDate', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  {err('applicationClosingDate') && (
                    <p className="mt-1 text-xs text-red-600">
                      {err('applicationClosingDate')}
                    </p>
                  )}
                </div>

                <div className="sm:col-span-3">
                  <label className="block text-xs font-medium text-slate-700">
                    Selection Process
                  </label>
                  <input
                    type="text"
                    placeholder="e.g. Online Test -> Tech -> HR"
                    value={form.selectionProcess}
                    onChange={(e) => handleChange('selectionProcess', e.target.value)}
                    className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Job Description <span className="text-red-500">*</span>
                </label>
                <textarea
                  rows={4}
                  placeholder="Describe role responsibilities, requirements, and perks (10-4000 characters)..."
                  value={form.jobDescription}
                  onChange={(e) => handleChange('jobDescription', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('jobDescription') && (
                  <p className="mt-1 text-xs text-red-600">{err('jobDescription')}</p>
                )}
              </div>
            </>
          )}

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
              disabled={submitting || loadingInitial}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              {isEdit ? 'Save Drive Changes' : 'Create Placement Drive'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
