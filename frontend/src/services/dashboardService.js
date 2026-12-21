import api from './api';

export const dashboardService = {
  getStudentDashboard: () => api.get('/dashboard/student').then((res) => res.data.data),
  getCompanyDashboard: () => api.get('/dashboard/company').then((res) => res.data.data),
  getAdminDashboard: () => api.get('/dashboard/admin').then((res) => res.data.data),
  getBranchAdminDashboard: () => api.get('/dashboard/branch-admin').then((res) => res.data.data),
};
