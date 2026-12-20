import { useEffect, useState } from 'react';
import { Calendar, AlertTriangle, Loader2, X } from 'lucide-react';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  INTERVIEW_MODE_OPTIONS,
  INTERVIEW_TYPE_OPTIONS,
  buildInterviewPayload,
  createEmptyInterviewForm,
  mapInterviewToForm,
  validateInterviewForm,
} from './interviewUtils';

export function InterviewFormModal({
  open,
  mode = 'create',
  initialInterview = null,
  defaultApplicationId = '',
  eligibleApplications = [],
  submitting = false,
  apiError = '',
  apiFieldErrors = {},
  onClose,
  onSubmit,
}) {
  const isEdit = mode === 'edit';
  const [form, setForm] = useState(() =>
    isEdit && initialInterview
      ? mapInterviewToForm(initialInterview)
      : createEmptyInterviewForm(defaultApplicationId)
  );
  const [clientErrors, setClientErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [confirmEditOpen, setConfirmEditOpen] = useState(false);

  useEffect(() => {
    if (!open) return;
    setForm(
      isEdit && initialInterview
        ? mapInterviewToForm(initialInterview)
        : createEmptyInterviewForm(defaultApplicationId)
    );
    setClientErrors({});
    setFormError('');
    setConfirmEditOpen(false);
  }, [open, isEdit, initialInterview, defaultApplicationId]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !confirmEditOpen && !submitting) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, confirmEditOpen, submitting, onClose]);

  if (!open) return null;

  const mergedErrors = { ...clientErrors, ...apiFieldErrors };
  const err = (field) => mergedErrors[field];

  const handleFieldChange = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    setClientErrors((prev) => {
      if (!prev[field]) return prev;
      const next = { ...prev };
      delete next[field];
      return next;
    });
  };

  const handleFormSubmit = async (e) => {
    e.preventDefault();
    setFormError('');

    const errors = validateInterviewForm(form, isEdit);
    if (Object.keys(errors).length > 0) {
      setClientErrors(errors);
      setFormError('Please correct the highlighted schedule fields.');
      return;
    }

    if (isEdit) {
      setConfirmEditOpen(true);
      return;
    }

    await onSubmit?.(buildInterviewPayload(form, false));
  };

  const handleConfirmedEdit = async () => {
    await onSubmit?.(buildInterviewPayload(form, true), initialInterview?.id);
    setConfirmEditOpen(false);
  };

  return (
    <>
      <div
        className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
        role="dialog"
        aria-modal="true"
        aria-labelledby="interview-form-title"
        onClick={() => {
          if (!submitting) onClose?.();
        }}
      >
        <div
          className="flex max-h-[92vh] w-full max-w-2xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
            <div className="flex items-center gap-2.5">
              <Calendar className="h-5 w-5 text-blue-700" />
              <div>
                <h2 id="interview-form-title" className="text-base font-bold text-slate-900">
                  {isEdit ? 'Update / Reschedule Interview' : 'Schedule New Interview'}
                </h2>
                <p className="text-xs text-slate-500">
                  {isEdit && initialInterview
                    ? `${initialInterview.studentName} · ${initialInterview.jobTitle}`
                    : 'Schedule a future interview round for an eligible applicant.'}
                </p>
              </div>
            </div>
            <button
              type="button"
              disabled={submitting}
              onClick={onClose}
              aria-label="Close interview form"
              className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            >
              <X className="h-5 w-5" />
            </button>
          </div>

          <form onSubmit={handleFormSubmit} className="flex-1 space-y-4 overflow-y-auto px-6 py-5" noValidate>
            {(apiError || formError) && (
              <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <span>{apiError || formError}</span>
              </div>
            )}

            {!isEdit && (
              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Applicant <span className="text-red-500">*</span>
                </label>
                <select
                  value={form.applicationId}
                  onChange={(e) => handleFieldChange('applicationId', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  <option value="">Select eligible applicant...</option>
                  {eligibleApplications.map((app) => (
                    <option key={app.id} value={app.id}>
                      {app.studentName} — {app.jobTitle} ({app.status}) [App #{app.id}]
                    </option>
                  ))}
                </select>
                {eligibleApplications.length === 0 && (
                  <p className="mt-1 text-xs text-amber-700">
                    No applications currently in APPLIED, UNDER_REVIEW, or SHORTLISTED status were found.
                  </p>
                )}
                {err('applicationId') && (
                  <p className="mt-1 text-xs text-red-600">{err('applicationId')}</p>
                )}
              </div>
            )}

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Round Name <span className="text-red-500">*</span>
                </label>
                <input
                  type="text"
                  placeholder="e.g. Technical Round 1"
                  value={form.roundName}
                  onChange={(e) => handleFieldChange('roundName', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('roundName') && (
                  <p className="mt-1 text-xs text-red-600">{err('roundName')}</p>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Round Number <span className="text-red-500">*</span>
                </label>
                <input
                  type="number"
                  min={1}
                  max={20}
                  value={form.roundNumber}
                  onChange={(e) => handleFieldChange('roundNumber', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('roundNumber') && (
                  <p className="mt-1 text-xs text-red-600">{err('roundNumber')}</p>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Interview Type <span className="text-red-500">*</span>
                </label>
                <select
                  value={form.interviewType}
                  onChange={(e) => handleFieldChange('interviewType', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  {INTERVIEW_TYPE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
                {err('interviewType') && (
                  <p className="mt-1 text-xs text-red-600">{err('interviewType')}</p>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Interview Mode <span className="text-red-500">*</span>
                </label>
                <select
                  value={form.interviewMode}
                  onChange={(e) => handleFieldChange('interviewMode', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  {INTERVIEW_MODE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
                {err('interviewMode') && (
                  <p className="mt-1 text-xs text-red-600">{err('interviewMode')}</p>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Scheduled Date & Time <span className="text-red-500">*</span>
                </label>
                <input
                  type="datetime-local"
                  value={form.scheduledAt}
                  onChange={(e) => handleFieldChange('scheduledAt', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('scheduledAt') && (
                  <p className="mt-1 text-xs text-red-600">{err('scheduledAt')}</p>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Duration (Minutes) <span className="text-red-500">*</span>
                </label>
                <input
                  type="number"
                  min={1}
                  max={240}
                  value={form.durationMinutes}
                  onChange={(e) => handleFieldChange('durationMinutes', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('durationMinutes') && (
                  <p className="mt-1 text-xs text-red-600">{err('durationMinutes')}</p>
                )}
              </div>
            </div>

            {form.interviewMode === 'ONLINE' ? (
              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Meeting Link <span className="text-red-500">*</span>
                </label>
                <input
                  type="url"
                  placeholder="https://meet.google.com/..."
                  value={form.meetingLink}
                  onChange={(e) => handleFieldChange('meetingLink', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('meetingLink') && (
                  <p className="mt-1 text-xs text-red-600">{err('meetingLink')}</p>
                )}
              </div>
            ) : (
              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Interview Venue / Location <span className="text-red-500">*</span>
                </label>
                <input
                  type="text"
                  placeholder="e.g. Placement Block Room 204"
                  value={form.interviewLocation}
                  onChange={(e) => handleFieldChange('interviewLocation', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('interviewLocation') && (
                  <p className="mt-1 text-xs text-red-600">{err('interviewLocation')}</p>
                )}
              </div>
            )}

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Interviewer Name <span className="text-red-500">*</span>
                </label>
                <input
                  type="text"
                  placeholder="e.g. Vikram Mehta"
                  value={form.interviewerName}
                  onChange={(e) => handleFieldChange('interviewerName', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('interviewerName') && (
                  <p className="mt-1 text-xs text-red-600">{err('interviewerName')}</p>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Interviewer Email <span className="text-red-500">*</span>
                </label>
                <input
                  type="email"
                  placeholder="interviewer@company.com"
                  value={form.interviewerEmail}
                  onChange={(e) => handleFieldChange('interviewerEmail', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('interviewerEmail') && (
                  <p className="mt-1 text-xs text-red-600">{err('interviewerEmail')}</p>
                )}
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Internal Remarks (Confidential)
              </label>
              <textarea
                rows={2}
                placeholder="Instructions or notes visible only to recruiters and Placement Admin..."
                value={form.internalRemarks}
                onChange={(e) => handleFieldChange('internalRemarks', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('internalRemarks') && (
                <p className="mt-1 text-xs text-red-600">{err('internalRemarks')}</p>
              )}
            </div>

            <div className="flex items-center justify-end gap-2.5 border-t border-slate-200 pt-4">
              <button
                type="button"
                disabled={submitting}
                onClick={onClose}
                className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                Cancel
              </button>
              <button
                type="submit"
                disabled={submitting}
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
              >
                {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
                {isEdit ? 'Save Changes' : 'Schedule Interview'}
              </button>
            </div>
          </form>
        </div>
      </div>

      <ConfirmDialog
        open={confirmEditOpen}
        title="Confirm Interview Schedule Update"
        description="Save these updated schedule details? Changing the scheduled time will mark the interview as Rescheduled and notify the candidate."
        confirmLabel="Confirm Update"
        variant="primary"
        confirmLoading={submitting}
        onConfirm={handleConfirmedEdit}
        onCancel={() => {
          if (!submitting) setConfirmEditOpen(false);
        }}
      />
    </>
  );
}
