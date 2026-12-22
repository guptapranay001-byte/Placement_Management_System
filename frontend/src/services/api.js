import axios from 'axios';
import { tokenStorage } from '../utils/tokenStorage';

const rawBaseUrl = import.meta.env.VITE_API_BASE_URL || 'http://localhost:8080/api/v1';
export const API_BASE_URL = rawBaseUrl.replace(/\/+$/, '');

const api = axios.create({
  baseURL: API_BASE_URL,
});

let refreshPromise = null;
let authFailureHandler = null;
let authSessionHandler = null;

export function setAuthFailureHandler(handler) {
  authFailureHandler = typeof handler === 'function' ? handler : null;
}

export function setAuthSessionHandler(handler) {
  authSessionHandler = typeof handler === 'function' ? handler : null;
}

function handleTerminalAuthFailure() {
  tokenStorage.clear();
  if (authFailureHandler) {
    authFailureHandler();
  }
}

function isAuthEndpoint(url = '') {
  return (
    url.includes('/auth/login') ||
    url.includes('/auth/register') ||
    url.includes('/auth/verify-email') ||
    url.includes('/auth/resend-otp') ||
    url.includes('/auth/refresh') ||
    url.includes('/auth/oauth2/') ||
    (url.includes('/auth/logout') && !url.includes('/auth/logout-all'))
  );
}

api.interceptors.request.use((config) => {
  const token = tokenStorage.getAccessToken();
  if (token) {
    if (typeof config.headers?.set === 'function') {
      config.headers.set('Authorization', `Bearer ${token}`);
    } else {
      config.headers = {
        ...config.headers,
        Authorization: `Bearer ${token}`,
      };
    }
  }

  // Let the browser set multipart/form-data boundary automatically for FormData uploads
  if (config.data instanceof FormData) {
    if (typeof config.headers?.delete === 'function') {
      config.headers.delete('Content-Type');
    } else if (config.headers) {
      delete config.headers['Content-Type'];
    }
  } else if (
    config.data !== undefined &&
    config.data !== null &&
    !(config.data instanceof Blob) &&
    !(config.headers && (typeof config.headers.has === 'function' ? config.headers.has('Content-Type') : config.headers['Content-Type']))
  ) {
    if (typeof config.headers?.set === 'function') {
      config.headers.set('Content-Type', 'application/json');
    } else {
      config.headers = {
        ...config.headers,
        'Content-Type': 'application/json',
      };
    }
  }

  return config;
});

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error.config;
    const status = error.response?.status;

    if (
      status !== 401 ||
      !originalRequest ||
      originalRequest._retry ||
      isAuthEndpoint(originalRequest.url)
    ) {
      return Promise.reject(error);
    }

    const storedRefreshToken = tokenStorage.getRefreshToken();
    if (!storedRefreshToken) {
      handleTerminalAuthFailure();
      return Promise.reject(error);
    }

    originalRequest._retry = true;

    try {
      if (!refreshPromise) {
        refreshPromise = axios
          .post(`${API_BASE_URL}/auth/refresh`, { refreshToken: storedRefreshToken })
          .then((res) => {
            const payload = res.data?.data;
            if (!payload?.accessToken) {
              throw new Error('Refresh response did not include an access token');
            }
            tokenStorage.setSession(payload);
            if (authSessionHandler) {
              authSessionHandler(payload);
            }
            return payload.accessToken;
          })
          .catch((refreshError) => {
            handleTerminalAuthFailure();
            throw refreshError;
          })
          .finally(() => {
            refreshPromise = null;
          });
      }

      const newAccessToken = await refreshPromise;
      if (typeof originalRequest.headers?.set === 'function') {
        originalRequest.headers.set('Authorization', `Bearer ${newAccessToken}`);
      } else {
        originalRequest.headers = {
          ...originalRequest.headers,
          Authorization: `Bearer ${newAccessToken}`,
        };
      }
      return api(originalRequest);
    } catch (refreshError) {
      return Promise.reject(refreshError);
    }
  }
);

/**
 * Helper for multipart/form-data requests such as PDF resume and offer-letter uploads.
 */
export function uploadMultipart(url, formData, config = {}) {
  const method = (config.method || 'post').toLowerCase();
  return api.request({
    ...config,
    method,
    url,
    data: formData,
  });
}

/**
 * Helper for binary downloads such as PDF resumes and offer letters.
 */
export function downloadBlob(url, config = {}) {
  return api.get(url, {
    ...config,
    responseType: 'blob',
  });
}

export default api;
