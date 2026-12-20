import { useEffect, useState } from 'react';
import { Megaphone, AlertTriangle, Loader2, Send, X } from 'lucide-react';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  ANNOUNCEMENT_TYPE_OPTIONS,
  RECIPIENT_ROLE_OPTIONS,
  validateAnnouncementForm,
} from '../notification/notificationUtils';

const INITIAL_FORM = {
  title: '',
  message: '',
  notificationType: 'GENERAL_ANNOUNCEMENT',
  recipientRoles: ['STUDENT'],
  recipientUserIdsText: '',
  actionUrl: '',
};

export function AnnouncementFormModal({
  open,
  submitting = false,
  apiError = '',
  apiFieldErrors = {},
  onClose,
  onSubmit,
}) {
  const [form, setForm] = useState(INITIAL_FORM);
  const [clientErrors, setClientErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [confirmOpen, setConfirmOpen] = useState(false);
  const [pendingPayload, setPendingPayload] = useState(null);

  useEffect(() => {
    if (!open) return;
    setForm(INITIAL_FORM);
    setClientErrors({});
    setFormError('');
    setConfirmOpen(false);
    setPendingPayload(null);
  }, [open]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !confirmOpen && !submitting) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, confirmOpen, submitting, onClose]);

  if (!open) return null;

  const mergedErrors = { ...clientErrors, ...apiFieldErrors };
  const err = (field) => mergedErrors[field];

  const toggleRole = (roleValue) => {
    setForm((prev) => {
      const exists = prev.recipientRoles.includes(roleValue);
      const nextRoles = exists
        ? prev.recipientRoles.filter((r) => r !== roleValue)
        : [...prev.recipientRoles, roleValue];
      return { ...prev, recipientRoles: nextRoles };
    });
    setClientErrors((prev) => {
      const next = { ...prev };
      delete next.recipients;
      delete next.recipientRoles;
      return next;
    });
  };

  const handleFieldChange = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    setClientErrors((prev) => {
      const next = { ...prev };
      delete next[field];
      if (field === 'recipientUserIdsText') {
        delete next.recipientUserIds;
        delete next.recipients;
      }
      return next;
    });
  };

  const handlePreSubmit = (e) => {
    e.preventDefault();
    setFormError('');
    const { errors, parsedUserIds } = validateAnnouncementForm(form);
    if (Object.keys(errors).length > 0) {
      setClientErrors(errors);
      setFormError('Please correct the highlighted announcement fields.');
      return;
    }

    const payload = {
      title: form.title.trim(),
      message: form.message.trim(),
      notificationType: form.notificationType,
      recipientRoles: form.recipientRoles,
      recipientUserIds: parsedUserIds,
      actionUrl: form.actionUrl.trim() ? form.actionUrl.trim() : null,
    };
    setPendingPayload(payload);
    setConfirmOpen(true);
  };

  const handleConfirmedSend = async () => {
    if (!pendingPayload) return;
    await onSubmit?.(pendingPayload);
    setConfirmOpen(false);
  };

  return (
    <>
      <div
        className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
        role="dialog"
        aria-modal="true"
        aria-labelledby="create-announcement-title"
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
              <Megaphone className="h-5 w-5 text-blue-700" />
              <div>
                <h2
                  id="create-announcement-title"
                  className="text-base font-bold text-slate-900"
                >
                  Broadcast Announcement
                </h2>
                <p className="text-xs text-slate-500">
                  Send an announcement immediately to selected roles and/or specific user IDs.
                </p>
              </div>
            </div>
            <button
              type="button"
              disabled={submitting}
              onClick={onClose}
              aria-label="Close announcement modal"
              className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
            >
              <X className="h-5 w-5" />
            </button>
          </div>

          <form onSubmit={handlePreSubmit} className="flex-1 space-y-4 overflow-y-auto px-6 py-5" noValidate>
            {(apiError || formError) && (
              <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <span>{apiError || formError}</span>
              </div>
            )}

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-3">
              <div className="sm:col-span-2">
                <label className="block text-xs font-medium text-slate-700">
                  Announcement Title <span className="text-red-500">*</span>
                </label>
                <input
                  type="text"
                  maxLength={200}
                  placeholder="e.g. Pre-Placement Talk Schedule"
                  value={form.title}
                  onChange={(e) => handleFieldChange('title', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('title') && (
                  <p className="mt-1 text-xs text-red-600">{err('title')}</p>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Notification Type
                </label>
                <select
                  value={form.notificationType}
                  onChange={(e) =>
                    handleFieldChange('notificationType', e.target.value)
                  }
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  {ANNOUNCEMENT_TYPE_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.label}
                    </option>
                  ))}
                </select>
                {err('notificationType') && (
                  <p className="mt-1 text-xs text-red-600">{err('notificationType')}</p>
                )}
              </div>
            </div>

            <div>
              <div className="flex items-center justify-between">
                <label className="block text-xs font-medium text-slate-700">
                  Message <span className="text-red-500">*</span>
                </label>
                <span className="text-[11px] text-slate-400">
                  {form.message.length} / 4000
                </span>
              </div>
              <textarea
                rows={4}
                maxLength={4000}
                placeholder="Write the announcement details for recipients..."
                value={form.message}
                onChange={(e) => handleFieldChange('message', e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
              {err('message') && (
                <p className="mt-1 text-xs text-red-600">{err('message')}</p>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-700">
                Target Recipient Roles
              </label>
              <div className="mt-2 flex flex-wrap gap-3">
                {RECIPIENT_ROLE_OPTIONS.map((opt) => {
                  const checked = form.recipientRoles.includes(opt.value);
                  return (
                    <label
                      key={opt.value}
                      className={`inline-flex cursor-pointer items-center gap-2 rounded-lg border px-3 py-2 text-xs font-semibold transition ${
                        checked
                          ? 'border-blue-600 bg-blue-50 text-blue-800'
                          : 'border-slate-200 bg-white text-slate-700 hover:bg-slate-50'
                      }`}
                    >
                      <input
                        type="checkbox"
                        checked={checked}
                        onChange={() => toggleRole(opt.value)}
                      />
                      {opt.label}
                    </label>
                  );
                })}
              </div>
              {err('recipients') && (
                <p className="mt-1 text-xs text-red-600">{err('recipients')}</p>
              )}
              {err('recipientRoles') && (
                <p className="mt-1 text-xs text-red-600">{err('recipientRoles')}</p>
              )}
            </div>

            <div className="grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Specific Recipient User IDs (Optional)
                </label>
                <input
                  type="text"
                  placeholder="e.g. 2, 5, 11"
                  value={form.recipientUserIdsText}
                  onChange={(e) =>
                    handleFieldChange('recipientUserIdsText', e.target.value)
                  }
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('recipientUserIds') && (
                  <p className="mt-1 text-xs text-red-600">{err('recipientUserIds')}</p>
                )}
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-700">
                  Action URL (Optional)
                </label>
                <input
                  type="text"
                  placeholder="e.g. /student/drives or https://..."
                  value={form.actionUrl}
                  onChange={(e) => handleFieldChange('actionUrl', e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
                {err('actionUrl') && (
                  <p className="mt-1 text-xs text-red-600">{err('actionUrl')}</p>
                )}
              </div>
            </div>

            <div className="flex justify-end gap-2.5 border-t border-slate-200 pt-4">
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
                {submitting ? (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                ) : (
                  <Send className="h-3.5 w-3.5" />
                )}
                Send Announcement
              </button>
            </div>
          </form>
        </div>
      </div>

      <ConfirmDialog
        open={confirmOpen}
        title="Confirm Broadcast Announcement"
        description={`Send announcement "${pendingPayload?.title}" immediately to the selected target audience?`}
        confirmLabel="Yes, Broadcast Now"
        variant="primary"
        confirmLoading={submitting}
        onConfirm={handleConfirmedSend}
        onCancel={() => {
          if (!submitting) setConfirmOpen(false);
        }}
      />
    </>
  );
}
