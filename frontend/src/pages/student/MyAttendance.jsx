import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  ClipboardCheck,
  CheckCircle2,
  XCircle,
  Clock,
  Percent,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  AlertTriangle,
  ArrowRight,
} from 'lucide-react';
import { attendanceService } from '../../services/attendanceService';
import { parseApiError } from '../../utils/apiError';
import { formatDateTime } from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';

const PAGE_SIZE = 10;

export default function MyAttendance() {
  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [profileMissing, setProfileMissing] = useState(false);

  const [summary, setSummary] = useState(null);
  const [pagedAttendance, setPagedAttendance] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  const loadAttendance = useCallback(async () => {
    setLoading(true);
    setError('');
    setProfileMissing(false);

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'createdAt,desc',
    };
    if (statusFilter) params.status = statusFilter;

    const [listRes, summaryRes] = await Promise.allSettled([
      attendanceService.getMyAttendance(params),
      attendanceService.getMyAttendanceSummary(),
    ]);

    if (listRes.status === 'fulfilled') {
      setPagedAttendance(
        listRes.value || {
          content: [],
          page: 0,
          size: PAGE_SIZE,
          totalElements: 0,
          totalPages: 0,
          last: true,
        }
      );
    } else {
      const parsed = parseApiError(listRes.reason, 'Unable to load placement drive attendance');
      if (parsed.status === 404) {
        setProfileMissing(true);
      } else {
        setError(parsed.message);
      }
    }

    if (summaryRes.status === 'fulfilled') {
      setSummary(summaryRes.value);
    } else if (summaryRes.reason?.response?.status === 404) {
      setProfileMissing(true);
    }

    setLoading(false);
  }, [statusFilter, page]);

  useEffect(() => {
    loadAttendance();
  }, [loadAttendance]);

  if (profileMissing) {
    return (
      <div className="mx-auto max-w-3xl rounded-xl border border-amber-200 bg-white p-8 shadow-sm">
        <span className="inline-block rounded-full bg-amber-50 px-3 py-1 text-xs font-semibold uppercase tracking-wide text-amber-800">
          Student Profile Required
        </span>
        <h1 className="mt-3 text-2xl font-bold text-slate-900">
          Complete Your Profile to View Drive Attendance
        </h1>
        <p className="mt-2 text-sm text-slate-600">
          Create your student profile before participating in placement drives and tracking attendance.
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

  const rows = pagedAttendance.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <ClipboardCheck className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Drive Attendance History
              </h1>
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Track your attendance recorded by the placement cell across drives you have applied for.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <label
              htmlFor="student-attendance-status"
              className="text-xs font-medium text-slate-600"
            >
              Status:
            </label>
            <select
              id="student-attendance-status"
              value={statusFilter}
              onChange={(e) => {
                setPage(0);
                setStatusFilter(e.target.value);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-medium text-slate-800 focus:border-blue-600 focus:outline-none"
            >
              <option value="">All Records</option>
              <option value="PRESENT">Present</option>
              <option value="ABSENT">Absent</option>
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

      {error && (
        <div
          role="alert"
          className="rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800"
        >
          <div className="flex items-start gap-2.5">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <div>
              <p className="font-semibold">Unable to Load Attendance</p>
              <p className="mt-1">{error}</p>
            </div>
          </div>
        </div>
      )}

      {summary && (
        <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <SummaryCard
            title="Applied Drives"
            value={summary.totalDrivesAppliedFor ?? 0}
            subtitle={`${summary.totalDrivesWithAttendanceMarked ?? 0} attendance marked`}
            icon={ClipboardCheck}
            accent="bg-blue-50 text-blue-700 border-blue-200"
          />
          <SummaryCard
            title="Appeared (Present)"
            value={summary.totalDrivesAppearedFor ?? 0}
            subtitle="Drives attended"
            icon={CheckCircle2}
            accent="bg-emerald-50 text-emerald-700 border-emerald-200"
          />
          <SummaryCard
            title="Marked Absent"
            value={summary.totalDrivesMarkedAbsent ?? 0}
            subtitle={`${summary.pendingUnmarkedAttendanceCount ?? 0} pending marking`}
            icon={XCircle}
            accent="bg-red-50 text-red-700 border-red-200"
          />
          <SummaryCard
            title="Appearance Rate"
            value={`${Number(summary.overallAppearancePercentage ?? 0).toFixed(2)}%`}
            subtitle="Across marked placement drives"
            icon={Percent}
            accent="bg-indigo-50 text-indigo-700 border-indigo-200"
          />
        </section>
      )}

      {loading ? (
        <div className="animate-pulse space-y-3">
          {[1, 2, 3].map((i) => (
            <div key={i} className="h-20 rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : rows.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white p-10 text-center">
          <Clock className="mx-auto h-8 w-8 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Attendance Records Yet
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            Attendance records for drives you participate in will be listed here once marked.
          </p>
        </div>
      ) : (
        <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wide text-slate-600">
                <tr>
                  <th className="px-4 py-3">Company & Role</th>
                  <th className="px-4 py-3">Status</th>
                  <th className="px-4 py-3">Marked Date</th>
                  <th className="px-4 py-3">Last Updated</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100">
                {rows.map((row) => (
                  <tr key={row.id} className="hover:bg-slate-50/70">
                    <td className="px-4 py-3">
                      <p className="font-semibold text-slate-900">{row.companyName}</p>
                      <p className="text-xs text-slate-600">{row.jobTitle || row.driveName}</p>
                    </td>
                    <td className="px-4 py-3">
                      <StatusBadge status={row.status} />
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-700">
                      {formatDateTime(row.attendanceDate)}
                    </td>
                    <td className="px-4 py-3 text-xs text-slate-500">
                      {formatDateTime(row.updatedAt)}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          {pagedAttendance.totalPages > 1 && (
            <div className="flex flex-col gap-3 border-t border-slate-200 bg-slate-50 px-4 py-3 text-xs text-slate-600 sm:flex-row sm:items-center sm:justify-between">
              <span>
                Page {(pagedAttendance.page ?? 0) + 1} of {pagedAttendance.totalPages} ·{' '}
                {pagedAttendance.totalElements} records
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={(pagedAttendance.page ?? 0) === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Prev
                </button>
                <button
                  type="button"
                  disabled={Boolean(pagedAttendance.last)}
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
    </div>
  );
}

function SummaryCard({ title, value, subtitle, icon: Icon, accent }) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start justify-between">
        <div>
          <p className="text-xs font-medium text-slate-500">{title}</p>
          <p className="mt-1.5 text-2xl font-bold text-slate-900">{value}</p>
        </div>
        <div className={`rounded-lg border p-2.5 ${accent}`}>
          <Icon className="h-5 w-5" />
        </div>
      </div>
      <p className="mt-2 text-xs text-slate-600">{subtitle}</p>
    </div>
  );
}
