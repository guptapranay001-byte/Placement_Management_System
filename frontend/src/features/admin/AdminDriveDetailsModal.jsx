import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Briefcase,
  Building2,
  GraduationCap,
  CalendarClock,
  ClipboardCheck,
  Users,
  AlertTriangle,
  Edit3,
  Trash2,
  X,
} from 'lucide-react';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  formatCompensation,
  formatDateTime,
  formatEnumLabel,
} from '../placement/driveFormatters';
import { DRIVE_STATUS_OPTIONS, isDriveEditable } from './driveUtils';

export function AdminDriveDetailsModal({
  open,
  loading,
  error,
  drive,
  canManage = false,
  busyAction = '',
  statusError = '',
  onClose,
  onRetry,
  onEditDrive,
  onUpdateStatus,
  onRequestDelete,
}) {
  const [targetStatus, setTargetStatus] = useState('OPEN');
  const [confirmStatusOpen, setConfirmStatusOpen] = useState(false);

  useEffect(() => {
    if (drive) {
      setTargetStatus(drive.status || 'DRAFT');
      setConfirmStatusOpen(false);
    }
  }, [drive]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !confirmStatusOpen && !busyAction) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, confirmStatusOpen, busyAction, onClose]);

  if (!open) return null;

  const editable = drive ? isDriveEditable(drive.status) : false;

  const handleStatusFormSubmit = (e) => {
    e.preventDefault();
    if (!drive || !editable || !canManage) return;
    setConfirmStatusOpen(true);
  };

  const handleConfirmedStatusUpdate = async () => {
    if (!drive || !canManage) return;
    await onUpdateStatus?.(drive.id, targetStatus);
    setConfirmStatusOpen(false);
  };

  return (
    <>
      <div
        className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
        role="dialog"
        aria-modal="true"
        aria-labelledby="admin-drive-details-title"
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
                Placement Drive Details
              </p>
              <h2
                id="admin-drive-details-title"
                className="mt-0.5 truncate text-lg font-bold text-slate-900"
              >
                {drive ? drive.jobTitle : 'Loading placement drive...'}
              </h2>
              {drive && (
                <p className="mt-0.5 flex items-center gap-1.5 text-xs text-slate-600">
                  <Building2 className="h-3.5 w-3.5 text-slate-400" />
                  <span>
                    {drive.companyName} ({drive.companyIndustry || 'Partner'}) · Drive #
                    {drive.id}
                  </span>
                </p>
              )}
            </div>
            <div className="flex items-center gap-2">
              {drive?.status && <StatusBadge status={drive.status} />}
              <button
                type="button"
                disabled={Boolean(busyAction)}
                onClick={onClose}
                aria-label="Close drive details"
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
                    <p className="font-semibold">Unable to Load Placement Drive</p>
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
            ) : drive ? (
              <>
                <section className="rounded-xl border border-slate-200 p-4">
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <Briefcase className="h-3.5 w-3.5 text-blue-700" />
                    Role & Compensation
                  </h3>
                  <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-3">
                    <InfoField label="Location" value={drive.jobLocation} />
                    <InfoField
                      label="Work Mode & Type"
                      value={`${formatEnumLabel(drive.workMode)} · ${formatEnumLabel(
                        drive.employmentType
                      )}`}
                    />
                    <InfoField label="Compensation" value={formatCompensation(drive)} />
                    <InfoField label="Vacancies" value={drive.vacancies} />
                    <InfoField
                      label="Salary Breakdown"
                      value={drive.salaryDetails || 'Standard structure'}
                    />
                    <InfoField
                      label="Selection Process"
                      value={drive.selectionProcess || 'Not specified'}
                    />
                  </dl>
                  <p className="mt-3 border-t border-slate-100 pt-3 text-xs leading-relaxed text-slate-700 whitespace-pre-line">
                    {drive.jobDescription}
                  </p>
                </section>

                <section className="rounded-xl border border-slate-200 p-4">
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <GraduationCap className="h-3.5 w-3.5 text-blue-700" />
                    Eligibility Criteria & Window
                  </h3>
                  <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-3">
                    <InfoField label="Minimum CGPA" value={drive.minCgpa} />
                    <InfoField label="Max Active Backlogs" value={drive.maxActiveBacklogs} />
                    <InfoField
                      label="Window Status"
                      value={drive.applicationWindowOpen ? 'Currently Accepting' : 'Outside Window'}
                    />
                    <InfoField
                      label="Eligible Branches"
                      value={(drive.eligibleBranches || []).join(', ')}
                    />
                    <InfoField
                      label="Graduation Years"
                      value={(drive.eligibleGraduationYears || []).join(', ')}
                    />
                    <InfoField
                      label="Required Skills"
                      value={
                        drive.requiredSkills?.length > 0
                          ? drive.requiredSkills.join(', ')
                          : 'None strictly specified'
                      }
                    />
                  </dl>
                  <div className="mt-3 flex flex-wrap items-center gap-4 border-t border-slate-100 pt-3 text-xs text-slate-600">
                    <span className="inline-flex items-center gap-1">
                      <CalendarClock className="h-3.5 w-3.5 text-slate-400" />
                      Opens: {formatDateTime(drive.applicationOpeningDate)}
                    </span>
                    <span>Closes: {formatDateTime(drive.applicationClosingDate)}</span>
                  </div>
                </section>

                {canManage && (
                  <section className="rounded-xl border border-slate-200 p-4">
                    <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                      Change Drive Status
                    </h3>
                    {statusError && (
                      <div className="mt-2.5 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2 text-xs text-red-800">
                        <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                        <span>{statusError}</span>
                      </div>
                    )}
                    {!editable ? (
                      <p className="mt-2 text-xs text-slate-600">
                        Drives in terminal status <strong>{formatEnumLabel(drive.status)}</strong> cannot be edited or reopened.
                      </p>
                    ) : (
                      <form
                        onSubmit={handleStatusFormSubmit}
                        className="mt-3 flex flex-wrap items-end gap-3"
                      >
                        <div>
                          <label className="block text-xs font-medium text-slate-700">
                            Target Drive Status
                          </label>
                          <select
                            value={targetStatus}
                            onChange={(e) => setTargetStatus(e.target.value)}
                            className="mt-1 rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                          >
                            {DRIVE_STATUS_OPTIONS.filter((o) => o.value).map((opt) => (
                              <option key={opt.value} value={opt.value}>
                                {opt.label}
                              </option>
                            ))}
                          </select>
                        </div>
                        <button
                          type="submit"
                          disabled={Boolean(busyAction)}
                          className="rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
                        >
                          Update Status
                        </button>
                      </form>
                    )}
                  </section>
                )}
              </>
            ) : null}
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-slate-50 px-6 py-4">
            <div className="flex flex-wrap items-center gap-2">
              {drive && canManage && (
                <>
                  <Link
                    to={`/admin/applications?driveId=${drive.id}`}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-blue-300 bg-blue-50 px-3 py-2 text-xs font-semibold text-blue-800 hover:bg-blue-100"
                  >
                    <Users className="h-3.5 w-3.5" />
                    Applicants
                  </Link>
                  <Link
                    to={`/admin/attendance?driveId=${drive.id}`}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-300 bg-emerald-50 px-3 py-2 text-xs font-semibold text-emerald-800 hover:bg-emerald-100"
                  >
                    <ClipboardCheck className="h-3.5 w-3.5" />
                    Attendance
                  </Link>
                  {editable && (
                    <button
                      type="button"
                      disabled={Boolean(busyAction)}
                      onClick={() => onEditDrive?.(drive)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <Edit3 className="h-3.5 w-3.5" />
                      Edit
                    </button>
                  )}
                  <button
                    type="button"
                    disabled={Boolean(busyAction)}
                    onClick={() => onRequestDelete?.(drive)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3 py-2 text-xs font-semibold text-red-700 hover:bg-red-50"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Delete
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

      {canManage && (
        <ConfirmDialog
          open={confirmStatusOpen}
          title="Confirm Drive Status Transition"
          description={`Change status of "${drive?.jobTitle}" from ${drive?.status} to ${targetStatus}?`}
          confirmLabel={`Set ${targetStatus}`}
          variant={targetStatus === 'CANCELLED' ? 'danger' : 'primary'}
          confirmLoading={busyAction === 'status'}
          onConfirm={handleConfirmedStatusUpdate}
          onCancel={() => {
            if (busyAction !== 'status') setConfirmStatusOpen(false);
          }}
        />
      )}
    </>
  );
}

function InfoField({ label, value }) {
  return (
    <div>
      <dt className="text-xs text-slate-500">{label}</dt>
      <dd className="mt-0.5 font-medium text-slate-900">
        {value !== null && value !== undefined && value !== '' ? value : 'N/A'}
      </dd>
    </div>
  );
}
