import api from './api';

function getApiBaseUrl() {
  const raw = api.defaults?.baseURL || 'http://localhost:8080/api/v1';
  return String(raw).replace(/\/+$/, '');
}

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
  exchangeOAuthCode: async (code) => {
    const { data } = await api.post('/auth/oauth2/exchange', { code });
    return data.data;
  },
  getGoogleOAuthAuthorizeUrl: (portal = 'STUDENT') => {
    const normalizedPortal = encodeURIComponent(portal || 'STUDENT');
    return `${getApiBaseUrl()}/auth/oauth2/google/authorize?portal=${normalizedPortal}`;
  },
  checkGoogleOAuthEnabled: async (portal = 'STUDENT') => {
    try {
      const url = `${getApiBaseUrl()}/auth/oauth2/google/authorize?portal=${encodeURIComponent(portal || 'STUDENT')}`;
      const res = await fetch(url, {
        method: 'GET',
        redirect: 'manual',
        credentials: 'include',
      });
      return res.type === 'opaqueredirect' || res.status === 302;
    } catch {
      return false;
    }
  },
};
