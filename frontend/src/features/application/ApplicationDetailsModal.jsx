import { useEffect } from 'react';
import { Link } from 'react-router-dom';
import {
  Building2,
  MapPin,
  Briefcase,
  CalendarClock,
  FileText,
  GraduationCap,
  AlertTriangle,
  ExternalLink,
  RotateCcw,
  X,
} from 'lucide-react';
import { StatusBadge } from '../../components/common/StatusBadge';
import { formatDateTime, formatEnumLabel } from '../placement/driveFormatters';
import {
  canWithdrawApplication,
  getApplicationNextStep,
  getWithdrawRestrictionMessage,
} from './applicationUtils';

export function ApplicationDetailsModal({
  open,
  loading,
  error,
  application,
  withdrawing,
  onClose,
  onRetry,
  onRequestWithdraw,
}) {
  useEffect(() => {
    if (!open) return undefined;
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        onClose?.();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  const isWithdrawable = application ? canWithdrawApplication(application.status) : false;
  const restrictionMessage = application
    ? getWithdrawRestrictionMessage(application.status)
    : '';

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="application-details-title"
      onClick={onClose}
    >
      <div
        className="flex max-h-[90vh] w-full max-w-2xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
          <div className="min-w-0">
            <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
              Application Details
            </p>
            <h2
              id="application-details-title"
              className="mt-0.5 truncate text-lg font-bold text-slate-900"
            >
              {application?.jobTitle || 'Loading application...'}
            </h2>
            {application?.companyName && (
              <p className="mt-0.5 flex items-center gap-1.5 text-sm text-slate-600">
                <Building2 className="h-4 w-4 text-slate-400" />
                <span>{application.companyName}</span>
              </p>
            )}
          </div>
          <div className="flex items-center gap-2">
            {application?.status && <StatusBadge status={application.status} />}
            <button
              type="button"
              onClick={onClose}
              aria-label="Close application details"
              className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            >
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>

        <div className="flex-1 overflow-y-auto px-6 py-5">
          {loading ? (
            <div className="animate-pulse space-y-4">
              <div className="h-20 rounded-lg bg-slate-100" />
              <div className="h-28 rounded-lg bg-slate-100" />
              <div className="h-28 rounded-lg bg-slate-100" />
            </div>
          ) : error ? (
            <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
              <div className="flex items-start gap-2.5">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <div>
                  <p className="font-semibold">Unable to Load Application Details</p>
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
          ) : application ? (
            <div className="space-y-5">
              {getApplicationNextStep(application.status) && (
                <div className="rounded-xl border border-blue-200 bg-blue-50/70 p-4 text-sm text-blue-950">
                  <p className="font-semibold text-blue-900">Next Step</p>
                  <p className="mt-1">{getApplicationNextStep(application.status)}</p>
                </div>
              )}

              {application.rejectionReason && (
                <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
                  <p className="font-semibold text-red-900">Rejection Reason</p>
                  <p className="mt-1">{application.rejectionReason}</p>
                </div>
              )}

              {application.remarks && (
                <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 text-sm text-slate-700">
                  <p className="font-semibold text-slate-900">Review Remarks</p>
                  <p className="mt-1">{application.remarks}</p>
                </div>
              )}

              <section className="rounded-xl border border-slate-200 p-4">
                <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <Briefcase className="h-3.5 w-3.5 text-blue-700" />
                  Drive Snapshot
                </h3>
                <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-2">
                  <div>
                    <dt className="text-xs text-slate-500">Location</dt>
                    <dd className="mt-0.5 flex items-center gap-1 font-medium text-slate-900">
                      <MapPin className="h-3.5 w-3.5 text-slate-400" />
                      {application.jobLocation || 'N/A'}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Work Mode & Type</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {formatEnumLabel(application.workMode)} ·{' '}
                      {formatEnumLabel(application.employmentType)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Drive Status</dt>
                    <dd className="mt-1">
                      <StatusBadge status={application.driveStatus} />
                    </dd>
                  </div>
                  <div className="flex items-end">
                    <Link
                      to={`/student/drives/${application.driveId}`}
                      className="inline-flex items-center gap-1 text-xs font-semibold text-blue-700 hover:underline"
                    >
                      Open Drive Summary
                      <ExternalLink className="h-3.5 w-3.5" />
                    </Link>
                  </div>
                </dl>
              </section>

              <section className="rounded-xl border border-slate-200 p-4">
                <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <CalendarClock className="h-3.5 w-3.5 text-blue-700" />
                  Timeline & Resume Snapshot
                </h3>
                <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-2">
                  <div>
                    <dt className="text-xs text-slate-500">Applied On</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {formatDateTime(application.appliedAt)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Last Updated</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {formatDateTime(application.updatedAt)}
                    </dd>
                  </div>
                  {application.withdrawnAt && (
                    <div>
                      <dt className="text-xs text-slate-500">Withdrawn On</dt>
                      <dd className="mt-0.5 font-medium text-slate-900">
                        {formatDateTime(application.withdrawnAt)}
                      </dd>
                    </div>
                  )}
                  <div>
                    <dt className="text-xs text-slate-500">Submitted Resume</dt>
                    <dd className="mt-0.5 flex items-center gap-1.5 font-medium text-slate-900">
                      <FileText className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                      {application.resumeAvailable ? (
                        <span>
                          {application.resumeOriginalFilename || 'Attached Resume'}
                          {application.resumeVersionNumber
                            ? ` (v${application.resumeVersionNumber})`
                            : ''}
                        </span>
                      ) : (
                        <span className="text-slate-500">No resume attached</span>
                      )}
                    </dd>
                  </div>
                </dl>
              </section>

              <section className="rounded-xl border border-slate-200 p-4">
                <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <GraduationCap className="h-3.5 w-3.5 text-blue-700" />
                  Candidate Profile Snapshot
                </h3>
                <dl className="mt-3 grid grid-cols-2 gap-3 text-sm sm:grid-cols-3">
                  <div>
                    <dt className="text-xs text-slate-500">Student</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {application.studentName || 'N/A'}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Enrollment No.</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {application.enrollmentNumber || 'N/A'}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Branch & Batch</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {application.branch || 'N/A'}
                      {application.graduationYear ? ` (${application.graduationYear})` : ''}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Course & Sem</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {application.course || 'N/A'}
                      {application.currentSemester ? ` · Sem ${application.currentSemester}` : ''}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">CGPA</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {application.cgpa ?? 'N/A'}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Active Backlogs</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {application.activeBacklogs ?? 0}
                    </dd>
                  </div>
                </dl>
              </section>
            </div>
          ) : null}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 bg-slate-50 px-6 py-4">
          <div className="text-xs text-slate-500">
            {application && !isWithdrawable && restrictionMessage}
          </div>
          <div className="flex items-center gap-2.5">
            {application && isWithdrawable && (
              <button
                type="button"
                disabled={withdrawing}
                onClick={() => onRequestWithdraw?.(application)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50 disabled:opacity-50"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Withdraw Application
              </button>
            )}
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
    </div>
  );
}
