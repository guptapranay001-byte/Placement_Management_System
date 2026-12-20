import api from './api';

export const applicationService = {
  applyToDrive: (driveId) =>
    api.post('/applications', { driveId }).then((res) => res.data.data),
  getMyApplications: (params) =>
    api.get('/applications/me', { params }).then((res) => res.data.data),
  getMyApplicationById: (applicationId) =>
    api.get(`/applications/${applicationId}`).then((res) => res.data.data),
  withdrawApplication: (applicationId) =>
    api.patch(`/applications/${applicationId}/withdraw`).then((res) => res.data.data),
  getCompanyApplications: (params) =>
    api.get('/applications/company', { params }).then((res) => res.data.data),
  getCompanyDriveApplications: (driveId, params) =>
    api.get(`/applications/company/drives/${driveId}`, { params }).then((res) => res.data.data),
  updateCompanyApplicationStatus: (applicationId, payload) =>
    api.patch(`/applications/company/${applicationId}/status`, payload).then((res) => res.data.data),
  getAdminApplications: (params) =>
    api.get('/applications/admin', { params }).then((res) => res.data.data),
  getAdminApplicationById: (applicationId) =>
    api.get(`/applications/admin/${applicationId}`).then((res) => res.data.data),
  updateAdminApplicationStatus: (applicationId, payload) =>
    api.patch(`/applications/admin/${applicationId}/status`, payload).then((res) => res.data.data),
  getAdminDriveApplicants: (driveId, params) =>
    api.get(`/applications/admin/drives/${driveId}`, { params }).then((res) => res.data.data),
};
