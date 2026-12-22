import api from './api';

export const authService = {
  register: async (payload) => {
    const { data } = await api.post('/auth/register', payload);
    return data.data;
  },
  verifyEmail: async ({ email, otp }) => {
    const { data } = await api.post('/auth/verify-email', { email, otp });
    return data.data;
  },
  resendOtp: async ({ email }) => {
    const { data } = await api.post('/auth/resend-otp', { email });
    return data.data;
  },
  login: async (payload) => {
    const body = {
      email: payload.email,
      password: payload.password,
      ...(payload.expectedPortal ? { expectedPortal: payload.expectedPortal } : {}),
      ...(payload.expectedRole ? { expectedRole: payload.expectedRole } : {}),
    };
    const { data } = await api.post('/auth/login', body);
    return data.data;
  },
  refresh: async (refreshToken) => {
    const { data } = await api.post('/auth/refresh', { refreshToken });
    return data.data;
  },
  logout: async (refreshToken) => {
    const { data } = await api.post('/auth/logout', { refreshToken });
    return data;
  },
  logoutAll: async () => {
    const { data } = await api.post('/auth/logout-all');
    return data;
  },
  getCurrentUser: async () => {
    const { data } = await api.get('/auth/me');
    return data.data;
  },
};
