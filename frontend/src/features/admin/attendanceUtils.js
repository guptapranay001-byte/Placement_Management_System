export const ATTENDANCE_STATUS_OPTIONS = [
  { value: '', label: 'All Attendance' },
  { value: 'PRESENT', label: 'Present' },
  { value: 'ABSENT', label: 'Absent' },
];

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

export function buildBulkAttendancePayload(driveId, rows = []) {
  const selected = rows.filter((row) => row.selected && !row.alreadyMarked);
  return {
    driveId: Number(driveId),
    attendanceRecords: selected.map((row) => ({
      applicationId: Number(row.applicationId),
      status: row.status,
      remarks: (row.remarks || '').trim() ? row.remarks.trim() : null,
    })),
  };
}
