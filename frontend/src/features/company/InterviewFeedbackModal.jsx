import { useEffect, useState } from 'react';
import { Award, AlertTriangle, Loader2, X } from 'lucide-react';
import {
  INTERVIEW_RECOMMENDATION_OPTIONS,
  createInitialFeedbackForm,
  validateFeedbackForm,
} from './interviewUtils';

export function InterviewFeedbackModal({
  open,
  interview,
  submitting = false,
  apiError = '',
  apiFieldErrors = {},
  onClose,
  onSubmit,
}) {
  const [form, setForm] = useState(() =>
    createInitialFeedbackForm(interview?.feedback)
  );
  const [clientErrors, setClientErrors] = useState({});
  const [formError, setFormError] = useState('');

  useEffect(() => {
    if (!open || !interview) return;
    setForm(createInitialFeedbackForm(interview.feedback));
    setClientErrors({});
    setFormError('');
  }, [open, interview]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !submitting) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, submitting, onClose]);

  if (!open || !interview) return null;

  const mergedErrors = { ...clientErrors, ...apiFieldErrors };
  const err = (field) => mergedErrors[field];

  const handleChange = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    setClientErrors((prev) => {
      if (!prev[field]) return prev;
      const next = { ...prev };
      delete next[field];
      return next;
    });
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setFormError('');
    const errors = validateFeedbackForm(form);
    if (Object.keys(errors).length > 0) {
      setClientErrors(errors);
      setFormError('Please correct the highlighted evaluation fields.');
      return;
    }

    const payload = {
      technicalRating: Number.parseInt(form.technicalRating, 10),
      communicationRating: Number.parseInt(form.communicationRating, 10),
      problemSolvingRating: Number.parseInt(form.problemSolvingRating, 10),
      overallScore: Number(form.overallScore),
      recommendation: form.recommendation,
      strengths: form.strengths.trim(),
      areasOfImprovement: (form.areasOfImprovement || '').trim()
        ? form.areasOfImprovement.trim()
        : null,
      interviewRemarks: (form.interviewRemarks || '').trim()
        ? form.interviewRemarks.trim()
        : null,
    };

    await onSubmit?.(interview.id, payload);
  };

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="feedback-modal-title"
      onClick={() => {
        if (!submitting) onClose?.();
      }}
    >
      <div
        className="flex max-h-[92vh] w-full max-w-xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
          <div className="flex items-center gap-2.5">
            <Award className="h-5 w-5 text-blue-700" />
            <div>
              <h2 id="feedback-modal-title" className="text-base font-bold text-slate-900">
                Submit Interview Feedback
              </h2>
              <p className="text-xs text-slate-500">
                {interview.studentName} · {interview.roundName} ({interview.jobTitle})
              </p>
            </div>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Close feedback modal"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 space-y-4 overflow-y-auto px-6 py-5" noValidate>
          {(apiError || formError) && (
            <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
              <span>{apiError || formError}</span>
            </div>
          )}

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
            <div>
              <label className="block text-xs font-medium text-slate-700">
                Technical (1-10) <span className="text-red-500">*</span>
              </label>
              <input
                type="number"
                min={1}
                max={10}
                value={form.technicalRating}
                onChange={(e) => handleChange('technicalRating', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('technicalRating') && (
                <p className="mt-1 text-xs text-red-600">{err('technicalRating')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Communication (1-10) <span className="text-red-500">*</span>
              </label>
              <input
                type="number"
                min={1}
                max={10}
                value={form.communicationRating}
                onChange={(e) => handleChange('communicationRating', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('communicationRating') && (
                <p className="mt-1 text-xs text-red-600">{err('communicationRating')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Problem Solving (1-10) <span className="text-red-500">*</span>
              </label>
              <input
                type="number"
                min={1}
                max={10}
                value={form.problemSolvingRating}
                onChange={(e) => handleChange('problemSolvingRating', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('problemSolvingRating') && (
                <p className="mt-1 text-xs text-red-600">{err('problemSolvingRating')}</p>
              )}
            </div>
          </div>

          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
            <div>
              <label className="block text-xs font-medium text-slate-700">
                Overall Score (0 - 100) <span className="text-red-500">*</span>
              </label>
              <input
                type="number"
                step="0.01"
                min={0}
                max={100}
                value={form.overallScore}
                onChange={(e) => handleChange('overallScore', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('overallScore') && (
                <p className="mt-1 text-xs text-red-600">{err('overallScore')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Recommendation <span className="text-red-500">*</span>
              </label>
              <select
                value={form.recommendation}
                onChange={(e) => handleChange('recommendation', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {INTERVIEW_RECOMMENDATION_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
              {err('recommendation') && (
                <p className="mt-1 text-xs text-red-600">{err('recommendation')}</p>
              )}
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">
              Strengths Summary <span className="text-red-500">*</span>
            </label>
            <textarea
              rows={2}
              placeholder="Key technical or analytical strengths demonstrated..."
              value={form.strengths}
              onChange={(e) => handleChange('strengths', e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            />
            {err('strengths') && (
              <p className="mt-1 text-xs text-red-600">{err('strengths')}</p>
            )}
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">
              Areas of Improvement
            </label>
            <textarea
              rows={2}
              placeholder="Optional gaps or improvement notes..."
              value={form.areasOfImprovement}
              onChange={(e) => handleChange('areasOfImprovement', e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            />
            {err('areasOfImprovement') && (
              <p className="mt-1 text-xs text-red-600">{err('areasOfImprovement')}</p>
            )}
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">
              Interview Remarks
            </label>
            <textarea
              rows={2}
              placeholder="Additional interviewer commentary..."
              value={form.interviewRemarks}
              onChange={(e) => handleChange('interviewRemarks', e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            />
            {err('interviewRemarks') && (
              <p className="mt-1 text-xs text-red-600">{err('interviewRemarks')}</p>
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
              Submit Feedback
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
