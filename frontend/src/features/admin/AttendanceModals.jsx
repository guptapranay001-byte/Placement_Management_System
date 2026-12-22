import { useEffect, useState } from 'react';
import {
  ClipboardCheck,
  AlertTriangle,
  Loader2,
  CheckCircle2,
  X,
} from 'lucide-react';
import { applicationService } from '../../services/applicationService';
import { attendanceService } from '../../services/attendanceService';
import { parseApiError } from '../../utils/apiError';
import { fetchAllPages } from '../../utils/paginationUtils';
import { StatusBadge } from '../../components/common/StatusBadge';
import { formatDateTime, formatEnumLabel } from '../placement/driveFormatters';
import {
  ATTENDANCE_STATUS_OPTIONS,
  applyBulkStatusToEligibleRows,
  buildBulkAttendancePayload,
  buildBulkAttendanceRows,
  getIneligibleAttendanceReason,
  isApplicationAttendanceEligible,
  validateMarkAttendanceForm,
} from './attendanceUtils';

export function SingleAttendanceModal({
  open,
  drives = [],
  defaultDriveId = '',
  submitting = false,
  apiError = '',
  onClose,
  onSubmit,
}) {
  const [driveId, setDriveId] = useState(defaultDriveId ? String(defaultDriveId) : '');
  const [applicationId, setApplicationId] = useState('');
  const [status, setStatus] = useState('PRESENT');
  const [remarks, setRemarks] = useState('');
  const [applicants, setApplicants] = useState([]);
  const [markedIds, setMarkedIds] = useState(new Set());
  const [loadingApplicants, setLoadingApplicants] = useState(false);
  const [localError, setLocalError] = useState('');

  useEffect(() => {
    if (!open) return;
    setDriveId(defaultDriveId ? String(defaultDriveId) : '');
    setApplicationId('');
    setStatus('PRESENT');
    setRemarks('');
    setLocalError('');
  }, [open, defaultDriveId]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !submitting) onClose?.();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, submitting, onClose]);

  useEffect(() => {
    if (!open || !driveId) {
      setApplicants([]);
      setMarkedIds(new Set());
      return;
    }
    let active = true;
    (async () => {
      setLoadingApplicants(true);
      const [appRes, attRes] = await Promise.allSettled([
        fetchAllPages((pageParams) =>
          applicationService.getAdminDriveApplicants(Number(driveId), pageParams)
        ),
        fetchAllPages((pageParams) =>
          attendanceService.listDriveAttendance(Number(driveId), pageParams)
        ),
      ]);
      if (!active) return;
      setApplicants(appRes.status === 'fulfilled' ? appRes.value || [] : []);
      const markedSet = new Set(
        (attRes.status === 'fulfilled' ? attRes.value || [] : []).map(
          (r) => r.applicationId
        )
      );
      setMarkedIds(markedSet);
      setLoadingApplicants(false);
    })();
    return () => {
      active = false;
    };
  }, [open, driveId]);

  if (!open) return null;

  const selectedApplicant = driveId
    ? applicants.find((app) => String(app.id) === String(applicationId))
    : null;
  const selectedApplicantIneligibleReason =
    selectedApplicant && !isApplicationAttendanceEligible(selectedApplicant.status)
      ? getIneligibleAttendanceReason(selectedApplicant.status)
      : null;
  const selectedApplicantAlreadyMarked =
    Boolean(selectedApplicant) && markedIds.has(selectedApplicant.id);
  const hasIneligibleApplicants = applicants.some(
    (app) => !isApplicationAttendanceEligible(app.status)
  );
  const isSelectedBlocked =
    Boolean(selectedApplicantIneligibleReason) || selectedApplicantAlreadyMarked;

  const handleSubmit = async (e) => {
    e.preventDefault();
    setLocalError('');
    if (selectedApplicantAlreadyMarked) {
      setLocalError('Attendance has already been marked for this applicant.');
      return;
    }
    if (selectedApplicantIneligibleReason) {
      setLocalError(selectedApplicantIneligibleReason);
      return;
    }
    const errs = validateMarkAttendanceForm({ applicationId, status, remarks });
    if (Object.keys(errs).length > 0) {
      setLocalError(Object.values(errs)[0]);
      return;
    }
    await onSubmit?.({
      applicationId: Number(applicationId),
      status,
      remarks: remarks.trim() ? remarks.trim() : null,
    });
  };

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="single-attendance-title"
      onClick={() => {
        if (!submitting) onClose?.();
      }}
    >
      <div
        className="w-full max-w-lg rounded-xl border border-slate-200 bg-white p-6 shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-3 border-b border-slate-100 pb-3">
          <div className="flex items-center gap-2">
            <ClipboardCheck className="h-5 w-5 text-blue-700" />
            <h2 id="single-attendance-title" className="text-base font-bold text-slate-900">
              Mark Applicant Drive Attendance
            </h2>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-4 space-y-4">
          {(apiError || localError) && (
            <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
              <span>{apiError || localError}</span>
            </div>
          )}

          <div>
            <label className="block text-xs font-medium text-slate-700">
              Select Placement Drive (to load applicants)
            </label>
            <select
              value={driveId}
              onChange={(e) => {
                setDriveId(e.target.value);
                setApplicationId('');
              }}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            >
              <option value="">Choose drive or enter Application ID below...</option>
              {drives.map((d) => (
                <option key={d.id} value={d.id}>
                  {d.jobTitle} — {d.companyName} (#{d.id})
                </option>
              ))}
            </select>
          </div>

          {driveId ? (
            <div>
              <label className="block text-xs font-medium text-slate-700">
                Applicant <span className="text-red-500">*</span>
              </label>
              <select
                disabled={loadingApplicants}
                value={applicationId}
                onChange={(e) => setApplicationId(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">
                  {loadingApplicants ? 'Loading applicants...' : 'Select applicant...'}
                </option>
                {applicants.map((app) => {
                  const marked = markedIds.has(app.id);
                  const eligible = isApplicationAttendanceEligible(app.status);
                  return (
                    <option key={app.id} value={app.id} disabled={marked || !eligible}>
                      {app.studentName} ({app.enrollmentNumber}) —{' '}
                      {formatEnumLabel(app.status)} — App #{app.id}
                      {marked ? ' [Already Marked]' : !eligible ? ' [Ineligible]' : ''}
                    </option>
                  );
                })}
              </select>
              {hasIneligibleApplicants && (
                <p className="mt-1 text-[11px] text-slate-500">
                  Applicants with WITHDRAWN, REJECTED, or CANCELLED applications are disabled because attendance cannot be marked for them.
                </p>
              )}
              {selectedApplicantIneligibleReason && (
                <p className="mt-1 text-xs text-amber-700">
                  {selectedApplicantIneligibleReason}
                </p>
              )}
            </div>
          ) : (
            <div>
              <label className="block text-xs font-medium text-slate-700">
                Application ID <span className="text-red-500">*</span>
              </label>
              <input
                type="number"
                min={1}
                placeholder="e.g. 101"
                value={applicationId}
                onChange={(e) => setApplicationId(e.target.value)}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>
          )}

          <div>
            <label className="block text-xs font-medium text-slate-700">
              Attendance Status <span className="text-red-500">*</span>
            </label>
            <select
              value={status}
              onChange={(e) => setStatus(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            >
              {ATTENDANCE_STATUS_OPTIONS.filter((o) => o.value).map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">
              Remarks (Optional)
            </label>
            <textarea
              rows={2}
              maxLength={500}
              placeholder="e.g. Checked in at seminar hall"
              value={remarks}
              onChange={(e) => setRemarks(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            />
          </div>

          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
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
              disabled={submitting || isSelectedBlocked}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              Save Attendance
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}

export function BulkAttendanceModal({
  open,
  drives = [],
  defaultDriveId = '',
  submitting = false,
  apiError = '',
  onClose,
  onSubmit,
}) {
  const [driveId, setDriveId] = useState(defaultDriveId ? String(defaultDriveId) : '');
  const [rows, setRows] = useState([]);
  const [loadingRoster, setLoadingRoster] = useState(false);
  const [rosterError, setRosterError] = useState('');
  const [localError, setLocalError] = useState('');

  useEffect(() => {
    if (!open) return;
    setDriveId(defaultDriveId ? String(defaultDriveId) : '');
    setLocalError('');
    setRosterError('');
  }, [open, defaultDriveId]);

  useEffect(() => {
    if (!open || !driveId) {
      setRows([]);
      return;
    }
    let active = true;
    (async () => {
      setLoadingRoster(true);
      setRosterError('');
      try {
        const [allApps, allAttendance] = await Promise.all([
          fetchAllPages((pageParams) =>
            applicationService.getAdminDriveApplicants(Number(driveId), pageParams)
          ),
          fetchAllPages((pageParams) =>
            attendanceService.listDriveAttendance(Number(driveId), pageParams)
          ),
        ]);
        if (!active) return;
        setRows(buildBulkAttendanceRows(allApps, allAttendance));
      } catch (err) {
        if (!active) return;
        setRosterError(parseApiError(err, 'Unable to load drive applicants').message);
        setRows([]);
      } finally {
        if (active) setLoadingRoster(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [open, driveId]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !submitting) onClose?.();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, submitting, onClose]);

  if (!open) return null;

  const eligibleUnmarkedCount = rows.filter((r) => !r.alreadyMarked && r.eligible).length;
  const ineligibleUnmarkedCount = rows.filter((r) => !r.alreadyMarked && !r.eligible).length;
  const selectedCount = rows.filter(
    (r) => r.selected && !r.alreadyMarked && r.eligible
  ).length;

  const setAllUnmarkedStatus = (targetStatus) => {
    setRows((prev) => applyBulkStatusToEligibleRows(prev, targetStatus));
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setLocalError('');
    if (!driveId) {
      setLocalError('Please select a placement drive.');
      return;
    }
    const payload = buildBulkAttendancePayload(driveId, rows);
    if (payload.attendanceRecords.length === 0) {
      setLocalError('Select at least one eligible unmarked applicant to submit bulk attendance.');
      return;
    }
    if (payload.attendanceRecords.length > 500) {
      setLocalError('Select at most 500 applicants per bulk attendance submission.');
      return;
    }
    await onSubmit?.(payload);
  };

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="bulk-attendance-title"
      onClick={() => {
        if (!submitting) onClose?.();
      }}
    >
      <div
        className="flex max-h-[90vh] w-full max-w-4xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 px-6 py-4">
          <div className="flex items-center gap-2">
            <ClipboardCheck className="h-5 w-5 text-blue-700" />
            <div>
              <h2 id="bulk-attendance-title" className="text-base font-bold text-slate-900">
                Bulk Placement Drive Attendance
              </h2>
              <p className="text-xs text-slate-500">
                Atomic submission for unmarked applicants of the selected placement drive.
              </p>
            </div>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex flex-1 flex-col overflow-hidden">
          <div className="flex-1 space-y-4 overflow-y-auto px-6 py-5">
            {(apiError || rosterError || localError) && (
              <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
                <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                <span>{apiError || rosterError || localError}</span>
              </div>
            )}

            <div className="flex flex-wrap items-end justify-between gap-3">
              <div className="w-full sm:min-w-[260px] sm:flex-1">
                <label className="block text-xs font-medium text-slate-700">
                  Placement Drive <span className="text-red-500">*</span>
                </label>
                <select
                  value={driveId}
                  onChange={(e) => setDriveId(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  <option value="">Choose placement drive...</option>
                  {drives.map((d) => (
                    <option key={d.id} value={d.id}>
                      {d.jobTitle} — {d.companyName} (#{d.id})
                    </option>
                  ))}
                </select>
              </div>

              {eligibleUnmarkedCount > 0 && (
                <div className="flex flex-wrap gap-2">
                  <button
                    type="button"
                    onClick={() => setAllUnmarkedStatus('PRESENT')}
                    className="rounded-lg border border-emerald-300 bg-emerald-50 px-3 py-2 text-xs font-semibold text-emerald-800 hover:bg-emerald-100"
                  >
                    Mark Remaining Present
                  </button>
                  <button
                    type="button"
                    onClick={() => setAllUnmarkedStatus('ABSENT')}
                    className="rounded-lg border border-red-300 bg-red-50 px-3 py-2 text-xs font-semibold text-red-800 hover:bg-red-100"
                  >
                    Mark Remaining Absent
                  </button>
                </div>
              )}
            </div>

            {loadingRoster ? (
              <div className="animate-pulse space-y-2">
                <div className="h-12 rounded-lg bg-slate-100" />
                <div className="h-12 rounded-lg bg-slate-100" />
              </div>
            ) : !driveId ? (
              <p className="rounded-lg border border-dashed border-slate-200 bg-slate-50 p-6 text-center text-xs text-slate-500">
                Select a placement drive above to load its applicants.
              </p>
            ) : rows.length === 0 ? (
              <p className="rounded-lg border border-dashed border-slate-200 bg-slate-50 p-6 text-center text-xs text-slate-500">
                No applicants found for this placement drive.
              </p>
            ) : (
              <div className="overflow-hidden rounded-xl border border-slate-200">
                <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-xs">
                  <thead className="bg-slate-50 text-left font-semibold text-slate-600">
                    <tr>
                      <th className="px-3 py-2.5">Include</th>
                      <th className="px-3 py-2.5">Applicant</th>
                      <th className="px-3 py-2.5">Application Status</th>
                      <th className="px-3 py-2.5">Attendance</th>
                      <th className="px-3 py-2.5">Remarks</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100">
                    {rows.map((row) => {
                      const rowDisabled = row.alreadyMarked || !row.eligible;
                      return (
                      <tr
                        key={row.applicationId}
                        className={rowDisabled ? 'bg-slate-50/70 opacity-75' : ''}
                      >
                        <td className="px-3 py-2.5">
                          <input
                            type="checkbox"
                            disabled={rowDisabled}
                            checked={Boolean(row.selected && !rowDisabled)}
                            aria-label={`Include ${row.studentName || `Application ${row.applicationId}`}`}
                            onChange={(e) => {
                              if (rowDisabled) return;
                              setRows((prev) =>
                                prev.map((r) =>
                                  r.applicationId === row.applicationId
                                    ? { ...r, selected: e.target.checked }
                                    : r
                                )
                              );
                            }}
                          />
                        </td>
                        <td className="px-3 py-2.5">
                          <p className="font-semibold text-slate-900">{row.studentName}</p>
                          <p className="text-slate-500">
                            {row.enrollmentNumber} · {row.branch} (App #{row.applicationId})
                          </p>
                        </td>
                        <td className="px-3 py-2.5">
                          <StatusBadge status={row.applicationStatus || 'UNKNOWN'} />
                        </td>
                        <td className="px-3 py-2.5">
                          {row.alreadyMarked ? (
                            <span className="inline-flex items-center gap-1">
                              <CheckCircle2 className="h-3.5 w-3.5 text-slate-500" />
                              Already {row.existingStatus}
                            </span>
                          ) : !row.eligible ? (
                            <span className="inline-block text-[11px] font-medium text-amber-700">
                              Ineligible — {row.ineligibleReason}
                            </span>
                          ) : (
                            <select
                              value={row.status}
                              onChange={(e) =>
                                setRows((prev) =>
                                  prev.map((r) =>
                                    r.applicationId === row.applicationId
                                      ? { ...r, status: e.target.value }
                                      : r
                                  )
                                )
                              }
                              className="rounded border border-slate-300 bg-white px-2 py-1 text-xs"
                            >
                              <option value="PRESENT">PRESENT</option>
                              <option value="ABSENT">ABSENT</option>
                            </select>
                          )}
                        </td>
                        <td className="px-3 py-2.5">
                          {!rowDisabled && (
                            <input
                              type="text"
                              maxLength={500}
                              placeholder="Optional note..."
                              value={row.remarks}
                              onChange={(e) =>
                                setRows((prev) =>
                                  prev.map((r) =>
                                    r.applicationId === row.applicationId
                                      ? { ...r, remarks: e.target.value }
                                      : r
                                  )
                                )
                              }
                              className="w-full rounded border border-slate-300 px-2 py-1 text-xs"
                            />
                          )}
                        </td>
                      </tr>
                      );
                    })}
                  </tbody>
                </table>
                </div>
              </div>
            )}
          </div>

          <div className="flex items-center justify-between border-t border-slate-200 bg-slate-50 px-6 py-4">
            <span className="text-xs text-slate-600">
              {selectedCount} selected for marking ({eligibleUnmarkedCount} eligible unmarked of {rows.length}
              {ineligibleUnmarkedCount > 0 ? `, ${ineligibleUnmarkedCount} ineligible` : ''})
            </span>
            <div className="flex gap-2">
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
                disabled={submitting || selectedCount === 0}
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
              >
                {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
                Submit Bulk Attendance
              </button>
            </div>
          </div>
        </form>
      </div>
    </div>
  );
}

export function EditAttendanceModal({
  open,
  record,
  loadingDetails = false,
  submitting = false,
  apiError = '',
  onClose,
  onSubmit,
}) {
  const [status, setStatus] = useState('PRESENT');
  const [remarks, setRemarks] = useState('');

  useEffect(() => {
    if (record) {
      setStatus(record.status || 'PRESENT');
      setRemarks(record.remarks || '');
    }
  }, [record]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !submitting) onClose?.();
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, submitting, onClose]);

  if (!open || !record) return null;

  const handleSubmit = async (e) => {
    e.preventDefault();
    await onSubmit?.(record.id, {
      status,
      remarks: remarks.trim() ? remarks.trim() : null,
    });
  };

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="edit-attendance-title"
      onClick={() => {
        if (!submitting) onClose?.();
      }}
    >
      <div
        className="w-full max-w-lg rounded-xl border border-slate-200 bg-white p-6 shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-3 border-b border-slate-100 pb-3">
          <div>
            <h2 id="edit-attendance-title" className="text-base font-bold text-slate-900">
              Edit Attendance Record
            </h2>
            <p className="text-xs text-slate-500">
              {record.studentName} ({record.enrollmentNumber}) · {record.companyName} —{' '}
              {record.jobTitle}
            </p>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Close modal"
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="mt-4 space-y-4">
          {loadingDetails && (
            <p className="text-xs text-slate-500">Refreshing latest record metadata...</p>
          )}
          {apiError && (
            <div className="flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs text-red-800">
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
              <span>{apiError}</span>
            </div>
          )}

          <div className="grid grid-cols-2 gap-3 rounded-lg bg-slate-50 p-3 text-xs">
            <div>
              <span className="text-slate-500">Current Status: </span>
              <StatusBadge status={record.status} />
            </div>
            <div className="text-slate-600">
              Marked By: <strong>{record.markedByName || 'Admin'}</strong>
            </div>
            <div className="col-span-2 text-slate-500">
              Marked At: {formatDateTime(record.markedAt)}
            </div>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">
              New Attendance Status
            </label>
            <select
              value={status}
              onChange={(e) => setStatus(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            >
              <option value="PRESENT">Present</option>
              <option value="ABSENT">Absent</option>
            </select>
          </div>

          <div>
            <label className="block text-xs font-medium text-slate-700">Remarks</label>
            <textarea
              rows={2}
              maxLength={500}
              value={remarks}
              onChange={(e) => setRemarks(e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
            />
          </div>

          <div className="flex justify-end gap-2 border-t border-slate-100 pt-4">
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
              disabled={submitting || isSelectedBlocked}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              Update Record
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
