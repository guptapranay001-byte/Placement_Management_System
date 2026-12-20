import api from './api';

export const studentService = {
  getProfile: () => api.get('/students/me').then((res) => res.data.data),
  createProfile: (payload) => api.post('/students/me', payload).then((res) => res.data.data),
  updateProfile: (payload) => api.put('/students/me', payload).then((res) => res.data.data),
  updateSkills: (skills) =>
    api.patch('/students/me/skills', { skills }).then((res) => res.data.data),
  updateCertifications: (certifications) =>
    api.patch('/students/me/certifications', { certifications }).then((res) => res.data.data),
  getCompletion: () => api.get('/students/me/completion').then((res) => res.data.data),

  createStudentByAdmin: (payload) =>
    api.post('/students', payload).then((res) => res.data.data),
  listUnprofiledUsers: (params) =>
    api.get('/students/unprofiled-users', { params }).then((res) => res.data.data),
  listStudents: (params) =>
    api.get('/students', { params }).then((res) => res.data.data),
  getStudentById: (studentId) =>
    api.get(`/students/${studentId}`).then((res) => res.data.data),
  updateStudentByAdmin: (studentId, payload) =>
    api.put(`/students/${studentId}`, payload).then((res) => res.data.data),
  updateStudentVerificationStatus: (studentId, payload) =>
    api.patch(`/students/${studentId}/verification`, payload).then((res) => res.data.data),
  updateStudentPlacementStatus: (studentId, payload) =>
    api.patch(`/students/${studentId}/placement-status`, payload).then((res) => res.data.data),
  deleteStudentByAdmin: (studentId) =>
    api.delete(`/students/${studentId}`).then((res) => res.data),
};
