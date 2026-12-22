import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  User,
  GraduationCap,
  FileText,
  CalendarPlus,
  Award,
  Download,
  Loader2,
  AlertTriangle,
  Info,
  X,
} from 'lucide-react';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import { formatDateTime, formatEnumLabel } from '../placement/driveFormatters';
import {
  canCreateOfferForApplicationStatus,
  canScheduleInterviewForApplicationStatus,
  getAllowedApplicantTransitions,
} from './recruitmentUtils';

export function ApplicantDetailsModal({
  open,
  application,
  updatingStatus,
  statusError,
  onClose,
  onSubmitStatusUpdate,
  interviewBasePath = '/company/interviews',
  offerBasePath = '/company/offers',
  allowResumeDownload = false,
  downloadingResume = false,
  onDownloadResume,
}) {
  const allowedTargets = application
    ? getAllowedApplicantTransitions(application.status)
    : [];

  const [targetStatus, setTargetStatus] = useState('');
  const [remarks, setRemarks] = useState('');
  const [rejectionReason, setRejectionReason] = useState('');
  const [formError, setFormError] = useState('');
  const [confirmOpen, setConfirmOpen] = useState(false);

  useEffect(() => {
    if (application) {
      const nextTargets = getAllowedApplicantTransitions(application.status);
      setTargetStatus(nextTargets[0] || '');
      setRemarks(application.remarks || '');
      setRejectionReason('');
      setFormError('');
      setConfirmOpen(false);
    }
  }, [application]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !confirmOpen && !updatingStatus) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, confirmOpen, updatingStatus, onClose]);

  if (!open || !application) return null;

  const handleValidateAndConfirm = (e) => {
    e.preventDefault();
    setFormError('');

    if (!targetStatus) {
      setFormError('Please select a target status.');
      return;
    }
    if (targetStatus === 'REJECTED' && !rejectionReason.trim()) {
      setFormError('Rejection reason is required when rejecting an application.');
      return;
    }
    if (remarks.length > 1000) {
      setFormError('Remarks must not exceed 1000 characters.');
      return;
    }
    if (rejectionReason.length > 1000) {
      setFormError('Rejection reason must not exceed 1000 characters.');
      return;
    }
    setConfirmOpen(true);
  };

  const handleConfirmedSubmit = async () => {
    const payload = {
      status: targetStatus,
      remarks: remarks.trim() ? remarks.trim() : null,
      rejectionReason: targetStatus === 'REJECTED' ? rejectionReason.trim() : null,
    };
    await onSubmitStatusUpdate?.(application.id, payload);
    setConfirmOpen(false);
  };

  return (
    <>
      <div
        className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
        role="dialog"
        aria-modal="true"
        aria-labelledby="applicant-detail-title"
        onClick={() => {
          if (!updatingStatus) onClose?.();
        }}
      >
        <div
          className="flex max-h-[90vh] w-full max-w-3xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
            <div className="min-w-0">
              <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
                Applicant Review
              </p>
              <h2
                id="applicant-detail-title"
                className="mt-0.5 truncate text-lg font-bold text-slate-900"
              >
                {application.studentName}
              </h2>
              <p className="mt-0.5 text-xs text-slate-600">
                {application.jobTitle} (Drive #{application.driveId}) · Applied{' '}
                {formatDateTime(application.appliedAt)}
              </p>
            </div>
            <div className="flex items-center gap-2">
              <StatusBadge status={application.status} />
              <button
                type="button"
                disabled={updatingStatus}
                onClick={onClose}
                aria-label="Close applicant details"
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
              >
                <X className="h-5 w-5" />
              </button>
            </div>
          </div>

          <div className="flex-1 space-y-5 overflow-y-auto px-6 py-5">
            {/* Academic & Candidate Info */}
            <section className="rounded-xl border border-slate-200 p-4">
              <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                <User className="h-3.5 w-3.5 text-blue-700" />
                Candidate & Academic Information
              </h3>
              <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-3">
                <div>
                  <dt className="text-xs text-slate-500">Email</dt>
                  <dd className="mt-0.5 break-all font-medium text-slate-900">
                    {application.studentEmail || 'N/A'}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-500">Enrollment Number</dt>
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
                  <dt className="text-xs text-slate-500">CGPA</dt>
                  <dd className="mt-0.5 flex items-center gap-1 font-medium text-slate-900">
                    <GraduationCap className="h-3.5 w-3.5 text-slate-400" />
                    {application.cgpa ?? 'N/A'}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-500">Active Backlogs</dt>
                  <dd className="mt-0.5 font-medium text-slate-900">
                    {application.activeBacklogs ?? 0}
                  </dd>
                </div>
                <div>
                  <dt className="text-xs text-slate-500">Last Updated</dt>
                  <dd className="mt-0.5 font-medium text-slate-900">
                    {formatDateTime(application.updatedAt)}
                  </dd>
                </div>
                {application.collegeName && (
                  <div>
                    <dt className="text-xs text-slate-500">College</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {application.collegeName}
                    </dd>
                  </div>
                )}
                {application.course && (
                  <div>
                    <dt className="text-xs text-slate-500">Course & Semester</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {application.course}
                      {application.currentSemester
                        ? ` · Sem ${application.currentSemester}`
                        : ''}
                    </dd>
                  </div>
                )}
              </dl>
            </section>

            {/* Resume Availability */}
            <section className="rounded-xl border border-slate-200 p-4">
              <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                <FileText className="h-3.5 w-3.5 text-blue-700" />
                Resume Snapshot
              </h3>
              <div className="mt-2.5 flex flex-col gap-2 text-sm">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <p className="font-medium text-slate-900">
                    {application.resumeAvailable ? (
                      <>
                        Attached:{' '}
                        <span className="text-blue-800">
                          {application.resumeOriginalFilename || 'Resume PDF'}
                        </span>
                        {application.resumeVersionNumber
                          ? ` (v${application.resumeVersionNumber})`
                          : ''}
                      </>
                    ) : (
                      <span className="text-slate-500">
                        No active resume was attached when this application was submitted.
                      </span>
                    )}
                  </p>
                  {allowResumeDownload && application.resumeAvailable && (
                    <button
                      type="button"
                      disabled={downloadingResume}
                      onClick={() => onDownloadResume?.(application)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                    >
                      {downloadingResume ? (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      ) : (
                        <Download className="h-3.5 w-3.5" />
                      )}
                      Download Resume PDF
                    </button>
                  )}
                </div>
                {!allowResumeDownload && (
                  <div className="flex items-start gap-2 rounded-lg bg-slate-50 px-3 py-2 text-xs text-slate-600">
                    <Info className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-500" />
                    <span>
                      Resume PDF downloads are restricted by backend security to the owning Student and Placement Admin roles.
                    </span>
                  </div>
                )}
              </div>
            </section>

            {/* Existing Remarks / Rejection Reason */}
            {(application.remarks || application.rejectionReason) && (
              <section className="space-y-2 rounded-xl border border-slate-200 bg-slate-50 p-4 text-xs">
                {application.remarks && (
                  <p className="text-slate-700">
                    <strong className="font-semibold text-slate-900">Current Remarks: </strong>
                    {application.remarks}
                  </p>
                )}
                {application.rejectionReason && (
                  <p className="text-red-800">
                    <strong className="font-semibold text-red-900">Rejection Reason: </strong>
                    {application.rejectionReason}
                  </p>
                )}
              </section>
            )}

            {/* Status Update Form */}
            <section className="rounded-xl border border-slate-200 p-4">
              <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                Update Review Status
              </h3>

              {(statusError || formError) && (
                <div className="mt-3 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                  <span>{statusError || formError}</span>
                </div>
              )}

              {allowedTargets.length === 0 ? (
                <p className="mt-3 rounded-lg bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
                  Applications in status <strong>{formatEnumLabel(application.status)}</strong> cannot transition further.
                </p>
              ) : (
                <form onSubmit={handleValidateAndConfirm} className="mt-3 space-y-3">
                  <div>
                    <label className="block text-xs font-medium text-slate-700">
                      Next Status <span className="text-red-500">*</span>
                    </label>
                    <select
                      value={targetStatus}
                      onChange={(e) => {
                        setTargetStatus(e.target.value);
                        setFormError('');
                      }}
                      className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                    >
                      {allowedTargets.map((opt) => (
                        <option key={opt} value={opt}>
                          {formatEnumLabel(opt)}
                        </option>
                      ))}
                    </select>
                  </div>

                  {targetStatus === 'REJECTED' && (
                    <div>
                      <label className="block text-xs font-medium text-slate-700">
                        Rejection Reason <span className="text-red-500">*</span>
                      </label>
                      <textarea
                        rows={2}
                        placeholder="Provide clear feedback for rejecting this application..."
                        value={rejectionReason}
                        onChange={(e) => {
                          setRejectionReason(e.target.value);
                          setFormError('');
                        }}
                        className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                      />
                    </div>
                  )}

                  <div>
                    <label className="block text-xs font-medium text-slate-700">
                      Reviewer Remarks (Optional)
                    </label>
                    <textarea
                      rows={2}
                      placeholder="Internal or recruiter evaluation remarks..."
                      value={remarks}
                      onChange={(e) => setRemarks(e.target.value)}
                      className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                    />
                  </div>

                  <div className="flex justify-end">
                    <button
                      type="submit"
                      disabled={updatingStatus}
                      className="rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
                    >
                      Review & Update Status
                    </button>
                  </div>
                </form>
              )}
            </section>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-200 bg-slate-50 px-6 py-4">
            <div className="flex flex-wrap items-center gap-2">
              {canScheduleInterviewForApplicationStatus(application.status) && (
                <Link
                  to={`${interviewBasePath}?applicationId=${application.id}`}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-purple-300 bg-purple-50 px-3.5 py-2 text-xs font-semibold text-purple-800 hover:bg-purple-100"
                >
                  <CalendarPlus className="h-3.5 w-3.5" />
                  Schedule Interview
                </Link>
              )}
              {canCreateOfferForApplicationStatus(application.status) && Boolean(offerBasePath) && (
                <Link
                  to={`${offerBasePath}?applicationId=${application.id}`}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-300 bg-emerald-50 px-3.5 py-2 text-xs font-semibold text-emerald-800 hover:bg-emerald-100"
                >
                  <Award className="h-3.5 w-3.5" />
                  Create Offer
                </Link>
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
        title="Confirm Application Status Update"
        description={`Change ${application.studentName}'s application status for ${application.jobTitle} from ${formatEnumLabel(
          application.status
        )} to ${formatEnumLabel(targetStatus)}?`}
        confirmLabel={`Confirm ${formatEnumLabel(targetStatus)}`}
        variant={targetStatus === 'REJECTED' ? 'danger' : 'primary'}
        confirmLoading={updatingStatus}
        onConfirm={handleConfirmedSubmit}
        onCancel={() => {
          if (!updatingStatus) setConfirmOpen(false);
        }}
      />
    </>
  );
}
