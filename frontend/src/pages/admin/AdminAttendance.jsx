import { useCallback, useEffect, useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import {
  ClipboardCheck,
  Plus,
  Users,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Edit3,
  Trash2,
  AlertTriangle,
  CheckCircle2,
} from 'lucide-react';
import { attendanceService } from '../../services/attendanceService';
import { placementService } from '../../services/placementService';
import { useAuth } from '../../hooks/useAuth';
import { parseApiError } from '../../utils/apiError';
import { fetchAllPages } from '../../utils/paginationUtils';
import { canDeleteAttendanceRole, isSuperAdminRole } from '../../utils/roleRoutes';
import { getBranchLabel } from '../../features/admin/branchAdminUtils';
import { formatDateTime } from '../../features/placement/driveFormatters';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import { ATTENDANCE_STATUS_OPTIONS } from '../../features/admin/attendanceUtils';
import {
  BulkAttendanceModal,
  EditAttendanceModal,
  SingleAttendanceModal,
} from '../../features/admin/AttendanceModals';

const PAGE_SIZE = 10;

export default function AdminAttendance() {
  const { user } = useAuth();
  const isSuperAdmin = isSuperAdminRole(user?.role);
  const canDeleteAttendance = canDeleteAttendanceRole(user?.role);
  const assignedBranchLabel = user?.branch ? getBranchLabel(user.branch) : 'Assigned Branch';

  const [searchParams] = useSearchParams();
  const initialDriveId = searchParams.get('driveId') || '';

  const initialFilterState = {
    driveId: initialDriveId,
    studentId: '',
    applicationId: '',
    status: '',
  };

  const [filters, setFilters] = useState(initialFilterState);
  const [appliedFilters, setAppliedFilters] = useState(initialFilterState);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pagedAttendance, setPagedAttendance] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  const [drives, setDrives] = useState([]);
  const [driveSummary, setDriveSummary] = useState(null);

  // Single, Bulk, Edit & Delete modals
  const [singleOpen, setSingleOpen] = useState(false);
  const [bulkOpen, setBulkOpen] = useState(false);
  const [editOpen, setEditOpen] = useState(false);
  const [editingRecord, setEditingRecord] = useState(null);
  const [loadingEditDetails, setLoadingEditDetails] = useState(false);
  const [deleteTarget, setDeleteTarget] = useState(null);

  const [submitting, setSubmitting] = useState(false);
  const [modalError, setModalError] = useState('');
  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const loadDrives = useCallback(async () => {
    try {
      const list = await fetchAllPages((pageParams) => placementService.getDrives(pageParams));
      setDrives(list);
    } catch {
      setDrives([]);
    }
  }, []);

  const loadAttendance = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = {
      page,
      size: PAGE_SIZE,
      sort: 'createdAt,desc',
    };
    if (appliedFilters.status) params.status = appliedFilters.status;

    const useDriveEndpoint =
      Boolean(appliedFilters.driveId) &&
      !appliedFilters.studentId.trim() &&
      !appliedFilters.applicationId.trim();

    if (!useDriveEndpoint) {
      if (appliedFilters.driveId) params.driveId = Number(appliedFilters.driveId);
      if (appliedFilters.studentId.trim()) {
        const sId = Number.parseInt(appliedFilters.studentId.trim(), 10);
        if (!Number.isNaN(sId)) params.studentId = sId;
      }
      if (appliedFilters.applicationId.trim()) {
        const aId = Number.parseInt(appliedFilters.applicationId.trim(), 10);
        if (!Number.isNaN(aId)) params.applicationId = aId;
      }
    }

    const listPromise = useDriveEndpoint
      ? attendanceService.listDriveAttendance(Number(appliedFilters.driveId), params)
      : attendanceService.listAttendanceForAdmin(params);

    const summaryPromise = appliedFilters.driveId
      ? attendanceService.getDriveAttendanceSummary(Number(appliedFilters.driveId))
      : Promise.resolve(null);

    const [listRes, sumRes] = await Promise.allSettled([listPromise, summaryPromise]);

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
      const parsed = parseApiError(listRes.reason, 'Unable to load attendance records');
      setError(parsed.message);
      setPagedAttendance((prev) => ({ ...prev, content: [] }));
    }

    setDriveSummary(sumRes.status === 'fulfilled' ? sumRes.value : null);
    setLoading(false);
  }, [appliedFilters, page]);

  useEffect(() => {
    loadDrives();
  }, [loadDrives]);

  useEffect(() => {
    loadAttendance();
  }, [loadAttendance]);

  const handleMarkSingle = async (payload) => {
    setSubmitting(true);
    setModalError('');
    setActionSuccess('');
    try {
      const created = await attendanceService.markAttendance(payload);
      setSingleOpen(false);
      setActionSuccess(
        `Attendance marked ${created.status} for ${created.studentName} (${created.jobTitle}).`
      );
      await loadAttendance();
    } catch (err) {
      setModalError(parseApiError(err, 'Unable to mark attendance').message);
    } finally {
      setSubmitting(false);
    }
  };

  const handleMarkBulk = async (payload) => {
    setSubmitting(true);
    setModalError('');
    setActionSuccess('');
    try {
      const result = await attendanceService.markBulkAttendance(payload);
      setBulkOpen(false);
      setActionSuccess(
        `Bulk attendance recorded: ${result.totalMarked} applicant${
          result.totalMarked === 1 ? '' : 's'
        } marked for ${result.jobTitle}.`
      );
      await loadAttendance();
    } catch (err) {
      setModalError(parseApiError(err, 'Unable to submit bulk attendance').message);
    } finally {
      setSubmitting(false);
    }
  };

  const handleOpenEdit = async (rec) => {
    setModalError('');
    setEditingRecord(rec);
    setEditOpen(true);
    setLoadingEditDetails(true);
    try {
      const fresh = await attendanceService.getAttendanceForAdmin(rec.id);
      setEditingRecord(fresh);
    } catch {
      // Retain summary row fields if detail fetch fails transiently
    } finally {
      setLoadingEditDetails(false);
    }
  };

  const handleUpdateRecord = async (attendanceId, payload) => {
    setSubmitting(true);
    setModalError('');
    setActionSuccess('');
    try {
      const updated = await attendanceService.updateAttendance(attendanceId, payload);
      setEditOpen(false);
      setEditingRecord(null);
      setActionSuccess(
        `Attendance updated to ${updated.status} for ${updated.studentName}.`
      );
      await loadAttendance();
    } catch (err) {
      setModalError(parseApiError(err, 'Unable to update attendance record').message);
    } finally {
      setSubmitting(false);
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setSubmitting(true);
    setActionError('');
    setActionSuccess('');
    try {
      await attendanceService.deleteAttendance(deleteTarget.id);
      setActionSuccess(
        `Attendance record #${deleteTarget.id} for ${deleteTarget.studentName} deleted.`
      );
      setDeleteTarget(null);
      await loadAttendance();
    } catch (err) {
      setActionError(parseApiError(err, 'Unable to delete attendance record').message);
      setDeleteTarget(null);
    } finally {
      setSubmitting(false);
    }
  };

  const handleApplyFilters = (e) => {
    e.preventDefault();
    setPage(0);
    setAppliedFilters({ ...filters });
  };

  const handleResetFilters = () => {
    const empty = { driveId: '', studentId: '', applicationId: '', status: '' };
    setFilters(empty);
    setAppliedFilters(empty);
    setPage(0);
  };

  const records = pagedAttendance.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <ClipboardCheck className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Placement Drive Attendance
              </h1>
              {!loading && (
                <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                  {pagedAttendance.totalElements || 0} records
                </span>
              )}
              {!isSuperAdmin && (
                <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700">
                  Branch: {assignedBranchLabel}
                </span>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              {isSuperAdmin
                ? 'Track whether registered applicants appeared (PRESENT / ABSENT) for specific company placement drives.'
                : `View, mark, and update placement drive attendance for students in ${assignedBranchLabel}.`}
            </p>
          </div>

          <div className="flex flex-wrap gap-2">
            <button
              type="button"
              onClick={() => {
                setModalError('');
                setSingleOpen(true);
              }}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              <Plus className="h-4 w-4" />
              Mark Single
            </button>
            <button
              type="button"
              onClick={() => {
                setModalError('');
                setBulkOpen(true);
              }}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              <Users className="h-4 w-4" />
              Bulk Drive Attendance
            </button>
          </div>
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-5">
            <div className="lg:col-span-2">
              <label className="block text-xs font-medium text-slate-600">
                Placement Drive (shows summary & drive roster)
              </label>
              <select
                value={filters.driveId}
                onChange={(e) => setFilters((prev) => ({ ...prev, driveId: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Placement Drives</option>
                {drives.map((d) => (
                  <option key={d.id} value={d.id}>
                    {d.jobTitle} — {d.companyName} (#{d.id})
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">
                Attendance Status
              </label>
              <select
                value={filters.status}
                onChange={(e) => setFilters((prev) => ({ ...prev, status: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {ATTENDANCE_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Student ID</label>
              <input
                type="number"
                min={1}
                placeholder="Any"
                value={filters.studentId}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, studentId: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">
                Application ID
              </label>
              <input
                type="number"
                min={1}
                placeholder="Any"
                value={filters.applicationId}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, applicationId: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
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

      {/* Drive Attendance Summary Banner */}
      {driveSummary && (
        <section className="rounded-xl border border-blue-200 bg-blue-50/70 p-5 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-blue-800">
                Drive Attendance Summary
              </p>
              <h2 className="text-base font-bold text-slate-900">
                {driveSummary.jobTitle} — {driveSummary.companyName}
              </h2>
            </div>
            <span className="rounded-full bg-white px-3 py-1 text-xs font-semibold text-blue-800 border border-blue-200">
              Completion: {driveSummary.attendanceCompletionPercentage}% · Appearance:{' '}
              {driveSummary.appearancePercentage}%
            </span>
          </div>

          <div className="mt-4 grid grid-cols-2 gap-3 sm:grid-cols-5">
            <SummaryTile label="Total Applicants" value={driveSummary.totalApplicants} />
            <SummaryTile label="Marked" value={driveSummary.totalMarked} />
            <SummaryTile label="Present" value={driveSummary.totalPresent} tone="emerald" />
            <SummaryTile label="Absent" value={driveSummary.totalAbsent} tone="red" />
            <SummaryTile label="Unmarked" value={driveSummary.unmarkedCount} />
          </div>
        </section>
      )}

      {actionSuccess && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
          <div className="flex items-start gap-2">
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
            <span>{actionSuccess}</span>
          </div>
          <button
            type="button"
            onClick={() => setActionSuccess('')}
            className="text-xs font-semibold text-emerald-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {(actionError || error) && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{actionError || error}</span>
          </div>
          {error && (
            <button
              type="button"
              onClick={loadAttendance}
              className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
            >
              Retry
            </button>
          )}
        </div>
      )}

      {loading ? (
        <div className="space-y-3">
          {[1, 2, 3, 4].map((i) => (
            <div key={i} className="h-16 animate-pulse rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : records.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <ClipboardCheck className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Attendance Records Found
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            Mark single or bulk drive attendance for applicants, or adjust your active filters.
          </p>
        </div>
      ) : (
        <>
          <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wide text-slate-600">
                  <tr>
                    <th className="px-4 py-3">Student</th>
                    <th className="px-4 py-3">Drive & Company</th>
                    <th className="px-4 py-3">Attendance</th>
                    <th className="px-4 py-3">Remarks</th>
                    <th className="px-4 py-3">Marked</th>
                    <th className="px-4 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {records.map((rec) => (
                    <tr key={rec.id} className="hover:bg-slate-50/70">
                      <td className="px-4 py-3">
                        <p className="font-semibold text-slate-900">{rec.studentName}</p>
                        <p className="text-xs text-slate-500">
                          {rec.enrollmentNumber} · {rec.branch} (App #{rec.applicationId})
                        </p>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-700">
                        <p className="font-medium text-slate-900">{rec.jobTitle}</p>
                        <p className="text-slate-500">{rec.companyName}</p>
                      </td>
                      <td className="px-4 py-3">
                        <StatusBadge status={rec.status} />
                      </td>
                      <td className="max-w-xs truncate px-4 py-3 text-xs text-slate-600">
                        {rec.remarks || '—'}
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-600">
                        <p>{formatDateTime(rec.markedAt)}</p>
                        <p className="text-[11px] text-slate-500">
                          by {rec.markedByName || 'Admin'}
                        </p>
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex items-center justify-end gap-1.5">
                          <button
                            type="button"
                            onClick={() => handleOpenEdit(rec)}
                            title="Edit Attendance"
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                          >
                            <Edit3 className="h-3.5 w-3.5" />
                            Edit
                          </button>
                          {canDeleteAttendance && (
                            <button
                              type="button"
                              onClick={() => setDeleteTarget(rec)}
                              title="Delete Record"
                              className="rounded-lg border border-red-200 bg-white p-1.5 text-red-700 hover:bg-red-50"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {pagedAttendance.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedAttendance.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedAttendance.totalPages}</strong> (
                {pagedAttendance.totalElements} records)
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={page === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Previous
                </button>
                <button
                  type="button"
                  disabled={pagedAttendance.last}
                  onClick={() => setPage((p) => p + 1)}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          )}
        </>
      )}

      <SingleAttendanceModal
        open={singleOpen}
        drives={drives}
        defaultDriveId={appliedFilters.driveId}
        submitting={submitting}
        apiError={modalError}
        onClose={() => setSingleOpen(false)}
        onSubmit={handleMarkSingle}
      />

      <BulkAttendanceModal
        open={bulkOpen}
        drives={drives}
        defaultDriveId={appliedFilters.driveId}
        submitting={submitting}
        apiError={modalError}
        onClose={() => setBulkOpen(false)}
        onSubmit={handleMarkBulk}
      />

      <EditAttendanceModal
        open={editOpen}
        record={editingRecord}
        loadingDetails={loadingEditDetails}
        submitting={submitting}
        apiError={modalError}
        onClose={() => {
          setEditOpen(false);
          setEditingRecord(null);
        }}
        onSubmit={handleUpdateRecord}
      />

      {canDeleteAttendance && (
        <ConfirmDialog
          open={Boolean(deleteTarget)}
          title="Delete Attendance Record"
          description={
            deleteTarget
              ? `Delete attendance record (${deleteTarget.status}) for ${deleteTarget.studentName} on ${deleteTarget.jobTitle}?`
              : ''
          }
          confirmLabel="Yes, Delete Record"
          variant="danger"
          confirmLoading={submitting}
          onConfirm={handleConfirmDelete}
          onCancel={() => {
            if (!submitting) setDeleteTarget(null);
          }}
        />
      )}
    </div>
  );
}

function SummaryTile({ label, value, tone = 'slate' }) {
  const toneClass = {
    emerald: 'border-emerald-200 bg-white text-emerald-800',
    red: 'border-red-200 bg-white text-red-800',
    slate: 'border-blue-100 bg-white text-slate-900',
  }[tone];

  return (
    <div className={`rounded-lg border px-3 py-2.5 ${toneClass}`}>
      <p className="text-[11px] font-medium text-slate-500">{label}</p>
      <p className="mt-0.5 text-lg font-bold">{value}</p>
    </div>
  );
}
