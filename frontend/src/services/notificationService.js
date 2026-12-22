import api from './api';

export const notificationService = {
  getMyNotifications: (params) =>
    api.get('/notifications', { params }).then((res) => res.data.data),

  getMyNotificationById: (notificationId) =>
    api.get(`/notifications/${notificationId}`).then((res) => res.data.data),

  getUnreadCount: () =>
    api.get('/notifications/unread-count').then((res) => res.data.data),

  markAsRead: (notificationId) =>
    api.patch(`/notifications/${notificationId}/read`).then((res) => res.data.data),

  markAllAsRead: () =>
    api.patch('/notifications/read-all').then((res) => res.data.data),

  deleteNotification: (notificationId) =>
    api.delete(`/notifications/${notificationId}`).then((res) => res.data),

  deleteReadNotifications: () =>
    api.delete('/notifications/read').then((res) => res.data.data),

  createAnnouncement: (payload) =>
    api.post('/notifications/admin/announcements', payload).then((res) => res.data.data),

  updateAnnouncement: (announcementId, payload) =>
    api
      .put(`/notifications/admin/announcements/${announcementId}`, payload)
      .then((res) => res.data.data),

  deleteAnnouncement: (announcementId) =>
    api.delete(`/notifications/admin/announcements/${announcementId}`).then((res) => res.data),

  getAdminNotifications: (params) =>
    api.get('/notifications/admin', { params }).then((res) => res.data.data),

  getAdminAnnouncements: (params) =>
    api.get('/notifications/admin/announcements', { params }).then((res) => res.data.data),
};
