import api from './api';

export const analyticsService = {
  getPlacementAnalytics: (params) =>
    api.get('/analytics/placement', { params }).then((res) => res.data.data),

  getCompanyAnalytics: (params) =>
    api.get('/analytics/companies', { params }).then((res) => res.data.data),

  getPackageAnalytics: (params) =>
    api.get('/analytics/packages', { params }).then((res) => res.data.data),

  getRecruitmentTrends: (params) =>
    api.get('/analytics/recruitment-trends', { params }).then((res) => res.data.data),

  getApplicationAnalytics: (params) =>
    api.get('/analytics/applications', { params }).then((res) => res.data.data),
};
