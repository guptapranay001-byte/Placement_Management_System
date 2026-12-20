import api from './api';

export const interviewService = {
  scheduleCompanyInterview: (payload) =>
    api.post('/interviews/company', payload).then((res) => res.data.data),

  getCompanyInterviews: (params) =>
    api.get('/interviews/company', { params }).then((res) => res.data.data),

  getCompanyInterviewById: (interviewId) =>
    api.get(`/interviews/company/${interviewId}`).then((res) => res.data.data),

  updateCompanyInterview: (interviewId, payload) =>
    api.put(`/interviews/company/${interviewId}`, payload).then((res) => res.data.data),

  updateCompanyInterviewStatus: (interviewId, payload) =>
    api.patch(`/interviews/company/${interviewId}/status`, payload).then((res) => res.data.data),

  submitCompanyInterviewFeedback: (interviewId, payload) =>
    api.patch(`/interviews/company/${interviewId}/feedback`, payload).then((res) => res.data.data),

  scheduleAdminInterview: (payload) =>
    api.post('/interviews', payload).then((res) => res.data.data),

  getAdminInterviews: (params) =>
    api.get('/interviews', { params }).then((res) => res.data.data),

  getAdminInterviewById: (interviewId) =>
    api.get(`/interviews/${interviewId}`).then((res) => res.data.data),

  updateAdminInterview: (interviewId, payload) =>
    api.put(`/interviews/${interviewId}`, payload).then((res) => res.data.data),

  updateAdminInterviewStatus: (interviewId, payload) =>
    api.patch(`/interviews/${interviewId}/status`, payload).then((res) => res.data.data),

  submitAdminInterviewFeedback: (interviewId, payload) =>
    api.patch(`/interviews/${interviewId}/feedback`, payload).then((res) => res.data.data),

  deleteAdminInterview: (interviewId) =>
    api.delete(`/interviews/${interviewId}`).then((res) => res.data),

  getMyInterviews: (params) =>
    api.get('/interviews/me', { params }).then((res) => res.data.data),

  getMyInterviewById: (interviewId) =>
    api.get(`/interviews/me/${interviewId}`).then((res) => res.data.data),
};
