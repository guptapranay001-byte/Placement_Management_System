import { useEffect, useState } from 'react';
import {
  Building2,
  UserCheck,
  ShieldCheck,
  Globe,
  AlertTriangle,
  Edit3,
  Trash2,
  Power,
  X,
} from 'lucide-react';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import { formatDateTime } from '../placement/driveFormatters';
import { formatCompanySize } from '../company/companyFormUtils';
import { getSafeExternalUrl } from '../../utils/urlUtils';
import {
  VERIFICATION_STATUS_OPTIONS,
  validateVerificationForm,
} from './adminUtils';

export function CompanyDetailsModal({
  open,
  loading,
  error,
  company,
  busyAction = '',
  verificationError = '',
  onClose,
  onRetry,
  onEditCompany,
  onUpdateVerification,
  onUpdateAccountStatus,
  onRequestDelete,
}) {
  const [verificationStatus, setVerificationStatus] = useState('VERIFIED');
  const [verificationRemarks, setVerificationRemarks] = useState('');
  const [localError, setLocalError] = useState('');
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [accountConfirmOpen, setAccountConfirmOpen] = useState(false);

  useEffect(() => {
    if (company) {
      setVerificationStatus(company.verificationStatus || 'PENDING');
      setVerificationRemarks(company.verificationRemarks || '');
      setLocalError('');
      setConfirmOpen(false);
      setAccountConfirmOpen(false);
    }
  }, [company]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !confirmOpen && !accountConfirmOpen && !busyAction) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, confirmOpen, accountConfirmOpen, busyAction, onClose]);

  if (!open) return null;

  const handleSubmitVerification = (e) => {
    e.preventDefault();
    setLocalError('');
    const err = validateVerificationForm(verificationStatus, verificationRemarks);
    if (err) {
      setLocalError(err);
      return;
    }
    setConfirmOpen(true);
  };

  const handleConfirmVerification = async () => {
    if (!company) return;
    await onUpdateVerification?.(company.id, {
      verificationStatus,
      verificationRemarks: verificationRemarks.trim()
        ? verificationRemarks.trim()
        : null,
    });
    setConfirmOpen(false);
  };

  return (
    <>
      <div
        className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
        role="dialog"
        aria-modal="true"
        aria-labelledby="admin-company-detail-title"
        onClick={() => {
          if (!busyAction) onClose?.();
        }}
      >
        <div
          className="flex max-h-[92vh] w-full max-w-4xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
            <div className="min-w-0">
              <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
                Company Profile & Approval
              </p>
              <h2
                id="admin-company-detail-title"
                className="mt-0.5 truncate text-lg font-bold text-slate-900"
              >
                {company ? company.companyName : 'Loading company profile...'}
              </h2>
              {company && (
                <p className="mt-0.5 text-xs text-slate-600">
                  {company.industry} · Account: {company.accountFullName} ({company.accountEmail})
                </p>
              )}
            </div>
            <div className="flex flex-wrap items-center gap-2">
              {company && (
                <span
                  className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ${
                    company.accountEnabled !== false
                      ? 'bg-emerald-50 text-emerald-700'
                      : 'bg-rose-50 text-rose-700'
                  }`}
                >
                  {company.accountEnabled !== false ? 'Active' : 'Disabled'}
                </span>
              )}
              {company?.verificationStatus && (
                <StatusBadge status={company.verificationStatus} />
              )}
              <button
                type="button"
                disabled={Boolean(busyAction)}
                onClick={onClose}
                aria-label="Close company details"
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
          </div>

          <div className="flex-1 space-y-5 overflow-y-auto px-6 py-5">
            {loading ? (
              <div className="animate-pulse space-y-4">
                <div className="h-24 rounded-lg bg-slate-100" />
                <div className="h-32 rounded-lg bg-slate-100" />
              </div>
            ) : error ? (
              <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
                <div className="flex items-start gap-2">
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                  <div>
                    <p className="font-semibold">Unable to Load Company Details</p>
                    <p className="mt-1">{error}</p>
                    <button
                      type="button"
                      onClick={onRetry}
                      className="mt-3 rounded-lg bg-red-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
                    >
                      Retry
                    </button>
                  </div>
                </div>
              </div>
            ) : company ? (
              <>
                {company.verificationRemarks && (
                  <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 text-xs text-slate-700">
                    <strong className="font-semibold text-slate-900">
                      Current Verification Remarks:{' '}
                    </strong>
                    {company.verificationRemarks}
                  </div>
                )}

                <section className="rounded-xl border border-slate-200 p-4">
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <Building2 className="h-3.5 w-3.5 text-blue-700" />
                    Organization Overview
                  </h3>
                  <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-3">
                    <InfoField label="Location" value={company.location} />
                    <InfoField
                      label="Company Size"
                      value={formatCompanySize(company.companySize)}
                    />
                    <InfoField label="Contact Email" value={company.contactEmail} />
                    <InfoField label="Contact Number" value={company.contactNumber} />
                    <div>
                      <dt className="text-xs text-slate-500">Website</dt>
                      <dd className="mt-0.5 font-medium text-slate-900">
                        {(() => {
                          const safeWebsiteUrl = getSafeExternalUrl(company.website);
                          if (!safeWebsiteUrl) {
                            return company.website ? 'Invalid website URL' : 'N/A';
                          }
                          return (
                            <a
                              href={safeWebsiteUrl}
                              target="_blank"
                              rel="noopener noreferrer"
                              className="inline-flex items-center gap-1 break-all text-blue-700 hover:underline"
                            >
                              <Globe className="h-3.5 w-3.5 shrink-0" />
                              {safeWebsiteUrl}
                            </a>
                          );
                        })()}
                      </dd>
                    </div>
                    <InfoField
                      label="Verified At"
                      value={company.verifiedAt ? formatDateTime(company.verifiedAt) : 'Not verified'}
                    />
                  </dl>
                  {company.description && (
                    <p className="mt-3 border-t border-slate-100 pt-3 text-xs leading-relaxed text-slate-700">
                      {company.description}
                    </p>
                  )}
                </section>

                <section className="rounded-xl border border-slate-200 p-4">
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <UserCheck className="h-3.5 w-3.5 text-blue-700" />
                    Primary Recruiter Contact
                  </h3>
                  <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-3">
                    <InfoField label="Name" value={company.recruiterInfo?.name} />
                    <InfoField label="Designation" value={company.recruiterInfo?.designation} />
                    <InfoField label="Email" value={company.recruiterInfo?.email} />
                    <InfoField label="Phone" value={company.recruiterInfo?.phone} />
                    <InfoField label="LinkedIn" value={company.recruiterInfo?.linkedinUrl} />
                  </dl>
                </section>

                <form
                  onSubmit={handleSubmitVerification}
                  className="space-y-3 rounded-xl border border-slate-200 p-4"
                >
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <ShieldCheck className="h-3.5 w-3.5 text-blue-700" />
                    Approve / Reject Company Verification
                  </h3>

                  {(verificationError || localError) && (
                    <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
                      <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                      <span>{verificationError || localError}</span>
                    </div>
                  )}

                  <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                    <div>
                      <label className="block text-xs font-medium text-slate-700">
                        Verification Decision
                      </label>
                      <select
                        value={verificationStatus}
                        onChange={(e) => {
                          setVerificationStatus(e.target.value);
                          setLocalError('');
                        }}
                        className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                      >
                        {VERIFICATION_STATUS_OPTIONS.filter((o) => o.value).map((opt) => (
                          <option key={opt.value} value={opt.value}>
                            {opt.label}
                          </option>
                        ))}
                      </select>
                    </div>
                    <div>
                      <label className="block text-xs font-medium text-slate-700">
                        Verification Remarks{' '}
                        {verificationStatus === 'REJECTED' && (
                          <span className="text-red-500">* (Required on rejection)</span>
                        )}
                      </label>
                      <textarea
                        rows={2}
                        placeholder="Add verification notes for the company..."
                        value={verificationRemarks}
                        onChange={(e) => {
                          setVerificationRemarks(e.target.value);
                          setLocalError('');
                        }}
                        className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
                      />
                    </div>
                  </div>

                  <div className="flex justify-end">
                    <button
                      type="submit"
                      disabled={Boolean(busyAction)}
                      className="rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
                    >
                      Save Verification Decision
                    </button>
                  </div>
                </form>
              </>
            ) : null}
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-slate-50 px-6 py-4">
            <div className="flex flex-wrap items-center gap-2">
              {company && (
                <>
                  <button
                    type="button"
                    disabled={Boolean(busyAction)}
                    onClick={() => onEditCompany?.(company)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                  >
                    <Edit3 className="h-3.5 w-3.5" />
                    Edit Company
                  </button>
                  <button
                    type="button"
                    disabled={Boolean(busyAction)}
                    onClick={() => setAccountConfirmOpen(true)}
                    className={`inline-flex items-center gap-1.5 rounded-lg border bg-white px-3.5 py-2 text-xs font-semibold ${
                      company.accountEnabled !== false
                        ? 'border-amber-300 text-amber-800 hover:bg-amber-50'
                        : 'border-emerald-300 text-emerald-700 hover:bg-emerald-50'
                    }`}
                  >
                    <Power className="h-3.5 w-3.5" />
                    {company.accountEnabled !== false ? 'Deactivate Account' : 'Activate Account'}
                  </button>
                  <button
                    type="button"
                    disabled={Boolean(busyAction)}
                    onClick={() => onRequestDelete?.(company)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Delete Company
                  </button>
                </>
              )}
            </div>
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-slate-800"
            >
              Close
            </button>
          </div>
        </div>
      </div>

      <ConfirmDialog
        open={confirmOpen}
        title="Confirm Company Verification Decision"
        description={`Set ${company?.companyName}'s verification status to ${verificationStatus}?`}
        confirmLabel={`Confirm ${verificationStatus}`}
        variant={verificationStatus === 'REJECTED' ? 'danger' : 'primary'}
        confirmLoading={busyAction === 'verification'}
        onConfirm={handleConfirmVerification}
        onCancel={() => {
          if (busyAction !== 'verification') setConfirmOpen(false);
        }}
      />

      <ConfirmDialog
        open={accountConfirmOpen}
        title={
          company?.accountEnabled !== false
            ? 'Deactivate Company Account'
            : 'Activate Company Account'
        }
        description={
          company?.accountEnabled !== false
            ? `Disable login access for ${company?.companyName} (${company?.accountEmail}) and revoke active refresh tokens? Existing company and drive records will be preserved.`
            : `Re-enable login access for ${company?.companyName} (${company?.accountEmail})?`
        }
        confirmLabel={company?.accountEnabled !== false ? 'Deactivate' : 'Activate'}
        variant={company?.accountEnabled !== false ? 'danger' : 'primary'}
        confirmLoading={busyAction === 'accountStatus'}
        onConfirm={async () => {
          if (!company) return;
          await onUpdateAccountStatus?.(company.id, company.accountEnabled === false);
          setAccountConfirmOpen(false);
        }}
        onCancel={() => {
          if (busyAction !== 'accountStatus') setAccountConfirmOpen(false);
        }}
      />
    </>
  );
}

function InfoField({ label, value }) {
  return (
    <div>
      <dt className="text-xs text-slate-500">{label}</dt>
      <dd className="mt-0.5 break-words font-medium text-slate-900">
        {value !== null && value !== undefined && value !== '' ? value : 'N/A'}
      </dd>
    </div>
  );
}
