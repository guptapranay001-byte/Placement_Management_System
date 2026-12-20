import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Award,
  IndianRupee,
  CalendarClock,
  CheckCircle2,
  XCircle,
  Download,
  Eye,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  AlertTriangle,
  ArrowRight,
  X,
} from 'lucide-react';
import { offerService } from '../../services/offerService';
import { parseApiError, parseBlobApiError } from '../../utils/apiError';
import {
  formatDate,
  formatDateTime,
  formatEnumLabel,
} from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  extractDownloadFilename,
  triggerBlobDownload,
} from '../../features/resume/resumeUtils';
import { formatInrAmount } from '../../features/company/offerUtils';

const PAGE_SIZE = 10;

const STUDENT_OFFER_STATUS_OPTIONS = [
  { value: '', label: 'All Offers' },
  { value: 'PENDING', label: 'Pending Response' },
  { value: 'ACCEPTED', label: 'Accepted' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'EXPIRED', label: 'Expired' },
  { value: 'WITHDRAWN', label: 'Withdrawn' },
];

export default function MyOffers() {
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [profileMissing, setProfileMissing] = useState(false);
  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const [pagedOffers, setPagedOffers] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  // Details modal
  const [detailOpen, setDetailOpen] = useState(false);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [detailData, setDetailData] = useState(null);

  // Accept / Reject confirmation modal state
  const [decisionModal, setDecisionModal] = useState(null); // { offer, decision: 'accept' | 'reject' }
  const [responseRemarks, setResponseRemarks] = useState('');
  const [submittingDecision, setSubmittingDecision] = useState(false);
  const [downloadingOfferId, setDownloadingOfferId] = useState(null);

  const loadOffers = useCallback(async () => {
    setLoading(true);
    setError('');
    setProfileMissing(false);

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'offerReleaseDate,desc',
    };
    if (statusFilter) params.status = statusFilter;

    try {
      const response = await offerService.getMyOffers(params);
      setPagedOffers(
        response || {
          content: [],
          page: 0,
          size: PAGE_SIZE,
          totalElements: 0,
          totalPages: 0,
          last: true,
        }
      );
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load your placement offers');
      if (parsed.status === 404) {
        setProfileMissing(true);
      } else {
        setError(parsed.message);
      }
      setPagedOffers((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [statusFilter, page]);

  useEffect(() => {
    loadOffers();
  }, [loadOffers]);

  useEffect(() => {
    if (!detailOpen) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !decisionModal && !submittingDecision) {
        setDetailOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [detailOpen, decisionModal, submittingDecision]);

  const handleOpenDetails = async (offerId) => {
    setDetailOpen(true);
    setDetailLoading(true);
    setDetailError('');
    setDetailData(null);
    try {
      const details = await offerService.getMyOfferById(offerId);
      setDetailData(details);
    } catch (err) {
      setDetailError(parseApiError(err, 'Unable to load offer details').message);
    } finally {
      setDetailLoading(false);
    }
  };

  const openDecisionConfirm = (offer, decision) => {
    setResponseRemarks('');
    setActionError('');
    setDecisionModal({ offer, decision });
  };

  const handleConfirmDecision = async () => {
    if (!decisionModal) return;
    const { offer, decision } = decisionModal;
    setSubmittingDecision(true);
    setActionError('');
    setActionSuccess('');

    const payload = responseRemarks.trim()
      ? { responseRemarks: responseRemarks.trim() }
      : {};

    try {
      const updated =
        decision === 'accept'
          ? await offerService.acceptMyOffer(offer.id, payload)
          : await offerService.rejectMyOffer(offer.id, payload);

      setDecisionModal(null);
      if (detailOpen && detailData?.id === offer.id) {
        setDetailData(updated);
      }
      setActionSuccess(
        decision === 'accept'
          ? `Accepted offer from ${offer.companyName} (${offer.jobTitle}).`
          : `Rejected offer from ${offer.companyName} (${offer.jobTitle}).`
      );
      await loadOffers();
    } catch (err) {
      setActionError(parseApiError(err, `Unable to ${decision} offer`).message);
      setDecisionModal(null);
    } finally {
      setSubmittingDecision(false);
    }
  };

  const handleDownloadLetter = async (offer) => {
    setDownloadingOfferId(offer.id);
    setActionError('');
    try {
      const response = await offerService.downloadMyOfferLetter(offer.id);
      const filename = extractDownloadFilename(
        response.headers,
        offer.offerLetterOriginalFilename || `offer-${offer.id}.pdf`
      );
      triggerBlobDownload(response.data, filename);
    } catch (err) {
      const parsed = await parseBlobApiError(err, 'Unable to download offer letter');
      setActionError(parsed.message);
    } finally {
      setDownloadingOfferId(null);
    }
  };

  const isExpiredTimestamp = (expiryDate) => {
    if (!expiryDate) return false;
    const parsed = new Date(expiryDate);
    return !Number.isNaN(parsed.getTime()) && Date.now() >= parsed.getTime();
  };

  if (profileMissing) {
    return (
      <div className="mx-auto max-w-3xl rounded-xl border border-amber-200 bg-white p-8 shadow-sm">
        <span className="inline-block rounded-full bg-amber-50 px-3 py-1 text-xs font-semibold uppercase tracking-wide text-amber-800">
          Student Profile Required
        </span>
        <h1 className="mt-3 text-2xl font-bold text-slate-900">
          Complete Your Profile to View Offers
        </h1>
        <p className="mt-2 text-sm text-slate-600">
          Create your student profile before participating in drives and responding to offers.
        </p>
        <Link
          to="/student/profile"
          className="mt-6 inline-flex items-center gap-2 rounded-lg bg-blue-700 px-5 py-2.5 text-sm font-semibold text-white hover:bg-blue-800"
        >
          Go to My Profile
          <ArrowRight className="h-4 w-4" />
        </Link>
      </div>
    );
  }

  const offers = pagedOffers.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Award className="h-5 w-5 text-emerald-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">My Offers</h1>
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Review released placement offers, download official offer letters, and respond before expiry deadlines.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <label htmlFor="student-offer-status" className="text-xs font-medium text-slate-600">
              Filter:
            </label>
            <select
              id="student-offer-status"
              value={statusFilter}
              onChange={(e) => {
                setPage(0);
                setStatusFilter(e.target.value);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-medium text-slate-800 focus:border-blue-600 focus:outline-none"
            >
              {STUDENT_OFFER_STATUS_OPTIONS.map((opt) => (
                <option key={opt.value || 'ALL'} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
            {statusFilter && (
              <button
                type="button"
                onClick={() => {
                  setPage(0);
                  setStatusFilter('');
                }}
                className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Reset
              </button>
            )}
          </div>
        </div>
      </header>

      {actionSuccess && (
        <div className="flex items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
          <span className="flex items-center gap-2">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
            {actionSuccess}
          </span>
          <button
            type="button"
            onClick={() => setActionSuccess('')}
            className="text-xs font-semibold text-emerald-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {actionError && (
        <div
          role="alert"
          className="flex items-center justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"
        >
          <span className="flex items-center gap-2">
            <AlertTriangle className="h-4 w-4 shrink-0 text-red-600" />
            {actionError}
          </span>
          <button
            type="button"
            onClick={() => setActionError('')}
            className="text-xs font-semibold text-red-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {error && (
        <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          {error}
        </div>
      )}

      {loading ? (
        <div className="animate-pulse space-y-3">
          {[1, 2, 3].map((i) => (
            <div key={i} className="h-32 rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : offers.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white p-10 text-center">
          <Award className="mx-auto h-8 w-8 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Offers Found
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            Released placement offers from recruiters will appear here for your response.
          </p>
          <Link
            to="/student/drives"
            className="mt-5 inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
          >
            Browse Open Drives
          </Link>
        </div>
      ) : (
        <div className="space-y-4">
          {offers.map((offer) => {
            const pastExpiry = isExpiredTimestamp(offer.offerExpiryDate);
            const canRespond = offer.status === 'PENDING' && !pastExpiry;

            return (
              <article
                key={offer.id}
                className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
              >
                <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                  <div className="space-y-2">
                    <div className="flex flex-wrap items-center gap-2.5">
                      <h2 className="text-base font-bold text-slate-900">
                        {offer.companyName} — {offer.jobTitle}
                      </h2>
                      <StatusBadge status={pastExpiry && offer.status === 'PENDING' ? 'EXPIRED' : offer.status} />
                    </div>

                    <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-slate-600">
                      <span className="inline-flex items-center gap-1 font-semibold text-emerald-700">
                        <IndianRupee className="h-3.5 w-3.5" />
                        {Number(offer.ctcLpa || 0).toFixed(2)} LPA
                      </span>
                      <span>{formatEnumLabel(offer.employmentType)}</span>
                      {offer.workLocation && <span>Location: {offer.workLocation}</span>}
                      <span className="inline-flex items-center gap-1">
                        <CalendarClock className="h-3.5 w-3.5 text-slate-400" />
                        Expires: {formatDateTime(offer.offerExpiryDate)}
                      </span>
                    </div>
                  </div>

                  <div className="flex flex-wrap items-center gap-2">
                    <button
                      type="button"
                      onClick={() => handleOpenDetails(offer.id)}
                      className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                    >
                      <Eye className="h-3.5 w-3.5" />
                      Details
                    </button>

                    {offer.offerLetterAvailable && (
                      <button
                        type="button"
                        disabled={downloadingOfferId === offer.id}
                        onClick={() => handleDownloadLetter(offer)}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                      >
                        <Download className="h-3.5 w-3.5" />
                        {downloadingOfferId === offer.id ? 'Downloading...' : 'Offer Letter'}
                      </button>
                    )}

                    {canRespond && (
                      <>
                        <button
                          type="button"
                          onClick={() => openDecisionConfirm(offer, 'accept')}
                          className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-emerald-700"
                        >
                          <CheckCircle2 className="h-3.5 w-3.5" />
                          Accept
                        </button>
                        <button
                          type="button"
                          onClick={() => openDecisionConfirm(offer, 'reject')}
                          className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50"
                        >
                          <XCircle className="h-3.5 w-3.5" />
                          Reject
                        </button>
                      </>
                    )}
                  </div>
                </div>
              </article>
            );
          })}

          {pagedOffers.totalPages > 1 && (
            <div className="flex flex-col gap-3 rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-xs text-slate-600 sm:flex-row sm:items-center sm:justify-between">
              <span>
                Page {(pagedOffers.page ?? 0) + 1} of {pagedOffers.totalPages} ·{' '}
                {pagedOffers.totalElements} offers
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={(pagedOffers.page ?? 0) === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Prev
                </button>
                <button
                  type="button"
                  disabled={Boolean(pagedOffers.last)}
                  onClick={() => setPage((p) => p + 1)}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          )}
        </div>
      )}

      {/* Offer Detail Modal */}
      {detailOpen && (
        <div
          className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
          role="dialog"
          aria-modal="true"
          aria-labelledby="student-offer-detail-title"
          onClick={() => setDetailOpen(false)}
        >
          <div
            className="flex max-h-[90vh] w-full max-w-2xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
              <div>
                <p className="text-xs font-semibold uppercase tracking-wide text-emerald-700">
                  Offer Details
                </p>
                <h2
                  id="student-offer-detail-title"
                  className="mt-0.5 text-base font-bold text-slate-900"
                >
                  {detailData ? `${detailData.companyName} — ${detailData.jobTitle}` : 'Loading...'}
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setDetailOpen(false)}
                aria-label="Close offer details"
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="flex-1 space-y-4 overflow-y-auto px-6 py-5 text-sm">
              {detailLoading ? (
                <div className="animate-pulse space-y-3">
                  <div className="h-8 w-1/2 rounded bg-slate-100" />
                  <div className="h-28 rounded-lg bg-slate-100" />
                </div>
              ) : detailError ? (
                <div role="alert" className="rounded-lg border border-red-200 bg-red-50 p-4 text-xs text-red-700">
                  {detailError}
                </div>
              ) : detailData ? (
                <>
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge
                      status={
                        isExpiredTimestamp(detailData.offerExpiryDate) &&
                        detailData.status === 'PENDING'
                          ? 'EXPIRED'
                          : detailData.status
                      }
                    />
                    <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700">
                      {formatEnumLabel(detailData.employmentType)}
                    </span>
                    {detailData.workLocation && (
                      <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-medium text-blue-700">
                        {detailData.workLocation}
                      </span>
                    )}
                  </div>

                  <dl className="grid grid-cols-1 gap-3 rounded-xl border border-slate-200 bg-slate-50/70 p-4 text-xs sm:grid-cols-2">
                    <div>
                      <dt className="text-slate-500">Total CTC</dt>
                      <dd className="mt-0.5 font-bold text-emerald-700">
                        {Number(detailData.ctcLpa || 0).toFixed(2)} LPA
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Base Salary</dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {formatInrAmount(detailData.baseSalary)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Joining Bonus</dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {formatInrAmount(detailData.joiningBonus)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Performance Bonus</dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {formatInrAmount(detailData.performanceBonus)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Released On</dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {formatDateTime(detailData.offerReleaseDate)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Offer Expiry Deadline</dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {formatDateTime(detailData.offerExpiryDate)}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Expected Joining Date</dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {formatDate(detailData.expectedJoiningDate)}
                      </dd>
                    </div>
                    {detailData.respondedAt && (
                      <div>
                        <dt className="text-slate-500">Responded At</dt>
                        <dd className="mt-0.5 font-semibold text-slate-900">
                          {formatDateTime(detailData.respondedAt)}
                        </dd>
                      </div>
                    )}
                  </dl>

                  {detailData.otherCompensationDetails && (
                    <div className="rounded-lg border border-slate-200 p-3 text-xs text-slate-700">
                      <p className="font-semibold text-slate-900">Other Compensation Details</p>
                      <p className="mt-1 whitespace-pre-line">{detailData.otherCompensationDetails}</p>
                    </div>
                  )}

                  {detailData.recruiterRemarks && (
                    <div className="rounded-lg border border-slate-200 p-3 text-xs text-slate-700">
                      <p className="font-semibold text-slate-900">Recruiter Remarks</p>
                      <p className="mt-1 whitespace-pre-line">{detailData.recruiterRemarks}</p>
                    </div>
                  )}

                  {detailData.studentResponseRemarks && (
                    <div className="rounded-lg border border-blue-200 bg-blue-50/50 p-3 text-xs text-slate-700">
                      <p className="font-semibold text-slate-900">Your Response Remarks</p>
                      <p className="mt-1 whitespace-pre-line">{detailData.studentResponseRemarks}</p>
                    </div>
                  )}
                </>
              ) : null}
            </div>

            <div className="flex flex-wrap items-center justify-between gap-2 border-t border-slate-200 bg-slate-50 px-6 py-3">
              <div className="flex flex-wrap items-center gap-2">
                {detailData?.offerLetterAvailable && (
                  <button
                    type="button"
                    disabled={downloadingOfferId === detailData.id}
                    onClick={() => handleDownloadLetter(detailData)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100"
                  >
                    <Download className="h-3.5 w-3.5" />
                    Download Offer Letter
                  </button>
                )}
                {detailData?.status === 'PENDING' &&
                  !isExpiredTimestamp(detailData.offerExpiryDate) && (
                    <>
                      <button
                        type="button"
                        onClick={() => openDecisionConfirm(detailData, 'accept')}
                        className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-600 px-3.5 py-2 text-xs font-semibold text-white hover:bg-emerald-700"
                      >
                        <CheckCircle2 className="h-3.5 w-3.5" />
                        Accept Offer
                      </button>
                      <button
                        type="button"
                        onClick={() => openDecisionConfirm(detailData, 'reject')}
                        className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50"
                      >
                        <XCircle className="h-3.5 w-3.5" />
                        Reject Offer
                      </button>
                    </>
                  )}
              </div>

              <button
                type="button"
                onClick={() => setDetailOpen(false)}
                className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-100"
              >
                Close
              </button>
            </div>
          </div>
        </div>
      )}

      {/* Decision Confirmation */}
      <ConfirmDialog
        open={Boolean(decisionModal)}
        title={
          decisionModal?.decision === 'accept'
            ? 'Accept Placement Offer?'
            : 'Reject Placement Offer?'
        }
        description={
          decisionModal?.decision === 'accept'
            ? `Accepting this offer from ${decisionModal?.offer?.companyName} marks your placement status as PLACED.`
            : `Are you sure you want to reject the offer from ${decisionModal?.offer?.companyName}? This decision cannot be undone.`
        }
        confirmLabel={decisionModal?.decision === 'accept' ? 'Accept Offer' : 'Reject Offer'}
        variant={decisionModal?.decision === 'accept' ? 'primary' : 'danger'}
        confirmLoading={submittingDecision}
        onConfirm={handleConfirmDecision}
        onCancel={() => {
          if (!submittingDecision) setDecisionModal(null);
        }}
      >
        <div>
          <label
            htmlFor="student-offer-remarks"
            className="block text-xs font-medium text-slate-700"
          >
            Response Remarks (Optional)
          </label>
          <textarea
            id="student-offer-remarks"
            rows={3}
            maxLength={1000}
            value={responseRemarks}
            onChange={(e) => setResponseRemarks(e.target.value)}
            placeholder="Add any optional note for the placement cell or recruiter..."
            className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
          />
        </div>
      </ConfirmDialog>
    </div>
  );
}
