import api from './api';

export const companyService = {
  createProfile: (payload) =>
    api.post('/companies/me', payload).then((res) => res.data.data),

  getOwnProfile: () =>
    api.get('/companies/me').then((res) => res.data.data),

  updateOwnProfile: (payload) =>
    api.put('/companies/me', payload).then((res) => res.data.data),

  updateOwnRecruiterInfo: (recruiterInfo) =>
    api.patch('/companies/me/recruiter', { recruiterInfo }).then((res) => res.data.data),

  createCompanyByAdmin: (payload) =>
    api.post('/companies', payload).then((res) => res.data.data),

  listUnprofiledUsers: (params) =>
    api.get('/companies/unprofiled-users', { params }).then((res) => res.data.data),

  listCompanies: (params) =>
    api.get('/companies', { params }).then((res) => res.data.data),

  getCompanyById: (companyId) =>
    api.get(`/companies/${companyId}`).then((res) => res.data.data),

  updateCompanyByAdmin: (companyId, payload) =>
    api.put(`/companies/${companyId}`, payload).then((res) => res.data.data),

  updateCompanyVerification: (companyId, payload) =>
    api.patch(`/companies/${companyId}/verification`, payload).then((res) => res.data.data),

  updateCompanyAccountStatus: (companyId, enabled) =>
    api.patch(`/companies/${companyId}/account-status`, { enabled }).then((res) => res.data.data),

  deleteCompanyByAdmin: (companyId) =>
    api.delete(`/companies/${companyId}`).then((res) => res.data),
};
