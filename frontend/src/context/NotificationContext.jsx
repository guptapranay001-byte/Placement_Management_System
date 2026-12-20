import { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { notificationService } from '../services/notificationService';
import { useAuth } from '../hooks/useAuth';

const NotificationContext = createContext(null);

export function NotificationProvider({ children }) {
  const { isAuthenticated, user } = useAuth();
  const [unreadCount, setUnreadCount] = useState(0);
  const [recentNotifications, setRecentNotifications] = useState([]);
  const [previewLoading, setPreviewLoading] = useState(false);
  const [previewError, setPreviewError] = useState('');
  const [syncVersion, setSyncVersion] = useState(0);

  const refreshUnreadCount = useCallback(async () => {
    if (!isAuthenticated) {
      setUnreadCount(0);
      return 0;
    }
    try {
      const res = await notificationService.getUnreadCount();
      const count = res?.unreadCount ?? 0;
      setUnreadCount(count);
      return count;
    } catch {
      return unreadCount;
    }
  }, [isAuthenticated, unreadCount]);

  const loadRecentPreview = useCallback(async () => {
    if (!isAuthenticated) return;
    setPreviewLoading(true);
    setPreviewError('');
    try {
      const [countRes, listRes] = await Promise.all([
        notificationService.getUnreadCount(),
        notificationService.getMyNotifications({
          page: 0,
          size: 5,
          sort: 'createdAt,desc',
        }),
      ]);
      setUnreadCount(countRes?.unreadCount ?? 0);
      setRecentNotifications(listRes?.content || []);
    } catch {
      setPreviewError('Unable to load recent notifications');
    } finally {
      setPreviewLoading(false);
    }
  }, [isAuthenticated]);

  const notifyChanged = useCallback(async () => {
    setSyncVersion((v) => v + 1);
    await refreshUnreadCount();
  }, [refreshUnreadCount]);

  useEffect(() => {
    if (!isAuthenticated || !user?.id) {
      setUnreadCount(0);
      setRecentNotifications([]);
      return;
    }
    let active = true;
    notificationService
      .getUnreadCount()
      .then((res) => {
        if (active) setUnreadCount(res?.unreadCount ?? 0);
      })
      .catch(() => {
        if (active) setUnreadCount(0);
      });
    return () => {
      active = false;
    };
  }, [isAuthenticated, user?.id]);

  return (
    <NotificationContext.Provider
      value={{
        unreadCount,
        setUnreadCount,
        recentNotifications,
        setRecentNotifications,
        previewLoading,
        previewError,
        syncVersion,
        refreshUnreadCount,
        loadRecentPreview,
        notifyChanged,
      }}
    >
      {children}
    </NotificationContext.Provider>
  );
}

export function useNotifications() {
  return useContext(NotificationContext);
}
