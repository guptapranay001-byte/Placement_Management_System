import { Building2 } from 'lucide-react';
import {
  COMPANY_SIZE_OPTIONS,
  companyInputClassName,
} from './companyFormUtils';

export function CompanyDetailsSection({ form, fieldErrors, onChange }) {
  const err = (field) => fieldErrors[field];
  const descriptionLength = (form.description || '').length;

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <div className="mb-5 flex items-center gap-2 border-b border-slate-100 pb-3">
        <Building2 className="h-5 w-5 text-blue-700" />
        <div>
          <h2 className="text-base font-semibold text-slate-900">
            Organization Details
          </h2>
          <p className="text-xs text-slate-500">
            Company identity, location, official contact channels, and overview shown to the Placement Cell.
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <div>
          <label className="block text-sm font-medium text-slate-700">
            Company Name <span className="text-red-500">*</span>
          </label>
          <input
            type="text"
            placeholder="e.g. Acme Systems Pvt Ltd"
            value={form.companyName}
            onChange={(e) => onChange('companyName', e.target.value)}
            className={companyInputClassName(err('companyName'))}
          />
          {err('companyName') && (
            <p className="mt-1 text-xs text-red-600">{err('companyName')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Industry <span className="text-red-500">*</span>
          </label>
          <input
            type="text"
            placeholder="e.g. Enterprise Software"
            value={form.industry}
            onChange={(e) => onChange('industry', e.target.value)}
            className={companyInputClassName(err('industry'))}
          />
          {err('industry') && (
            <p className="mt-1 text-xs text-red-600">{err('industry')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Headquarters / Location <span className="text-red-500">*</span>
          </label>
          <input
            type="text"
            placeholder="e.g. Bengaluru, Karnataka"
            value={form.location}
            onChange={(e) => onChange('location', e.target.value)}
            className={companyInputClassName(err('location'))}
          />
          {err('location') && (
            <p className="mt-1 text-xs text-red-600">{err('location')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Company Size <span className="text-red-500">*</span>
          </label>
          <select
            value={form.companySize}
            onChange={(e) => onChange('companySize', e.target.value)}
            className={companyInputClassName(err('companySize'))}
          >
            <option value="">Select company size</option>
            {COMPANY_SIZE_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
          {err('companySize') && (
            <p className="mt-1 text-xs text-red-600">{err('companySize')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Official Contact Email <span className="text-red-500">*</span>
          </label>
          <input
            type="email"
            placeholder="campus-hiring@company.com"
            value={form.contactEmail}
            onChange={(e) => onChange('contactEmail', e.target.value)}
            className={companyInputClassName(err('contactEmail'))}
          />
          {err('contactEmail') && (
            <p className="mt-1 text-xs text-red-600">{err('contactEmail')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Contact Number
          </label>
          <input
            type="text"
            placeholder="+91 80 1234 5678"
            value={form.contactNumber}
            onChange={(e) => onChange('contactNumber', e.target.value)}
            className={companyInputClassName(err('contactNumber'))}
          />
          {err('contactNumber') && (
            <p className="mt-1 text-xs text-red-600">{err('contactNumber')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Website URL
          </label>
          <input
            type="url"
            placeholder="https://company.com"
            value={form.website}
            onChange={(e) => onChange('website', e.target.value)}
            className={companyInputClassName(err('website'))}
          />
          {err('website') && (
            <p className="mt-1 text-xs text-red-600">{err('website')}</p>
          )}
        </div>

        <div className="sm:col-span-2">
          <label className="block text-sm font-medium text-slate-700">
            Company Logo URL
          </label>
          <input
            type="url"
            placeholder="https://company.com/assets/logo.png"
            value={form.logoUrl}
            onChange={(e) => onChange('logoUrl', e.target.value)}
            className={companyInputClassName(err('logoUrl'))}
          />
          {err('logoUrl') && (
            <p className="mt-1 text-xs text-red-600">{err('logoUrl')}</p>
          )}
        </div>

        <div className="sm:col-span-2 lg:col-span-3">
          <div className="flex items-center justify-between">
            <label className="block text-sm font-medium text-slate-700">
              Company Description
            </label>
            <span className="text-xs text-slate-400">
              {descriptionLength} / 2000
            </span>
          </div>
          <textarea
            rows={4}
            placeholder="Summarize your organization, core products, work culture, and campus hiring focus..."
            value={form.description}
            onChange={(e) => onChange('description', e.target.value)}
            className={companyInputClassName(err('description'))}
          />
          {err('description') && (
            <p className="mt-1 text-xs text-red-600">{err('description')}</p>
          )}
        </div>
      </div>
    </section>
  );
}
