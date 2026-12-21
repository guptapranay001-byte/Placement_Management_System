import { useEffect, useState } from 'react';
import {
  Calendar,
  MapPin,
  Video,
  UserCheck,
  Award,
  AlertTriangle,
  Edit3,
  Trash2,
  X,
} from 'lucide-react';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import { formatDateTime, formatEnumLabel } from '../placement/driveFormatters';
import { getSafeExternalUrl } from '../../utils/urlUtils';
import {
  canInterviewAcceptFeedback,
  getAllowedInterviewStatusTransitions,
  isInterviewScheduleEditable,
} from './interviewUtils';

export function InterviewDetailsModal({
  open,
  loading,
  error,
  interview,
  updatingStatus,
  statusError,
  onClose,
  onRetry,
  onOpenEdit,
  onOpenFeedback,
  onUpdateStatus,
  onDeleteInterview,
}) {
  const allowedStatuses = interview
    ? getAllowedInterviewStatusTransitions(interview.status)
    : [];

  const [targetStatus, setTargetStatus] = useState('');
  const [internalRemarks, setInternalRemarks] = useState('');
  const [confirmOpen, setConfirmOpen] = useState(false);

  useEffect(() => {
    if (interview) {
      const next = getAllowedInterviewStatusTransitions(interview.status);
      setTargetStatus(next[0] || '');
      setInternalRemarks(interview.internalRemarks || '');
      setConfirmOpen(false);
    }
  }, [interview]);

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

  if (!open) return null;

  const handleStatusFormSubmit = (e) => {
    e.preventDefault();
    if (!targetStatus) return;
    setConfirmOpen(true);
  };

  const handleConfirmStatusChange = async () => {
    if (!interview || !targetStatus) return;
    await onUpdateStatus?.(interview.id, {
      status: targetStatus,
      internalRemarks: internalRemarks.trim() ? internalRemarks.trim() : null,
    });
    setConfirmOpen(false);
  };

  return (
    <>
      <div
        className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
        role="dialog"
        aria-modal="true"
        aria-labelledby="interview-details-title"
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
                Interview Details
              </p>
              <h2
                id="interview-details-title"
                className="mt-0.5 truncate text-lg font-bold text-slate-900"
              >
                {interview
                  ? `${interview.roundName} (Round ${interview.roundNumber})`
                  : 'Loading interview...'}
              </h2>
              {interview && (
                <p className="mt-0.5 text-xs text-slate-600">
                  {interview.studentName} · {interview.jobTitle} (App #{interview.applicationId})
                </p>
              )}
            </div>
            <div className="flex items-center gap-2">
              {interview?.status && <StatusBadge status={interview.status} />}
              <button
                type="button"
                disabled={updatingStatus}
                onClick={onClose}
                aria-label="Close interview details"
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
                <div className="flex items-start gap-2.5">
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                  <div>
                    <p className="font-semibold">Unable to Load Interview</p>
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
            ) : interview ? (
              <>
                <section className="rounded-xl border border-slate-200 p-4">
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <Calendar className="h-3.5 w-3.5 text-blue-700" />
                    Schedule & Logistics
                  </h3>
                  <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-2">
                    <div>
                      <dt className="text-xs text-slate-500">Candidate</dt>
                      <dd className="mt-0.5 font-medium text-slate-900">
                        {interview.studentName} ({interview.enrollmentNumber || 'N/A'})
                      </dd>
                      <dd className="text-xs text-slate-500">{interview.studentEmail}</dd>
                    </div>
                    <div>
                      <dt className="text-xs text-slate-500">Date, Time & Duration</dt>
                      <dd className="mt-0.5 font-medium text-slate-900">
                        {formatDateTime(interview.scheduledAt)} ({interview.durationMinutes} min)
                      </dd>
                    </div>
                    <div>
                      <dt className="text-xs text-slate-500">Type & Mode</dt>
                      <dd className="mt-0.5 font-medium text-slate-900">
                        {formatEnumLabel(interview.interviewType)} ·{' '}
                        {formatEnumLabel(interview.interviewMode)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-xs text-slate-500">
                        {interview.interviewMode === 'ONLINE' ? 'Meeting Link' : 'Location'}
                      </dt>
                      <dd className="mt-0.5 font-medium text-slate-900">
                        {interview.interviewMode === 'ONLINE' ? (
                          (() => {
                            const safeMeetingUrl = getSafeExternalUrl(interview.meetingLink);
                            if (!safeMeetingUrl) {
                              return interview.meetingLink ? 'Invalid meeting link' : 'N/A';
                            }
                            return (
                              <a
                                href={safeMeetingUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="inline-flex items-center gap-1 break-all text-blue-700 hover:underline"
                              >
                                <Video className="h-3.5 w-3.5 shrink-0" />
                                {safeMeetingUrl}
                              </a>
                            );
                          })()
                        ) : (
                          <span className="inline-flex items-center gap-1">
                            <MapPin className="h-3.5 w-3.5 text-slate-400" />
                            {interview.interviewLocation || 'N/A'}
                          </span>
                        )}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-xs text-slate-500">Interviewer</dt>
                      <dd className="mt-0.5 flex items-center gap-1.5 font-medium text-slate-900">
                        <UserCheck className="h-3.5 w-3.5 text-slate-400" />
                        {interview.interviewerName}
                      </dd>
                      <dd className="text-xs text-slate-500">{interview.interviewerEmail}</dd>
                    </div>
                    <div>
                      <dt className="text-xs text-slate-500">Internal Remarks</dt>
                      <dd className="mt-0.5 text-xs text-slate-700">
                        {interview.internalRemarks || 'None'}
                      </dd>
                    </div>
                  </dl>
                </section>

                {/* Feedback Summary */}
                <section className="rounded-xl border border-slate-200 p-4">
                  <div className="flex items-center justify-between">
                    <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                      <Award className="h-3.5 w-3.5 text-blue-700" />
                      Evaluation Feedback
                    </h3>
                    {canInterviewAcceptFeedback(interview.status) && (
                      <button
                        type="button"
                        onClick={() => onOpenFeedback?.(interview)}
                        className="text-xs font-semibold text-blue-700 hover:underline"
                      >
                        {interview.feedbackSubmitted ? 'Update Feedback' : 'Add Feedback'}
                      </button>
                    )}
                  </div>

                  {interview.feedbackSubmitted && interview.feedback ? (
                    <div className="mt-3 space-y-3 text-sm">
                      <div className="grid grid-cols-2 gap-3 sm:grid-cols-5">
                        <ScoreBox label="Technical" value={`${interview.feedback.technicalRating}/10`} />
                        <ScoreBox label="Communication" value={`${interview.feedback.communicationRating}/10`} />
                        <ScoreBox label="Problem Solving" value={`${interview.feedback.problemSolvingRating}/10`} />
                        <ScoreBox label="Overall Score" value={`${interview.feedback.overallScore}%`} />
                        <div className="rounded-lg bg-slate-50 p-2.5">
                          <p className="text-[11px] text-slate-500">Recommendation</p>
                          <div className="mt-1">
                            <StatusBadge status={interview.feedback.recommendation} />
                          </div>
                        </div>
                      </div>
                      <div className="space-y-1.5 text-xs text-slate-700">
                        <p>
                          <strong className="font-semibold text-slate-900">Strengths: </strong>
                          {interview.feedback.strengths}
                        </p>
                        {interview.feedback.areasOfImprovement && (
                          <p>
                            <strong className="font-semibold text-slate-900">
                              Areas of Improvement:{' '}
                            </strong>
                            {interview.feedback.areasOfImprovement}
                          </p>
                        )}
                        {interview.feedback.interviewRemarks && (
                          <p>
                            <strong className="font-semibold text-slate-900">Remarks: </strong>
                            {interview.feedback.interviewRemarks}
                          </p>
                        )}
                        <p className="text-[11px] text-slate-500">
                          Submitted {formatDateTime(interview.feedback.submittedAt)}
                        </p>
                      </div>
                    </div>
                  ) : (
                    <p className="mt-2.5 text-xs text-slate-500">
                      No feedback has been submitted for this interview yet.
                    </p>
                  )}
                </section>

                {/* Status Transition Section */}
                <section className="rounded-xl border border-slate-200 p-4">
                  <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Update Interview Status
                  </h3>

                  {statusError && (
                    <div className="mt-3 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
                      <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                      <span>{statusError}</span>
                    </div>
                  )}

                  {allowedStatuses.length === 0 ? (
                    <p className="mt-2.5 text-xs text-slate-600">
                      Interviews in status <strong>{formatEnumLabel(interview.status)}</strong> cannot change status further.
                    </p>
                  ) : (
                    <form onSubmit={handleStatusFormSubmit} className="mt-3 space-y-3">
                      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2">
                        <div>
                          <label className="block text-xs font-medium text-slate-700">
                            Target Status
                          </label>
                          <select
                            value={targetStatus}
                            onChange={(e) => setTargetStatus(e.target.value)}
                            className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                          >
                            {allowedStatuses.map((s) => (
                              <option key={s} value={s}>
                                {formatEnumLabel(s)}
                              </option>
                            ))}
                          </select>
                        </div>
                        <div>
                          <label className="block text-xs font-medium text-slate-700">
                            Remarks (Optional)
                          </label>
                          <input
                            type="text"
                            placeholder="Status update notes..."
                            value={internalRemarks}
                            onChange={(e) => setInternalRemarks(e.target.value)}
                            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                          />
                        </div>
                      </div>
                      <div className="flex justify-end">
                        <button
                          type="submit"
                          disabled={updatingStatus}
                          className="rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
                        >
                          Update Status
                        </button>
                      </div>
                    </form>
                  )}
                </section>
              </>
            ) : null}
          </div>

          <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-slate-50 px-6 py-4">
            <div className="flex flex-wrap items-center gap-2">
              {interview && isInterviewScheduleEditable(interview.status) && (
                <button
                  type="button"
                  onClick={() => onOpenEdit?.(interview)}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                >
                  <Edit3 className="h-3.5 w-3.5" />
                  Reschedule / Edit
                </button>
              )}
              {interview && canInterviewAcceptFeedback(interview.status) && (
                <button
                  type="button"
                  onClick={() => onOpenFeedback?.(interview)}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-blue-300 bg-blue-50 px-3.5 py-2 text-xs font-semibold text-blue-800 hover:bg-blue-100"
                >
                  <Award className="h-3.5 w-3.5" />
                  {interview.feedbackSubmitted ? 'Edit Feedback' : 'Submit Feedback'}
                </button>
              )}
              {interview && onDeleteInterview && (
                <button
                  type="button"
                  onClick={() => onDeleteInterview(interview)}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50"
                >
                  <Trash2 className="h-3.5 w-3.5" />
                  Delete
                </button>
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
        title="Confirm Interview Status Change"
        description={
          interview
            ? `Change status of ${interview.roundName} for ${interview.studentName} from ${formatEnumLabel(
                interview.status
              )} to ${formatEnumLabel(targetStatus)}?`
            : ''
        }
        confirmLabel={`Set ${formatEnumLabel(targetStatus)}`}
        variant={targetStatus === 'CANCELLED' || targetStatus === 'NO_SHOW' ? 'danger' : 'primary'}
        confirmLoading={updatingStatus}
        onConfirm={handleConfirmStatusChange}
        onCancel={() => {
          if (!updatingStatus) setConfirmOpen(false);
        }}
      />
    </>
  );
}

function ScoreBox({ label, value }) {
  return (
    <div className="rounded-lg bg-slate-50 p-2.5">
      <p className="text-[11px] text-slate-500">{label}</p>
      <p className="mt-0.5 text-sm font-bold text-slate-900">{value}</p>
    </div>
  );
}
