import { useEffect, useRef, useState } from 'react';
import {
  Award,
  IndianRupee,
  CalendarClock,
  FileText,
  Upload,
  Download,
  Send,
  RotateCcw,
  Edit3,
  Trash2,
  AlertTriangle,
  Loader2,
  X,
} from 'lucide-react';
import { StatusBadge } from '../../components/common/StatusBadge';
import { formatDate, formatDateTime, formatEnumLabel } from '../placement/driveFormatters';
import {
  MAX_RESUME_SIZE_LABEL,
  formatFileSize,
  validatePdfFile,
} from '../resume/resumeUtils';
import {
  canModifyOfferLetter,
  canReleaseOffer,
  canWithdrawOffer,
  formatInrAmount,
  isOfferEditable,
} from './offerUtils';

export function OfferDetailsModal({
  open,
  loading,
  error,
  offer,
  busyAction = '',
  letterUploadProgress = 0,
  letterError = '',
  readOnly = false,
  onClose,
  onRetry,
  onEditDraft,
  onRequestRelease,
  onRequestWithdraw,
  onUploadOfferLetter,
  onDownloadOfferLetter,
  onDeleteDraft,
}) {
  const fileInputRef = useRef(null);
  const [selectedPdf, setSelectedPdf] = useState(null);
  const [validationError, setValidationError] = useState('');

  useEffect(() => {
    setSelectedPdf(null);
    setValidationError('');
  }, [offer?.id, open]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !busyAction) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, busyAction, onClose]);

  if (!open) return null;

  const handleFileChange = async (event) => {
    const file = event.target.files?.[0] || null;
    event.target.value = '';
    setValidationError('');

    if (!file) {
      setSelectedPdf(null);
      return;
    }

    const validation = await validatePdfFile(file);
    if (!validation.valid) {
      setSelectedPdf(null);
      setValidationError(validation.error);
      return;
    }

    setSelectedPdf(file);
  };

  const handleUploadClick = async () => {
    if (!offer || !selectedPdf || busyAction) return;
    const succeeded = await onUploadOfferLetter?.(offer.id, selectedPdf);
    if (succeeded) {
      setSelectedPdf(null);
    }
  };

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="offer-details-title"
      onClick={() => {
        if (!busyAction) onClose?.();
      }}
    >
      <div
        className="flex max-h-[92vh] w-full max-w-3xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
          <div className="min-w-0">
            <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
              Placement Offer Details
            </p>
            <h2
              id="offer-details-title"
              className="mt-0.5 truncate text-lg font-bold text-slate-900"
            >
              {offer ? `${offer.jobTitle} — ${offer.studentName}` : 'Loading offer...'}
            </h2>
            {offer && (
              <p className="mt-0.5 text-xs text-slate-600">
                {offer.studentEmail} · Roll: {offer.enrollmentNumber || 'N/A'} · Drive #
                {offer.driveId}
              </p>
            )}
          </div>
          <div className="flex items-center gap-2">
            {offer?.status && <StatusBadge status={offer.status} />}
            <button
              type="button"
              disabled={Boolean(busyAction)}
              onClick={onClose}
              aria-label="Close offer details"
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
              <div className="h-28 rounded-lg bg-slate-100" />
            </div>
          ) : error ? (
            <div className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
              <div className="flex items-start gap-2.5">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <div>
                  <p className="font-semibold">Unable to Load Offer</p>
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
          ) : offer ? (
            <>
              {/* Compensation */}
              <section className="rounded-xl border border-slate-200 p-4">
                <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <IndianRupee className="h-3.5 w-3.5 text-blue-700" />
                  Compensation & Role Summary
                </h3>
                <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-3">
                  <div>
                    <dt className="text-xs text-slate-500">CTC</dt>
                    <dd className="mt-0.5 font-bold text-slate-900">
                      {offer.ctcLpa} LPA
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Employment Type</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {formatEnumLabel(offer.employmentType)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Work Location</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {offer.workLocation}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Base Salary</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {formatInrAmount(offer.baseSalary)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Joining Bonus</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {formatInrAmount(offer.joiningBonus)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Performance Bonus</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {formatInrAmount(offer.performanceBonus)}
                    </dd>
                  </div>
                </dl>
                {offer.otherCompensationDetails && (
                  <p className="mt-3 border-t border-slate-100 pt-2.5 text-xs text-slate-700">
                    <strong className="font-semibold text-slate-900">
                      Other Compensation:{' '}
                    </strong>
                    {offer.otherCompensationDetails}
                  </p>
                )}
              </section>

              {/* Dates & Candidate Response */}
              <section className="rounded-xl border border-slate-200 p-4">
                <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                  <CalendarClock className="h-3.5 w-3.5 text-blue-700" />
                  Dates & Response Status
                </h3>
                <dl className="mt-3 grid grid-cols-1 gap-3 text-sm sm:grid-cols-3">
                  <div>
                    <dt className="text-xs text-slate-500">Offer Release Date</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {offer.offerReleaseDate
                        ? formatDateTime(offer.offerReleaseDate)
                        : 'Not released yet'}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Offer Expiry Deadline</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {formatDateTime(offer.offerExpiryDate)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Expected Joining Date</dt>
                    <dd className="mt-0.5 font-medium text-slate-900">
                      {formatDate(offer.expectedJoiningDate)}
                    </dd>
                  </div>
                  <div>
                    <dt className="text-xs text-slate-500">Student Placement Status</dt>
                    <dd className="mt-1">
                      <StatusBadge status={offer.studentPlacementStatus} />
                    </dd>
                  </div>
                  {offer.respondedAt && (
                    <div>
                      <dt className="text-xs text-slate-500">Student Responded On</dt>
                      <dd className="mt-0.5 font-medium text-slate-900">
                        {formatDateTime(offer.respondedAt)}
                      </dd>
                    </div>
                  )}
                  {offer.withdrawnAt && (
                    <div>
                      <dt className="text-xs text-slate-500">Withdrawn On</dt>
                      <dd className="mt-0.5 font-medium text-slate-900">
                        {formatDateTime(offer.withdrawnAt)}
                      </dd>
                    </div>
                  )}
                </dl>

                {(offer.recruiterRemarks || offer.studentResponseRemarks) && (
                  <div className="mt-3 space-y-1.5 border-t border-slate-100 pt-2.5 text-xs text-slate-700">
                    {offer.recruiterRemarks && (
                      <p>
                        <strong className="font-semibold text-slate-900">
                          Recruiter Remarks:{' '}
                        </strong>
                        {offer.recruiterRemarks}
                      </p>
                    )}
                    {offer.studentResponseRemarks && (
                      <p>
                        <strong className="font-semibold text-slate-900">
                          Student Response Notes:{' '}
                        </strong>
                        {offer.studentResponseRemarks}
                      </p>
                    )}
                  </div>
                )}
              </section>

              {/* Offer Letter Management */}
              <section className="rounded-xl border border-slate-200 p-4">
                <div className="flex flex-wrap items-center justify-between gap-2">
                  <h3 className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
                    <FileText className="h-3.5 w-3.5 text-blue-700" />
                    Offer Letter PDF
                  </h3>
                  {offer.offerLetterAvailable && (
                    <button
                      type="button"
                      disabled={Boolean(busyAction)}
                      onClick={() => onDownloadOfferLetter?.(offer)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                    >
                      {busyAction === 'download' ? (
                        <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      ) : (
                        <Download className="h-3.5 w-3.5" />
                      )}
                      Download PDF
                    </button>
                  )}
                </div>

                <p className="mt-2 text-sm text-slate-800">
                  {offer.offerLetterAvailable ? (
                    <>
                      Uploaded:{' '}
                      <strong>{offer.offerLetterOriginalFilename}</strong> (
                      {formatFileSize(offer.offerLetterFileSize)})
                    </>
                  ) : (
                    <span className="text-slate-500">
                      No offer letter PDF uploaded yet.
                    </span>
                  )}
                </p>

                {!readOnly && canModifyOfferLetter(offer.status) && (
                  <div className="mt-3 space-y-2.5 border-t border-slate-100 pt-3">
                    <input
                      ref={fileInputRef}
                      type="file"
                      accept=".pdf,application/pdf"
                      onChange={handleFileChange}
                      className="hidden"
                      disabled={Boolean(busyAction)}
                    />

                    {(validationError || letterError) && (
                      <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2 text-xs text-red-800">
                        <AlertTriangle className="mt-0.5 h-3.5 w-3.5 shrink-0 text-red-600" />
                        <span>{validationError || letterError}</span>
                      </div>
                    )}

                    <div className="flex flex-wrap items-center gap-2">
                      <button
                        type="button"
                        disabled={Boolean(busyAction)}
                        onClick={() => fileInputRef.current?.click()}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                      >
                        <Upload className="h-3.5 w-3.5" />
                        {offer.offerLetterAvailable
                          ? 'Choose Replacement PDF'
                          : 'Choose Offer Letter PDF'}
                      </button>

                      {selectedPdf && (
                        <>
                          <span className="text-xs text-slate-600">
                            {selectedPdf.name} ({formatFileSize(selectedPdf.size)})
                          </span>
                          <button
                            type="button"
                            disabled={Boolean(busyAction)}
                            onClick={handleUploadClick}
                            className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-3 py-1.5 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
                          >
                            {busyAction === 'upload' ? (
                              <>
                                <Loader2 className="h-3.5 w-3.5 animate-spin" />
                                Uploading {letterUploadProgress}%
                              </>
                            ) : (
                              'Upload Offer Letter'
                            )}
                          </button>
                        </>
                      )}

                      <span className="text-[11px] text-slate-500">
                        PDF only · Max {MAX_RESUME_SIZE_LABEL}
                      </span>
                    </div>
                  </div>
                )}
              </section>
            </>
          ) : null}
        </div>

        <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-slate-50 px-6 py-4">
          <div className="flex flex-wrap items-center gap-2">
            {!readOnly && offer && isOfferEditable(offer.status) && onEditDraft && (
              <button
                type="button"
                disabled={Boolean(busyAction)}
                onClick={() => onEditDraft(offer)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
              >
                <Edit3 className="h-3.5 w-3.5" />
                Edit Draft
              </button>
            )}
            {!readOnly && offer && canReleaseOffer(offer.status) && onRequestRelease && (
              <button
                type="button"
                disabled={Boolean(busyAction)}
                onClick={() => onRequestRelease(offer)}
                className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-emerald-800 disabled:opacity-50"
              >
                <Send className="h-3.5 w-3.5" />
                Release Offer
              </button>
            )}
            {!readOnly && offer && canWithdrawOffer(offer.status) && onRequestWithdraw && (
              <button
                type="button"
                disabled={Boolean(busyAction)}
                onClick={() => onRequestWithdraw(offer)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50 disabled:opacity-50"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Withdraw Offer
              </button>
            )}
            {!readOnly && offer && isOfferEditable(offer.status) && onDeleteDraft && (
              <button
                type="button"
                disabled={Boolean(busyAction)}
                onClick={() => onDeleteDraft(offer)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50 disabled:opacity-50"
              >
                <Trash2 className="h-3.5 w-3.5" />
                Delete Draft
              </button>
            )}
          </div>
          <button
            type="button"
            disabled={Boolean(busyAction)}
            onClick={onClose}
            className="rounded-lg bg-slate-900 px-4 py-2 text-xs font-semibold text-white hover:bg-slate-800"
          >
            Close
          </button>
        </div>
      </div>
    </div>
  );
}
