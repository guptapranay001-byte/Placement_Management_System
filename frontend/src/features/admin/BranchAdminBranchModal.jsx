import { useEffect, useState } from 'react';
import { AlertTriangle, GitBranch, Loader2, X } from 'lucide-react';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import { FOUNDATION_BRANCH_OPTIONS } from './branchAdminUtils';

export function BranchAdminBranchModal({
  open,
  targetAdmin = null,
  submitting = false,
  apiError = '',
  onClose,
  onConfirmBranchChange,
}) {
  const [selectedBranch, setSelectedBranch] = useState('IT');
  const [confirmOpen, setConfirmOpen] = useState(false);

  useEffect(() => {
    if (!open) return;
    setSelectedBranch(targetAdmin?.branch || 'IT');
    setConfirmOpen(false);
  }, [open, targetAdmin]);

  if (!open || !targetAdmin) return null;

  const isSameBranch = selectedBranch === targetAdmin.branch;

  const handleReviewSubmit = (event) => {
    event.preventDefault();
    if (isSameBranch) {
      onConfirmBranchChange?.(targetAdmin.id, selectedBranch);
      return;
    }
    setConfirmOpen(true);
  };

  return (
    <>
      <div
        className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
        role="dialog"
        aria-modal="true"
        aria-labelledby="reassign-branch-title"
        onClick={() => {
          if (!submitting && !confirmOpen) onClose?.();
        }}
      >
        <div
          className="w-full max-w-md rounded-xl border border-slate-200 bg-white shadow-xl"
          onClick={(e) => e.stopPropagation()}
        >
          <div className="flex items-start justify-between border-b border-slate-200 px-6 py-4">
            <div className="flex items-center gap-3">
              <div className="flex h-10 w-10 items-center justify-center rounded-lg border border-indigo-200 bg-indigo-50 text-indigo-700">
                <GitBranch className="h-5 w-5" />
              </div>
              <div>
                <h2 id="reassign-branch-title" className="text-base font-bold text-slate-900">
                  Change Assigned Branch
                </h2>
                <p className="text-xs text-slate-500">
                  {targetAdmin.fullName} ({targetAdmin.email})
                </p>
              </div>
            </div>
            <button
              type="button"
              disabled={submitting}
              onClick={onClose}
              aria-label="Close modal"
              className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700"
            >
              <X className="h-4 w-4" />
            </button>
          </div>

          <form onSubmit={handleReviewSubmit} className="space-y-4 px-6 py-5">
            {apiError && (
              <div
                role="alert"
                className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-700"
              >
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <span>{apiError}</span>
              </div>
            )}

            <div className="rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs text-slate-700">
              Current branch: <strong className="text-slate-900">{targetAdmin.branch || 'N/A'}</strong>
            </div>

            <div>
              <label htmlFor="reassign-branch-select" className="block text-xs font-semibold text-slate-700">
                New Department Branch
              </label>
              <select
                id="reassign-branch-select"
                value={selectedBranch}
                onChange={(e) => setSelectedBranch(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {FOUNDATION_BRANCH_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div className="flex items-center justify-end gap-2.5 border-t border-slate-100 pt-4">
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
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:bg-blue-400"
              >
                {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
                {isSameBranch ? 'Keep Current Branch' : 'Review Reassignment'}
              </button>
            </div>
          </form>
        </div>
      </div>

      <ConfirmDialog
        open={confirmOpen}
        variant="primary"
        title={`Reassign branch to ${selectedBranch}?`}
        description={`${targetAdmin.fullName} will switch from ${targetAdmin.branch || 'N/A'} to ${selectedBranch}, and active refresh tokens will be revoked immediately.`}
        confirmLabel="Confirm Reassignment"
        confirmLoading={submitting}
        onCancel={() => setConfirmOpen(false)}
        onConfirm={async () => {
          await onConfirmBranchChange?.(targetAdmin.id, selectedBranch);
          setConfirmOpen(false);
        }}
      />
    </>
  );
}
