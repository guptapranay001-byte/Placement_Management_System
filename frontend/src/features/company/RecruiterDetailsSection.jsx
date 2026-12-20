import { UserCheck, Loader2, Save } from 'lucide-react';
import { companyInputClassName } from './companyFormUtils';

export function RecruiterDetailsSection({
  recruiterInfo,
  fieldErrors,
  onChange,
  showIndependentSave = false,
  savingRecruiter = false,
  onSaveRecruiter,
}) {
  const err = (field) =>
    fieldErrors[`recruiterInfo.${field}`] || fieldErrors[field];

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <div className="mb-5 flex flex-col gap-3 border-b border-slate-100 pb-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-2">
          <UserCheck className="h-5 w-5 text-blue-700" />
          <div>
            <h2 className="text-base font-semibold text-slate-900">
              Primary Recruiter Information
            </h2>
            <p className="text-xs text-slate-500">
              Point of contact for Placement Cell coordination, interviews, and offer workflows.
            </p>
          </div>
        </div>

        {showIndependentSave && (
          <button
            type="button"
            disabled={savingRecruiter}
            onClick={onSaveRecruiter}
            className="inline-flex w-fit items-center gap-1.5 rounded-lg border border-blue-300 bg-blue-50 px-3.5 py-2 text-xs font-semibold text-blue-800 hover:bg-blue-100 disabled:opacity-60"
          >
            {savingRecruiter ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <Save className="h-3.5 w-3.5" />
            )}
            {savingRecruiter ? 'Saving Recruiter...' : 'Update Recruiter Only'}
          </button>
        )}
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <div>
          <label className="block text-sm font-medium text-slate-700">
            Recruiter Name <span className="text-red-500">*</span>
          </label>
          <input
            type="text"
            placeholder="e.g. Ananya Sharma"
            value={recruiterInfo.name}
            onChange={(e) => onChange('name', e.target.value)}
            className={companyInputClassName(err('name'))}
          />
          {err('name') && <p className="mt-1 text-xs text-red-600">{err('name')}</p>}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Designation
          </label>
          <input
            type="text"
            placeholder="e.g. University Relations Lead"
            value={recruiterInfo.designation}
            onChange={(e) => onChange('designation', e.target.value)}
            className={companyInputClassName(err('designation'))}
          />
          {err('designation') && (
            <p className="mt-1 text-xs text-red-600">{err('designation')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Recruiter Email <span className="text-red-500">*</span>
          </label>
          <input
            type="email"
            placeholder="recruiter@company.com"
            value={recruiterInfo.email}
            onChange={(e) => onChange('email', e.target.value)}
            className={companyInputClassName(err('email'))}
          />
          {err('email') && (
            <p className="mt-1 text-xs text-red-600">{err('email')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Recruiter Phone
          </label>
          <input
            type="text"
            placeholder="+91 9876543210"
            value={recruiterInfo.phone}
            onChange={(e) => onChange('phone', e.target.value)}
            className={companyInputClassName(err('phone'))}
          />
          {err('phone') && (
            <p className="mt-1 text-xs text-red-600">{err('phone')}</p>
          )}
        </div>

        <div className="sm:col-span-2">
          <label className="block text-sm font-medium text-slate-700">
            Recruiter LinkedIn URL
          </label>
          <input
            type="url"
            placeholder="https://www.linkedin.com/in/username"
            value={recruiterInfo.linkedinUrl}
            onChange={(e) => onChange('linkedinUrl', e.target.value)}
            className={companyInputClassName(err('linkedinUrl'))}
          />
          {err('linkedinUrl') && (
            <p className="mt-1 text-xs text-red-600">{err('linkedinUrl')}</p>
          )}
        </div>
      </div>
    </section>
  );
}
