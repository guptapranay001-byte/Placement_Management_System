import api, { downloadBlob, uploadMultipart } from './api';

function buildResumeFormData(file) {
  const formData = new FormData();
  formData.append('file', file);
  return formData;
}

export const resumeService = {
  uploadResume: (file, config = {}) =>
    uploadMultipart('/resumes/me', buildResumeFormData(file), {
      ...config,
      method: 'post',
    }).then((res) => res.data.data),

  replaceResume: (file, config = {}) =>
    uploadMultipart('/resumes/me', buildResumeFormData(file), {
      ...config,
      method: 'put',
    }).then((res) => res.data.data),

  getCurrentResume: () =>
    api.get('/resumes/me').then((res) => res.data.data),

  downloadCurrentResume: (config = {}) =>
    downloadBlob('/resumes/me/download', config),

  getVersionHistory: () =>
    api.get('/resumes/me/versions').then((res) => res.data.data),

  downloadVersion: (versionId, config = {}) =>
    downloadBlob(`/resumes/me/versions/${versionId}/download`, config),

  deleteCurrentResume: () =>
    api.delete('/resumes/me').then((res) => res.data),

  downloadStudentResumeByAdmin: (studentId, config = {}) =>
    downloadBlob(`/resumes/students/${studentId}/download`, config),

  getStudentCurrentResumeByAdmin: (studentId) =>
    api.get(`/resumes/students/${studentId}`).then((res) => res.data.data),

  getStudentResumeVersionsByAdmin: (studentId) =>
    api.get(`/resumes/students/${studentId}/versions`).then((res) => res.data.data),

  downloadStudentResumeVersionByAdmin: (studentId, versionId, config = {}) =>
    downloadBlob(`/resumes/students/${studentId}/versions/${versionId}/download`, config),
};
