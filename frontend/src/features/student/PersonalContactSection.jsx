import { User, Phone } from 'lucide-react';
import { GENDER_OPTIONS, inputClassName } from './profileFormUtils';

export function PersonalContactSection({ data, onChange, fieldErrors }) {
  const err = (field) => fieldErrors[`personalInfo.${field}`];

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <div className="mb-5 flex items-center gap-2 border-b border-slate-100 pb-3">
        <User className="h-5 w-5 text-blue-700" />
        <div>
          <h2 className="text-base font-semibold text-slate-900">
            Personal & Contact Information
          </h2>
          <p className="text-xs text-slate-500">
            Phone numbers, address, date of birth, and public developer profiles.
          </p>
        </div>
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <div>
          <label className="block text-sm font-medium text-slate-700">Phone Number</label>
          <div className="relative">
            <input
              type="text"
              placeholder="+91 9876543210"
              value={data.phone}
              onChange={(e) => onChange('phone', e.target.value)}
              className={inputClassName(err('phone'))}
            />
          </div>
          {err('phone') && <p className="mt-1 text-xs text-red-600">{err('phone')}</p>}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">Alternate Phone</label>
          <input
            type="text"
            placeholder="Optional secondary number"
            value={data.alternatePhone}
            onChange={(e) => onChange('alternatePhone', e.target.value)}
            className={inputClassName(err('alternatePhone'))}
          />
          {err('alternatePhone') && (
            <p className="mt-1 text-xs text-red-600">{err('alternatePhone')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">Date of Birth</label>
          <input
            type="date"
            value={data.dateOfBirth}
            onChange={(e) => onChange('dateOfBirth', e.target.value)}
            className={inputClassName(err('dateOfBirth'))}
          />
          {err('dateOfBirth') && (
            <p className="mt-1 text-xs text-red-600">{err('dateOfBirth')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">Gender</label>
          <select
            value={data.gender}
            onChange={(e) => onChange('gender', e.target.value)}
            className={inputClassName(err('gender'))}
          >
            <option value="">Select gender</option>
            {GENDER_OPTIONS.map((opt) => (
              <option key={opt.value} value={opt.value}>
                {opt.label}
              </option>
            ))}
          </select>
          {err('gender') && <p className="mt-1 text-xs text-red-600">{err('gender')}</p>}
        </div>

        <div className="sm:col-span-2">
          <label className="block text-sm font-medium text-slate-700">Address</label>
          <input
            type="text"
            placeholder="Street / Hostel / Locality"
            value={data.address}
            onChange={(e) => onChange('address', e.target.value)}
            className={inputClassName(err('address'))}
          />
          {err('address') && <p className="mt-1 text-xs text-red-600">{err('address')}</p>}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">City</label>
          <input
            type="text"
            value={data.city}
            onChange={(e) => onChange('city', e.target.value)}
            className={inputClassName(err('city'))}
          />
          {err('city') && <p className="mt-1 text-xs text-red-600">{err('city')}</p>}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">State</label>
          <input
            type="text"
            value={data.state}
            onChange={(e) => onChange('state', e.target.value)}
            className={inputClassName(err('state'))}
          />
          {err('state') && <p className="mt-1 text-xs text-red-600">{err('state')}</p>}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">Pincode</label>
          <input
            type="text"
            placeholder="302022"
            value={data.pincode}
            onChange={(e) => onChange('pincode', e.target.value)}
            className={inputClassName(err('pincode'))}
          />
          {err('pincode') && <p className="mt-1 text-xs text-red-600">{err('pincode')}</p>}
        </div>
      </div>

      <div className="mt-5 border-t border-slate-100 pt-4">
        <div className="mb-3 flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-slate-500">
          <Phone className="h-3.5 w-3.5" />
          Profile Links & Summary
        </div>
        <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
          <div>
            <label className="block text-sm font-medium text-slate-700">LinkedIn URL</label>
            <input
              type="url"
              placeholder="https://linkedin.com/in/..."
              value={data.linkedinUrl}
              onChange={(e) => onChange('linkedinUrl', e.target.value)}
              className={inputClassName(err('linkedinUrl'))}
            />
            {err('linkedinUrl') && (
              <p className="mt-1 text-xs text-red-600">{err('linkedinUrl')}</p>
            )}
          </div>

          <div>
            <label className="block text-sm font-medium text-slate-700">GitHub URL</label>
            <input
              type="url"
              placeholder="https://github.com/..."
              value={data.githubUrl}
              onChange={(e) => onChange('githubUrl', e.target.value)}
              className={inputClassName(err('githubUrl'))}
            />
            {err('githubUrl') && (
              <p className="mt-1 text-xs text-red-600">{err('githubUrl')}</p>
            )}
          </div>

          <div>
            <label className="block text-sm font-medium text-slate-700">Portfolio URL</label>
            <input
              type="url"
              placeholder="https://..."
              value={data.portfolioUrl}
              onChange={(e) => onChange('portfolioUrl', e.target.value)}
              className={inputClassName(err('portfolioUrl'))}
            />
            {err('portfolioUrl') && (
              <p className="mt-1 text-xs text-red-600">{err('portfolioUrl')}</p>
            )}
          </div>

          <div className="sm:col-span-3">
            <label className="block text-sm font-medium text-slate-700">Short Bio</label>
            <textarea
              rows={3}
              placeholder="Brief summary of career interests and strengths..."
              value={data.bio}
              onChange={(e) => onChange('bio', e.target.value)}
              className={inputClassName(err('bio'))}
            />
            {err('bio') && <p className="mt-1 text-xs text-red-600">{err('bio')}</p>}
          </div>
        </div>
      </div>
    </section>
  );
}
