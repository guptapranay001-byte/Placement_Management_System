import { useState } from 'react';
import {
  Building2,
  CheckCircle2,
  Clock,
  Info,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import { StatusBadge } from '../../components/common/StatusBadge';
import { formatDateTime } from '../placement/driveFormatters';

const VERIFICATION_ICON = {
  VERIFIED: CheckCircle2,
  PENDING: Clock,
  REJECTED: ShieldAlert,
};

export function CompanyStatusBanner({
  isNewProfile,
  profileMeta,
  fallbackUser,
  logoUrl,
  companyName,
}) {
  const [logoError, setLogoError] = useState(false);

  const status = profileMeta?.verificationStatus || 'PENDING';
  const StatusIcon = VERIFICATION_ICON[status] || Clock;

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-start gap-4">
          {logoUrl && !logoError ? (
            <img
              src={logoUrl}
              alt={`${companyName || 'Company'} logo`}
              onError={() => setLogoError(true)}
              className="h-14 w-14 shrink-0 rounded-xl border border-slate-200 bg-white object-contain p-1.5"
            />
          ) : (
            <div className="flex h-14 w-14 shrink-0 items-center justify-center rounded-xl border border-blue-200 bg-blue-50 text-blue-700">
              <Building2 className="h-7 w-7" />
            </div>
          )}

          <div>
            <div className="flex flex-wrap items-center gap-2.5">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {isNewProfile
                  ? 'Create Company Profile'
                  : companyName || 'Company Profile'}
              </h1>
              {!isNewProfile && <StatusBadge status={status} icon={StatusIcon} />}
            </div>

            <p className="mt-1 text-sm text-slate-600">
              {profileMeta?.accountFullName || fallbackUser?.fullName || 'Recruiter Account'}
              {profileMeta?.accountEmail || fallbackUser?.email
                ? ` (${profileMeta?.accountEmail || fallbackUser?.email})`
                : ''}
            </p>

            {!isNewProfile && profileMeta?.verifiedAt && status === 'VERIFIED' && (
              <p className="mt-1 text-xs text-slate-500">
                Verified on {formatDateTime(profileMeta.verifiedAt)}
              </p>
            )}
          </div>
        </div>

        {!isNewProfile && profileMeta?.updatedAt && (
          <div className="text-xs text-slate-500 sm:text-right">
            <p className="font-medium text-slate-700">Profile Last Updated</p>
            <p className="mt-0.5">{formatDateTime(profileMeta.updatedAt)}</p>
          </div>
        )}
      </div>

      {!isNewProfile && profileMeta?.verificationRemarks && (
        <div
          className={`mt-4 flex items-start gap-2.5 rounded-lg border px-4 py-3 text-xs ${
            status === 'REJECTED'
              ? 'border-red-200 bg-red-50 text-red-800'
              : status === 'VERIFIED'
              ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
              : 'border-amber-200 bg-amber-50 text-amber-900'
          }`}
        >
          <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0" />
          <div>
            <span className="font-semibold">Admin Verification Remarks: </span>
            <span>{profileMeta.verificationRemarks}</span>
          </div>
        </div>
      )}

      {!isNewProfile && status === 'VERIFIED' && (
        <div className="mt-4 flex items-start gap-2 rounded-lg border border-blue-200 bg-blue-50/70 px-4 py-3 text-xs text-blue-900">
          <Info className="mt-0.5 h-4 w-4 shrink-0 text-blue-700" />
          <span>
            Updating protected company identity fields (Company Name, Industry, Website, or Contact Email) automatically resets verification status to Pending for re-verification. Updating recruiter contact details separately preserves your Verified status.
          </span>
        </div>
      )}
    </section>
  );
}
