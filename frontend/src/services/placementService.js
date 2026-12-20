import api from './api';

export const placementService = {
  getDrives: (params) => api.get('/drives', { params }).then((res) => res.data.data),
  getOpenDrives: (params) => api.get('/drives/open', { params }).then((res) => res.data.data),
  getDriveById: (driveId) => api.get(`/drives/${driveId}`).then((res) => res.data.data),
  createDrive: (payload) => api.post('/drives', payload).then((res) => res.data.data),
  updateDrive: (driveId, payload) => api.put(`/drives/${driveId}`, payload).then((res) => res.data.data),
  updateDriveStatus: (driveId, payload) =>
    api.patch(`/drives/${driveId}/status`, payload).then((res) => res.data.data),
  deleteDrive: (driveId) => api.delete(`/drives/${driveId}`).then((res) => res.data),
  checkEligibility: (driveId) =>
    api.get(`/drives/${driveId}/eligibility`).then((res) => res.data.data),

  /**
   * Resolves an open drive for authenticated STUDENT users without hitting the admin-only
   * GET /drives/{driveId} endpoint.
   */
  findOpenDriveByIdForStudent: async (driveId) => {
    const targetId = Number(driveId);
    if (!Number.isFinite(targetId)) return null;

    let page = 0;
    let totalPages = 1;
    while (page < totalPages && page < 5) {
      const paged = await api
        .get('/drives/open', { params: { page, size: 50 } })
        .then((res) => res.data.data);
      const match = (paged?.content || []).find((drive) => drive.id === targetId);
      if (match) return match;
      totalPages = paged?.totalPages || 0;
      page += 1;
    }
    return null;
  },
};
