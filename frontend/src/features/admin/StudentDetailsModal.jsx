import { useEffect, useState } from 'react';
import {
  User,
  GraduationCap,
  ShieldCheck,
  Briefcase,
  Award,
  AlertTriangle,
  Edit3,
  Trash2,
  FileText,
  Download,
  ExternalLink,
  Loader2,
  History,
  X,
} from 'lucide-react';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import { formatDateTime } from '../placement/driveFormatters';
import { formatFileSize } from '../resume/resumeUtils';
import {
  PLACEMENT_STATUS_OPTIONS,
  VERIFICATION_STATUS_OPTIONS,
  validateVerificationForm,
} from './adminUtils';

export function StudentDetailsModal({
  open,
  loading,
  error,
  student,
  canDelete = false,
  busyAction = '',
  moderationError = '',
  resumeLoading = false,
  resumeError = '',
  activeResume = null,
  resumeVersions = [],
  downloadingResumeKey = '',
  onClose,
  onRetry,
  onRetryResume,
  onDownloadActiveResume,
  onDownloadResumeVersion,
  onEditStudent,
  onUpdateVerification,
  onUpdatePlacementStatus,
  onRequestDelete,
}) {
  const [verificationStatus, setVerificationStatus] = useState('VERIFIED');
  const [verificationRemarks, setVerificationRemarks] = useState('');
  const [placementStatus, setPlacementStatus] = useState('UNPLACED');
  const [localError, setLocalError] = useState('');
  const [confirmType, setConfirmType] = useState('');

  useEffect(() => {
    if (student) {
      setVerificationStatus(student.verificationStatus || 'PENDING');
      setVerificationRemarks(student.verificationRemarks || '');
      setPlacementStatus(student.placementStatus || 'UNPLACED');
      setLocalError('');
      setConfirmType('');
    }
  }, [student]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !confirmType && !busyAction) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, confirmType, busyAction, onClose]);

  if (!open) return null;

  const academic = student?.academicDetails;
  const personal = student?.personalInfo;
  const education = student?.educationDetails;
  const completionPct = student?.profileCompletion?.completionPercentage ?? 0;

  const handleSubmitVerification = (e) => {
    e.preventDefault();
    setLocalError('');
    const err = validateVerificationForm(verificationStatus, verificationRemarks);
    if (err) {
      setLocalError(err);
      return;
    }
    setConfirmType('verification');
  };

  const handleSubmitPlacement = (e) => {
    e.preventDefault();
    setLocalError('');
    if (!placementStatus) {
      setLocalError('Placement status is required');
      return;
    }
    setConfirmType('placement');
  };

  const handleConfirmedAction = async () => {
    if (!student) return;
    if (confirmType === 'verification') {
      await onUpdateVerification?.(student.id, {
        verificationStatus,
        verificationRemarks: verificationRemarks.trim()
          ? verificationRemarks.trim()
          : null,
      });
    } else if (confirmType === 'placement') {
      await onUpdatePlacementStatus?.(student.id, { placementStatus });
    }
    setConfirmType('');
  };

  return (
    <>
      <div
        className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
        role="dialog"
        aria-modal="true"
        aria-labelledby="admin-student-detail-title"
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
                Student Profile Management
              </p>
              <h2
                id="admin-student-detail-title"
                className="mt-0.5 truncate text-lg font-bold text-slate-900"
              >
                {student ? student.fullName : 'Loading student record...'}
              </h2>
              {student && (
                <p className="mt-0.5 text-xs text-slate-600">
                  {student.email} · User #{student.userId} · Completion {completionPct}%
                </p>
              )}
            </div>
            <div className="flex flex-wrap items-center gap-2">
              {student?.verificationStatus && (
                <StatusBadge status={student.verificationStatus} />
              )}
              {student?.placementStatus && (
                <StatusBadge status={student.placementStatus} />
              )}
              <button
                type="button"
                disabled={Boolean(busyAction)}
                onClick={onClose}
                aria-label="Close student details"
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
                    <p className="font-semibold">Unable to Load Student Details</p>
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
            ) : student ? (
              <>
                <section className="rounded-xl border border-slate-200 p-4">
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <GraduationCap className="h-3.5 w-3.5 text-blue-700" />
                    Academic Details
                  </h3>
                  <dl className="mt-3 grid grid-cols-2 gap-3 text-sm sm:grid-cols-4">
                    <InfoField label="Enrollment No." value={academic?.enrollmentNumber} />
                    <InfoField label="College" value={academic?.collegeName} />
                    <InfoField label="Course & Branch" value={`${academic?.course || ''} · ${academic?.branch || ''}`} />
                    <InfoField label="Semester / Batch" value={`Sem ${academic?.currentSemester ?? 'N/A'} · ${academic?.graduationYear ?? 'N/A'}`} />
                    <InfoField label="CGPA" value={academic?.cgpa} />
                    <InfoField label="Active Backlogs" value={academic?.activeBacklogs} />
                    <InfoField label="Total Backlogs" value={academic?.totalBacklogs} />
                    <InfoField label="Updated" value={formatDateTime(student.updatedAt)} />
                  </dl>
                </section>

                <section className="rounded-xl border border-slate-200 p-4">
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <User className="h-3.5 w-3.5 text-blue-700" />
                    Personal, Links &amp; Education Details
                  </h3>
                  <dl className="mt-3 grid grid-cols-2 gap-3 text-sm sm:grid-cols-3">
                    <InfoField label="Phone" value={personal?.phone} />
                    <InfoField
                      label="City / State"
                      value={[personal?.city, personal?.state].filter(Boolean).join(', ')}
                    />
                    <InfoField
                      label="Gap Years"
                      value={
                        education?.gapYears !== null && education?.gapYears !== undefined
                          ? education.gapYears
                          : null
                      }
                    />
                    <LinkField label="LinkedIn URL" url={personal?.linkedinUrl} />
                    <LinkField label="GitHub URL" url={personal?.githubUrl} />
                    <LinkField label="Portfolio URL" url={personal?.portfolioUrl} />
                  </dl>

                  <div className="mt-4 grid grid-cols-1 gap-3 border-t border-slate-100 pt-3 sm:grid-cols-3">
                    <div className="rounded-lg bg-slate-50 p-3">
                      <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                        10th Education
                      </p>
                      <dl className="mt-2 space-y-1.5 text-xs">
                        <InfoField label="Board" value={education?.tenthBoard} />
                        <InfoField label="School" value={education?.tenthSchool} />
                        <InfoField
                          label="Passing Year / %"
                          value={formatEducationSummary(
                            education?.tenthPassingYear,
                            education?.tenthPercentage
                          )}
                        />
                      </dl>
                    </div>

                    <div className="rounded-lg bg-slate-50 p-3">
                      <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                        12th Education
                      </p>
                      <dl className="mt-2 space-y-1.5 text-xs">
                        <InfoField label="Board" value={education?.twelfthBoard} />
                        <InfoField label="School" value={education?.twelfthSchool} />
                        <InfoField
                          label="Passing Year / %"
                          value={formatEducationSummary(
                            education?.twelfthPassingYear,
                            education?.twelfthPercentage
                          )}
                        />
                      </dl>
                    </div>

                    <div className="rounded-lg bg-slate-50 p-3">
                      <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                        Diploma Details
                      </p>
                      <dl className="mt-2 space-y-1.5 text-xs">
                        <InfoField label="Institution" value={education?.diplomaInstitution} />
                        <InfoField label="Branch" value={education?.diplomaBranch} />
                        <InfoField
                          label="Passing Year / %"
                          value={formatEducationSummary(
                            education?.diplomaPassingYear,
                            education?.diplomaPercentage
                          )}
                        />
                      </dl>
                    </div>
                  </div>

                  {student.skills?.length > 0 && (
                    <div className="mt-3 flex flex-wrap gap-1.5 border-t border-slate-100 pt-3">
                      {student.skills.map((skill) => (
                        <span
                          key={skill}
                          className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700"
                        >
                          {skill}
                        </span>
                      ))}
                    </div>
                  )}

                  {student.certifications?.length > 0 && (
                    <div className="mt-3 border-t border-slate-100 pt-3">
                      <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-slate-500">
                        <Award className="h-3.5 w-3.5 text-blue-700" />
                        Certifications ({student.certifications.length})
                      </p>
                      <ul className="mt-2 grid grid-cols-1 gap-2 sm:grid-cols-2">
                        {student.certifications.map((cert, idx) => (
                          <li
                            key={`${cert.title || 'cert'}-${idx}`}
                            className="rounded-lg border border-slate-100 bg-slate-50 px-3 py-2 text-xs"
                          >
                            <p className="font-semibold text-slate-900">
                              {cert.title || 'Untitled Certification'}
                            </p>
                            <p className="mt-0.5 text-slate-600">
                              {[cert.issuingOrganization, cert.issueDate].filter(Boolean).join(' · ') || 'Details N/A'}
                            </p>
                          </li>
                        ))}
                      </ul>
                    </div>
                  )}
                </section>

                {/* Student Resume Viewer */}
                <section className="rounded-xl border border-slate-200 p-4">
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <FileText className="h-3.5 w-3.5 text-blue-700" />
                    Student Resume &amp; Version History
                  </h3>

                  {resumeLoading ? (
                    <div className="mt-3 animate-pulse space-y-2">
                      <div className="h-14 rounded-lg bg-slate-100" />
                      <div className="h-10 rounded-lg bg-slate-100" />
                    </div>
                  ) : resumeError ? (
                    <div className="mt-3 rounded-lg border border-red-200 bg-red-50 p-3 text-xs text-red-800">
                      <div className="flex items-center justify-between gap-2">
                        <span>{resumeError}</span>
                        {onRetryResume && (
                          <button
                            type="button"
                            onClick={onRetryResume}
                            className="rounded bg-red-700 px-2.5 py-1 font-semibold text-white hover:bg-red-800"
                          >
                            Retry
                          </button>
                        )}
                      </div>
                    </div>
                  ) : !activeResume && resumeVersions.length === 0 ? (
                    <p className="mt-3 rounded-lg border border-dashed border-slate-200 bg-slate-50 px-3 py-3 text-xs text-slate-500">
                      No resume uploaded by this student yet.
                    </p>
                  ) : (
                    <div className="mt-3 space-y-3">
                      {activeResume && (
                        <div className="flex flex-col gap-3 rounded-lg border border-blue-200 bg-blue-50/50 p-3 sm:flex-row sm:items-center sm:justify-between">
                          <div className="min-w-0">
                            <div className="flex flex-wrap items-center gap-2">
                              <span className="truncate text-sm font-semibold text-slate-900">
                                {activeResume.originalFilename || 'resume.pdf'}
                              </span>
                              <span className="rounded-full bg-blue-100 px-2 py-0.5 text-[11px] font-semibold text-blue-800">
                                Active v{activeResume.versionNumber ?? 1}
                              </span>
                            </div>
                            <p className="mt-0.5 text-xs text-slate-600">
                              {formatFileSize(activeResume.fileSize)} · Uploaded{' '}
                              {formatDateTime(activeResume.uploadedAt)}
                            </p>
                          </div>
                          <button
                            type="button"
                            disabled={Boolean(downloadingResumeKey)}
                            onClick={() => onDownloadActiveResume?.(student.id, activeResume)}
                            className="inline-flex w-fit shrink-0 items-center gap-1.5 rounded-lg bg-blue-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
                          >
                            {downloadingResumeKey === 'current' ? (
                              <Loader2 className="h-3.5 w-3.5 animate-spin" />
                            ) : (
                              <Download className="h-3.5 w-3.5" />
                            )}
                            Download Active PDF
                          </button>
                        </div>
                      )}

                      {resumeVersions.length > 0 && (
                        <div className="space-y-1.5">
                          <p className="flex items-center gap-1.5 text-xs font-semibold text-slate-600">
                            <History className="h-3.5 w-3.5 text-slate-400" />
                            Version History ({resumeVersions.length})
                          </p>
                          <div className="divide-y divide-slate-100 rounded-lg border border-slate-200">
                            {resumeVersions.map((version) => {
                              const versionKey = `version-${version.id}`;
                              return (
                                <div
                                  key={version.id}
                                  className="flex flex-col gap-2 px-3 py-2 text-xs sm:flex-row sm:items-center sm:justify-between"
                                >
                                  <div className="min-w-0">
                                    <div className="flex flex-wrap items-center gap-2">
                                      <span className="font-semibold text-slate-900">
                                        v{version.versionNumber ?? '?'}
                                      </span>
                                      <span className="truncate text-slate-700">
                                        {version.originalFilename || 'resume.pdf'}
                                      </span>
                                      {version.active && (
                                        <span className="rounded bg-emerald-50 px-1.5 py-0.5 text-[10px] font-semibold text-emerald-700">
                                          ACTIVE
                                        </span>
                                      )}
                                    </div>
                                    <p className="text-[11px] text-slate-500">
                                      {formatFileSize(version.fileSize)} · Uploaded{' '}
                                      {formatDateTime(version.uploadedAt)}
                                    </p>
                                  </div>
                                  <button
                                    type="button"
                                    disabled={Boolean(downloadingResumeKey)}
                                    onClick={() => onDownloadResumeVersion?.(student.id, version)}
                                    className="inline-flex w-fit shrink-0 items-center gap-1 rounded-md border border-slate-300 bg-white px-2.5 py-1 text-[11px] font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60"
                                  >
                                    {downloadingResumeKey === versionKey ? (
                                      <Loader2 className="h-3 w-3 animate-spin" />
                                    ) : (
                                      <Download className="h-3 w-3" />
                                    )}
                                    Download PDF
                                  </button>
                                </div>
                              );
                            })}
                          </div>
                        </div>
                      )}
                    </div>
                  )}
                </section>

                {/* Moderation Controls */}
                {(moderationError || localError) && (
                  <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-4 py-2.5 text-xs text-red-800">
                    <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                    <span>{moderationError || localError}</span>
                  </div>
                )}

                <div className="grid grid-cols-1 gap-4 lg:grid-cols-2">
                  <form
                    onSubmit={handleSubmitVerification}
                    className="rounded-xl border border-slate-200 p-4 space-y-3"
                  >
                    <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                      <ShieldCheck className="h-3.5 w-3.5 text-blue-700" />
                      Verification Status Moderation
                    </h3>
                    <div>
                      <label className="block text-xs font-medium text-slate-700">
                        Verification Status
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
                          <span className="text-red-500">* (Required when rejecting)</span>
                        )}
                      </label>
                      <textarea
                        rows={2}
                        placeholder="Add remarks visible to student..."
                        value={verificationRemarks}
                        onChange={(e) => {
                          setVerificationRemarks(e.target.value);
                          setLocalError('');
                        }}
                        className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
                      />
                    </div>
                    <button
                      type="submit"
                      disabled={Boolean(busyAction)}
                      className="rounded-lg bg-blue-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
                    >
                      Save Verification
                    </button>
                  </form>

                  <form
                    onSubmit={handleSubmitPlacement}
                    className="rounded-xl border border-slate-200 p-4 space-y-3"
                  >
                    <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                      <Briefcase className="h-3.5 w-3.5 text-blue-700" />
                      Placement Status Override
                    </h3>
                    <div>
                      <label className="block text-xs font-medium text-slate-700">
                        Placement Status
                      </label>
                      <select
                        value={placementStatus}
                        onChange={(e) => setPlacementStatus(e.target.value)}
                        className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                      >
                        {PLACEMENT_STATUS_OPTIONS.filter((o) => o.value).map((opt) => (
                          <option key={opt.value} value={opt.value}>
                            {opt.label}
                          </option>
                        ))}
                      </select>
                    </div>
                    <p className="text-xs text-slate-500">
                      Administrative override for student placement eligibility (UNPLACED, PLACED, OPTED_OUT).
                    </p>
                    <button
                      type="submit"
                      disabled={Boolean(busyAction)}
                      className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-800 hover:bg-slate-50 disabled:opacity-60"
                    >
                      Update Placement Status
                    </button>
                  </form>
                </div>
              </>
            ) : null}
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-slate-50 px-6 py-4">
            <div className="flex flex-wrap items-center gap-2">
              {student && (
                <>
                  <button
                    type="button"
                    disabled={Boolean(busyAction)}
                    onClick={() => onEditStudent?.(student)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                  >
                    <Edit3 className="h-3.5 w-3.5" />
                    Edit Student
                  </button>
                  {canDelete && (
                    <button
                      type="button"
                      disabled={Boolean(busyAction)}
                      onClick={() => onRequestDelete?.(student)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      Delete Record
                    </button>
                  )}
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
        open={Boolean(confirmType)}
        title={
          confirmType === 'verification'
            ? 'Confirm Student Verification Update'
            : 'Confirm Placement Status Change'
        }
        description={
          confirmType === 'verification'
            ? `Set ${student?.fullName}'s verification status to ${verificationStatus}?`
            : `Change ${student?.fullName}'s placement status to ${placementStatus}?`
        }
        confirmLabel="Confirm Update"
        variant={
          confirmType === 'verification' && verificationStatus === 'REJECTED'
            ? 'danger'
            : 'primary'
        }
        confirmLoading={Boolean(busyAction)}
        onConfirm={handleConfirmedAction}
        onCancel={() => {
          if (!busyAction) setConfirmType('');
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

function LinkField({ label, url }) {
  const safeUrl = typeof url === 'string' && /^https?:\/\//i.test(url.trim()) ? url.trim() : '';
  return (
    <div>
      <dt className="text-xs text-slate-500">{label}</dt>
      <dd className="mt-0.5 font-medium text-slate-900">
        {safeUrl ? (
          <a
            href={safeUrl}
            target="_blank"
            rel="noopener noreferrer"
            className="inline-flex max-w-full items-center gap-1 text-blue-700 hover:underline"
          >
            <span className="truncate">{safeUrl}</span>
            <ExternalLink className="h-3 w-3 shrink-0" />
          </a>
        ) : (
          <span className="text-slate-500">N/A</span>
        )}
      </dd>
    </div>
  );
}

function formatEducationSummary(passingYear, percentage) {
  const parts = [];
  if (passingYear !== null && passingYear !== undefined && passingYear !== '') {
    parts.push(String(passingYear));
  }
  if (percentage !== null && percentage !== undefined && percentage !== '') {
    parts.push(`${percentage}%`);
  }
  return parts.length > 0 ? parts.join(' · ') : 'N/A';
}
