import api from './api';

export const attendanceService = {
  markAttendance: (payload) =>
    api.post('/attendance', payload).then((res) => res.data.data),

  markBulkAttendance: (payload) =>
    api.post('/attendance/bulk', payload).then((res) => res.data.data),

  listAttendanceForAdmin: (params) =>
    api.get('/attendance', { params }).then((res) => res.data.data),

  getAttendanceForAdmin: (attendanceId) =>
    api.get(`/attendance/${attendanceId}`).then((res) => res.data.data),

  updateAttendance: (attendanceId, payload) =>
    api.put(`/attendance/${attendanceId}`, payload).then((res) => res.data.data),

  deleteAttendance: (attendanceId) =>
    api.delete(`/attendance/${attendanceId}`).then((res) => res.data),

  listDriveAttendance: (driveId, params) =>
    api.get(`/attendance/drives/${driveId}`, { params }).then((res) => res.data.data),

  getDriveAttendanceSummary: (driveId) =>
    api.get(`/attendance/drives/${driveId}/summary`).then((res) => res.data.data),

  getMyAttendance: (params) =>
    api.get('/attendance/me', { params }).then((res) => res.data.data),

  getMyAttendanceSummary: () =>
    api.get('/attendance/me/summary').then((res) => res.data.data),
};
