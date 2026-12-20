import api from './api';

export const placementService = {
  getDrives: (params) => api.get('/drives', { params }).then((res) => res.data.data),
  getOpenDrives: (params) => api.get('/drives/open', { params }).then((res) => res.data.data),
  getOpenDriveById: (driveId) =>
    api.get(`/drives/open/${driveId}`).then((res) => res.data.data),
  getDriveById: (driveId) => api.get(`/drives/${driveId}`).then((res) => res.data.data),
  createDrive: (payload) => api.post('/drives', payload).then((res) => res.data.data),
  updateDrive: (driveId, payload) => api.put(`/drives/${driveId}`, payload).then((res) => res.data.data),
  updateDriveStatus: (driveId, payload) =>
    api.patch(`/drives/${driveId}/status`, payload).then((res) => res.data.data),
  deleteDrive: (driveId) => api.delete(`/drives/${driveId}`).then((res) => res.data),
  checkEligibility: (driveId) =>
    api.get(`/drives/${driveId}/eligibility`).then((res) => res.data.data),
};
