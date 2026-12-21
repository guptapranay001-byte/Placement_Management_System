import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Calendar,
  Clock,
  Video,
  MapPin,
  UserCheck,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Eye,
  AlertTriangle,
  ArrowRight,
  X,
} from 'lucide-react';
import { interviewService } from '../../services/interviewService';
import { parseApiError } from '../../utils/apiError';
import { getSafeExternalUrl } from '../../utils/urlUtils';
import { formatDateTime, formatEnumLabel } from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';
import {
  INTERVIEW_MODE_OPTIONS,
  INTERVIEW_STATUS_OPTIONS,
  INTERVIEW_TYPE_OPTIONS,
} from '../../features/company/interviewUtils';

const PAGE_SIZE = 10;

const INITIAL_FILTERS = {
  status: '',
  interviewType: '',
  interviewMode: '',
};

export default function MyInterviews() {
  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [profileMissing, setProfileMissing] = useState(false);

  const [pagedInterviews, setPagedInterviews] = useState({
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

  const loadMyInterviews = useCallback(async () => {
    setLoading(true);
    setError('');
    setProfileMissing(false);

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'scheduledAt,asc',
    };
    if (appliedFilters.status) params.status = appliedFilters.status;
    if (appliedFilters.interviewType) params.interviewType = appliedFilters.interviewType;
    if (appliedFilters.interviewMode) params.interviewMode = appliedFilters.interviewMode;

    try {
      const response = await interviewService.getMyInterviews(params);
      setPagedInterviews(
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
      const parsed = parseApiError(err, 'Unable to load your interviews');
      if (parsed.status === 404) {
        setProfileMissing(true);
      } else {
        setError(parsed.message);
      }
      setPagedInterviews((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, page]);

  useEffect(() => {
    loadMyInterviews();
  }, [loadMyInterviews]);

  useEffect(() => {
    if (!detailOpen) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape') {
        setDetailOpen(false);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [detailOpen]);

  const handleOpenDetails = async (interviewId) => {
    setDetailOpen(true);
    setDetailLoading(true);
    setDetailError('');
    setDetailData(null);
    try {
      const details = await interviewService.getMyInterviewById(interviewId);
      setDetailData(details);
    } catch (err) {
      setDetailError(parseApiError(err, 'Unable to fetch interview details').message);
    } finally {
      setDetailLoading(false);
    }
  };

  const handleApplyFilters = (e) => {
    e.preventDefault();
    setPage(0);
    setAppliedFilters({ ...filters });
  };

  const handleResetFilters = () => {
    setFilters(INITIAL_FILTERS);
    setPage(0);
    setAppliedFilters(INITIAL_FILTERS);
  };

  if (profileMissing) {
    return (
      <div className="mx-auto max-w-3xl rounded-xl border border-amber-200 bg-white p-8 shadow-sm">
        <span className="inline-block rounded-full bg-amber-50 px-3 py-1 text-xs font-semibold uppercase tracking-wide text-amber-800">
          Student Profile Required
        </span>
        <h1 className="mt-3 text-2xl font-bold text-slate-900">
          Complete Your Profile to View Interviews
        </h1>
        <p className="mt-2 text-sm text-slate-600">
          Create your student profile before applying to drives and viewing interview schedules.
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

  const interviews = pagedInterviews.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <Calendar className="h-5 w-5 text-purple-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                My Interviews
              </h1>
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Track scheduled placement interview rounds, online meeting links, venues, and completion status.
            </p>
          </div>
          <span className="self-start rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-700 sm:self-auto">
            {pagedInterviews.totalElements} interview{pagedInterviews.totalElements === 1 ? '' : 's'}
          </span>
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div>
              <label
                htmlFor="student-interview-status"
                className="block text-xs font-medium text-slate-600"
              >
                Status
              </label>
              <select
                id="student-interview-status"
                value={filters.status}
                onChange={(e) => setFilters((prev) => ({ ...prev, status: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {INTERVIEW_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label
                htmlFor="student-interview-type"
                className="block text-xs font-medium text-slate-600"
              >
                Interview Type
              </label>
              <select
                id="student-interview-type"
                value={filters.interviewType}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, interviewType: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Types</option>
                {INTERVIEW_TYPE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label
                htmlFor="student-interview-mode"
                className="block text-xs font-medium text-slate-600"
              >
                Mode
              </label>
              <select
                id="student-interview-mode"
                value={filters.interviewMode}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, interviewMode: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Modes</option>
                {INTERVIEW_MODE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="mt-3 flex justify-end gap-2">
            <button
              type="button"
              onClick={handleResetFilters}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              <RotateCcw className="h-3.5 w-3.5" />
              Reset
            </button>
            <button
              type="submit"
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              <Filter className="h-3.5 w-3.5" />
              Apply Filters
            </button>
          </div>
        </form>
      </header>

      {error && (
        <div
          role="alert"
          className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"
        >
          <div className="flex items-start gap-2.5">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <div>
              <p className="font-semibold">Unable to Load Interviews</p>
              <p className="mt-1">{error}</p>
            </div>
          </div>
        </div>
      )}

      {loading ? (
        <div className="animate-pulse space-y-3">
          {[1, 2, 3].map((i) => (
            <div key={i} className="h-28 rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : interviews.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white p-10 text-center">
          <Calendar className="mx-auto h-8 w-8 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Interviews Scheduled
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            Once you are shortlisted and assigned an interview round, it will appear here.
          </p>
          <Link
            to="/student/applications"
            className="mt-5 inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
          >
            View My Applications
          </Link>
        </div>
      ) : (
        <div className="space-y-3">
          {interviews.map((item) => (
            <article
              key={item.id}
              className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-slate-300"
            >
              <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
                <div className="space-y-2">
                  <div className="flex flex-wrap items-center gap-2.5">
                    <h2 className="text-base font-bold text-slate-900">
                      {item.companyName} — {item.jobTitle}
                    </h2>
                    <StatusBadge status={item.status} />
                  </div>
                  <p className="text-xs font-medium text-slate-700">
                    Round {item.roundNumber}: {item.roundName} ({formatEnumLabel(item.interviewType)})
                  </p>
                  <div className="flex flex-wrap items-center gap-x-4 gap-y-1.5 text-xs text-slate-600">
                    <span className="inline-flex items-center gap-1">
                      <Clock className="h-3.5 w-3.5 text-slate-400" />
                      {formatDateTime(item.scheduledAt)} ({item.durationMinutes} min)
                    </span>
                    {item.interviewMode === 'ONLINE' ? (
                      (() => {
                        const safeMeetingUrl = getSafeExternalUrl(item.meetingLink);
                        if (!safeMeetingUrl) {
                          return (
                            <span className="inline-flex items-center gap-1">
                              <Video className="h-3.5 w-3.5 text-slate-400" />
                              Online Mode
                            </span>
                          );
                        }
                        return (
                          <a
                            href={safeMeetingUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="inline-flex items-center gap-1 font-semibold text-blue-700 hover:underline"
                          >
                            <Video className="h-3.5 w-3.5" />
                            Join Online Meeting
                          </a>
                        );
                      })()
                    ) : (
                      <span className="inline-flex items-center gap-1">
                        <MapPin className="h-3.5 w-3.5 text-slate-400" />
                        {item.interviewLocation || 'Offline Venue'}
                      </span>
                    )}
                    {item.interviewerName && (
                      <span className="inline-flex items-center gap-1">
                        <UserCheck className="h-3.5 w-3.5 text-slate-400" />
                        Interviewer: {item.interviewerName}
                      </span>
                    )}
                  </div>
                </div>

                <div className="flex shrink-0 items-center gap-2">
                  <button
                    type="button"
                    onClick={() => handleOpenDetails(item.id)}
                    className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                  >
                    <Eye className="h-3.5 w-3.5" />
                    View Details
                  </button>
                </div>
              </div>
            </article>
          ))}

          {pagedInterviews.totalPages > 1 && (
            <div className="flex flex-col gap-3 rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-xs text-slate-600 sm:flex-row sm:items-center sm:justify-between">
              <span>
                Page {(pagedInterviews.page ?? 0) + 1} of {pagedInterviews.totalPages} ·{' '}
                {pagedInterviews.totalElements} interviews
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={(pagedInterviews.page ?? 0) === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Prev
                </button>
                <button
                  type="button"
                  disabled={Boolean(pagedInterviews.last)}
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

      {/* Read-only Student Interview Detail Modal */}
      {detailOpen && (
        <div
          className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
          role="dialog"
          aria-modal="true"
          aria-labelledby="student-interview-detail-title"
          onClick={() => setDetailOpen(false)}
        >
          <div
            className="flex max-h-[90vh] w-full max-w-xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
            onClick={(e) => e.stopPropagation()}
          >
            <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
              <div>
                <p className="text-xs font-semibold uppercase tracking-wide text-purple-700">
                  Interview Schedule Details
                </p>
                <h2
                  id="student-interview-detail-title"
                  className="mt-0.5 text-base font-bold text-slate-900"
                >
                  {detailData ? `${detailData.companyName} — ${detailData.roundName}` : 'Loading...'}
                </h2>
              </div>
              <button
                type="button"
                onClick={() => setDetailOpen(false)}
                aria-label="Close interview details"
                className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
              >
                <X className="h-5 w-5" />
              </button>
            </div>

            <div className="flex-1 space-y-4 overflow-y-auto px-6 py-5 text-sm">
              {detailLoading ? (
                <div className="animate-pulse space-y-3">
                  <div className="h-6 w-1/2 rounded bg-slate-100" />
                  <div className="h-24 rounded-lg bg-slate-100" />
                </div>
              ) : detailError ? (
                <div role="alert" className="rounded-lg border border-red-200 bg-red-50 p-4 text-xs text-red-700">
                  {detailError}
                </div>
              ) : detailData ? (
                <>
                  <div className="flex flex-wrap items-center gap-2">
                    <StatusBadge status={detailData.status} />
                    <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-medium text-slate-700">
                      Round {detailData.roundNumber}
                    </span>
                    <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-medium text-blue-700">
                      {formatEnumLabel(detailData.interviewType)} · {formatEnumLabel(detailData.interviewMode)}
                    </span>
                  </div>

                  <dl className="grid grid-cols-1 gap-3 rounded-xl border border-slate-200 bg-slate-50/70 p-4 text-xs sm:grid-cols-2">
                    <div>
                      <dt className="text-slate-500">Company & Role</dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {detailData.companyName} — {detailData.jobTitle}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Scheduled Time</dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {formatDateTime(detailData.scheduledAt)} ({detailData.durationMinutes} min)
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">
                        {detailData.interviewMode === 'ONLINE' ? 'Meeting Link' : 'Interview Venue'}
                      </dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {detailData.interviewMode === 'ONLINE' ? (
                          (() => {
                            const safeMeetingUrl = getSafeExternalUrl(detailData.meetingLink);
                            if (!safeMeetingUrl) {
                              return detailData.meetingLink
                                ? 'Invalid meeting link'
                                : 'Link will be updated before interview';
                            }
                            return (
                              <a
                                href={safeMeetingUrl}
                                target="_blank"
                                rel="noopener noreferrer"
                                className="break-all text-blue-700 hover:underline"
                              >
                                {safeMeetingUrl}
                              </a>
                            );
                          })()
                        ) : (
                          detailData.interviewLocation || 'Venue to be confirmed'
                        )}
                      </dd>
                    </div>
                    <div>
                      <dt className="text-slate-500">Interviewer</dt>
                      <dd className="mt-0.5 font-semibold text-slate-900">
                        {detailData.interviewerName || 'Assigned Panel'}
                      </dd>
                    </div>
                  </dl>
                </>
              ) : null}
            </div>

            <div className="flex justify-end border-t border-slate-200 bg-slate-50 px-6 py-3">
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
    </div>
  );
}
