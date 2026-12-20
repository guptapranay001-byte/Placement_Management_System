import api from './api';

export const adminUserService = {
  createBranchAdmin: async (payload) => {
    const body = {
      fullName: payload.fullName,
      email: payload.email,
      password: payload.password,
      branch: payload.branch,
    };
    const { data } = await api.post('/admin/users/branch-admins', body);
    return data.data;
  },

  listAdminUsers: async (params = {}) => {
    const { data } = await api.get('/admin/users', { params });
    return data.data;
  },

  getAdminUserById: async (userId) => {
    const { data } = await api.get(`/admin/users/${userId}`);
    return data.data;
  },

  updateBranchAdmin: async (userId, payload) => {
    const body = {
      fullName: payload.fullName,
      email: payload.email,
      branch: payload.branch,
      ...(payload.password ? { password: payload.password } : {}),
    };
    const { data } = await api.put(`/admin/users/${userId}`, body);
    return data.data;
  },

  changeBranch: async (userId, branch) => {
    const { data } = await api.patch(`/admin/users/${userId}/branch`, { branch });
    return data.data;
  },

  updateStatus: async (userId, enabled) => {
    const { data } = await api.patch(`/admin/users/${userId}/status`, { enabled });
    return data.data;
  },
};
