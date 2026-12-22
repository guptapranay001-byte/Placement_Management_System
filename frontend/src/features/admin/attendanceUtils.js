export const ATTENDANCE_STATUS_OPTIONS = [
  { value: '', label: 'All Attendance' },
  { value: 'PRESENT', label: 'Present' },
  { value: 'ABSENT', label: 'Absent' },
];

export const INELIGIBLE_ATTENDANCE_STATUSES = Object.freeze([
  'WITHDRAWN',
  'REJECTED',
  'CANCELLED',
]);

const INELIGIBLE_ATTENDANCE_STATUS_SET = new Set(INELIGIBLE_ATTENDANCE_STATUSES);

export function isApplicationAttendanceEligible(applicationStatus) {
  const normalized = String(applicationStatus || '').trim().toUpperCase();
  return Boolean(normalized) && !INELIGIBLE_ATTENDANCE_STATUS_SET.has(normalized);
}

export function getIneligibleAttendanceReason(applicationStatus) {
  const normalized = String(applicationStatus || '').trim().toUpperCase();
  if (normalized && !INELIGIBLE_ATTENDANCE_STATUS_SET.has(normalized)) {
    return null;
  }
  if (!normalized) {
    return 'Attendance cannot be marked for applications with an unknown status.';
  }
  return `Attendance cannot be marked for ${normalized} applications.`;
}

export function validateMarkAttendanceForm(form) {
  const errors = {};
  if (!form.applicationId || Number.isNaN(Number(form.applicationId))) {
    errors.applicationId = 'Application is required';
  }
  if (!form.status) {
    errors.status = 'Attendance status is required';
  }
  if ((form.remarks || '').length > 500) {
    errors.remarks = 'Remarks must not exceed 500 characters';
  }
  return errors;
}

export function buildBulkAttendanceRows(applications = [], existingAttendance = []) {
  const markedMap = new Map();
  for (const rec of existingAttendance || []) {
    if (rec?.applicationId != null) {
      markedMap.set(rec.applicationId, rec);
    }
  }

  return (applications || []).map((app) => {
    const existing = markedMap.get(app.id);
    const eligible = isApplicationAttendanceEligible(app.status);
    return {
      applicationId: app.id,
      studentName: app.studentName,
      enrollmentNumber: app.enrollmentNumber,
      branch: app.branch,
      applicationStatus: app.status || null,
      alreadyMarked: Boolean(existing),
      existingStatus: existing?.status || null,
      eligible,
      ineligibleReason: getIneligibleAttendanceReason(app.status),
      selected: !existing && eligible,
      status: 'PRESENT',
      remarks: '',
    };
  });
}

export function applyBulkStatusToEligibleRows(rows = [], targetStatus) {
  return (rows || []).map((row) =>
    row.alreadyMarked || !row.eligible
      ? row
      : { ...row, selected: true, status: targetStatus }
  );
}

export function buildBulkAttendancePayload(driveId, rows = []) {
  const selected = (rows || []).filter((row) => {
    if (!row?.selected || row.alreadyMarked || row.eligible === false) {
      return false;
    }
    if (row.applicationStatus !== undefined && row.applicationStatus !== null) {
      return isApplicationAttendanceEligible(row.applicationStatus);
    }
    return true;
  });
  return {
    driveId: Number(driveId),
    attendanceRecords: selected.map((row) => ({
      applicationId: Number(row.applicationId),
      status: row.status,
      remarks: (row.remarks || '').trim() ? row.remarks.trim() : null,
    })),
  };
}
