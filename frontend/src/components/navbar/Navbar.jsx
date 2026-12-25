import { useEffect, useRef, useState } from 'react';
import { Bell, Check, CheckCheck, LogOut, MonitorOff, ArrowRight, Menu } from 'lucide-react';
import { Link, useNavigate } from 'react-router-dom';
import { useAuth } from '../../hooks/useAuth';
import { useNotifications } from '../../context/NotificationContext';
import { formatUserRoleLabel, getLoginRouteForRole } from '../../utils/roleRoutes';
import { notificationService } from '../../services/notificationService';
import {
  formatRelativeTime,
  getNotificationCenterPath,
  resolveNotificationAction,
} from '../../features/notification/notificationUtils';
import { NotificationTypeIcon } from '../../features/notification/NotificationTypeBadge';

export function Navbar({ onMenuToggle }) {
  const { user, logout, logoutAll } = useAuth();
  const navigate = useNavigate();
  const notifContext = useNotifications();

  const [dropdownOpen, setDropdownOpen] = useState(false);
  const [busyId, setBusyId] = useState('');
  const [loggingOut, setLoggingOut] = useState(false);
  const dropdownRef = useRef(null);

  const unreadCount = notifContext?.unreadCount ?? 0;
  const recentNotifications = notifContext?.recentNotifications || [];
  const previewLoading = notifContext?.previewLoading ?? false;
  const previewError = notifContext?.previewError ?? '';
  const centerPath = getNotificationCenterPath(user?.role);

  useEffect(() => {
    if (!dropdownOpen) return undefined;
    const handleOutsideClick = (event) => {
      if (dropdownRef.current && !dropdownRef.current.contains(event.target)) {
        setDropdownOpen(false);
      }
    };
    const handleKeyDown = (event) => {
      if (event.key === 'Escape') {
        setDropdownOpen(false);
      }
    };
    document.addEventListener('mousedown', handleOutsideClick);
    window.addEventListener('keydown', handleKeyDown);
    return () => {
      document.removeEventListener('mousedown', handleOutsideClick);
      window.removeEventListener('keydown', handleKeyDown);
    };
  }, [dropdownOpen]);

  const handleToggleDropdown = async () => {
    const nextOpen = !dropdownOpen;
    setDropdownOpen(nextOpen);
    if (nextOpen) {
      await notifContext?.loadRecentPreview?.();
    }
  };

  const handleMarkItemRead = async (notificationId, event) => {
    event?.stopPropagation();
    setBusyId(notificationId);
    try {
      await notificationService.markAsRead(notificationId);
      await notifContext?.loadRecentPreview?.();
      await notifContext?.notifyChanged?.();
    } finally {
      setBusyId('');
    }
  };

  const handleMarkAllRead = async () => {
    if (unreadCount === 0) return;
    setBusyId('all');
    try {
      await notificationService.markAllAsRead();
      await notifContext?.loadRecentPreview?.();
      await notifContext?.notifyChanged?.();
    } finally {
      setBusyId('');
    }
  };

  const handleNotificationClick = async (note) => {
    if (!note.isRead) {
      try {
        await notificationService.markAsRead(note.id);
        await notifContext?.notifyChanged?.();
      } catch {
        // Proceed with navigation cleanly
      }
    }
    setDropdownOpen(false);
    const { externalUrl, internalPath } = resolveNotificationAction(
      note.actionUrl,
      user?.role
    );
    if (externalUrl) {
      window.open(externalUrl, '_blank', 'noopener,noreferrer');
      return;
    }
    if (internalPath) {
      navigate(internalPath);
      return;
    }
    navigate(centerPath);
  };

  const executeSignOut = async (signOutFn) => {
    if (loggingOut) return;
    setLoggingOut(true);
    const currentRole = user?.role;
    try {
      await signOutFn();
    } catch {
      // Safe fallback; AuthContext also clears session state.
    } finally {
      setLoggingOut(false);
      navigate(getLoginRouteForRole(currentRole), { replace: true });
    }
  };

  const handleLogout = () => executeSignOut(logout);

  const handleLogoutAll = () => executeSignOut(logoutAll);

  return (
    <header className="flex h-16 shrink-0 items-center justify-between gap-2 border-b border-slate-200 bg-white px-4 sm:px-6">
      <div className="flex min-w-0 items-center gap-2.5">
        <button
          type="button"
          onClick={onMenuToggle}
          aria-label="Open navigation menu"
          className="rounded-lg border border-slate-200 p-2 text-slate-600 hover:bg-slate-100 hover:text-slate-900 md:hidden"
        >
          <Menu className="h-4 w-4" />
        </button>
        <span className="truncate text-sm font-medium text-slate-600 sm:hidden">
          PlaceTrack Portal
        </span>
        <span className="hidden truncate text-sm font-medium text-slate-600 sm:inline">
          College Placement Cell Portal
        </span>
      </div>

      <div className="flex shrink-0 items-center gap-2.5 sm:gap-4">
        {/* Notification Bell Dropdown */}
        {user && (
          <div className="relative" ref={dropdownRef}>
            <button
              type="button"
              onClick={handleToggleDropdown}
              aria-label={`Notifications (${unreadCount} unread)`}
              aria-expanded={dropdownOpen}
              className="relative rounded-lg border border-slate-200 p-2 text-slate-600 hover:bg-slate-100 hover:text-slate-900"
            >
              <Bell className="h-4 w-4" />
              {unreadCount > 0 && (
                <span className="absolute -top-1.5 -right-1.5 flex h-5 min-w-[20px] items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-bold text-white">
                  {unreadCount > 99 ? '99+' : unreadCount}
                </span>
              )}
            </button>

            {dropdownOpen && (
              <div className="absolute right-0 z-50 mt-2 w-[calc(100vw-2rem)] max-w-sm overflow-hidden rounded-xl border border-slate-200 bg-white shadow-xl sm:w-96 sm:max-w-none">
                <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3">
                  <div>
                    <h3 className="text-sm font-semibold text-slate-900">
                      Notifications
                    </h3>
                    <p className="text-[11px] text-slate-500">
                      {unreadCount} unread message{unreadCount === 1 ? '' : 's'}
                    </p>
                  </div>
                  <button
                    type="button"
                    disabled={unreadCount === 0 || busyId === 'all'}
                    onClick={handleMarkAllRead}
                    className="inline-flex items-center gap-1 text-xs font-semibold text-blue-700 hover:underline disabled:opacity-40"
                  >
                    <CheckCheck className="h-3.5 w-3.5" />
                    Mark all read
                  </button>
                </div>

                <div className="max-h-80 overflow-y-auto">
                  {previewLoading ? (
                    <div className="space-y-2 p-4">
                      {[1, 2, 3].map((i) => (
                        <div
                          key={i}
                          className="h-14 animate-pulse rounded-lg bg-slate-100"
                        />
                      ))}
                    </div>
                  ) : previewError ? (
                    <p className="px-4 py-6 text-center text-xs text-red-600">
                      {previewError}
                    </p>
                  ) : recentNotifications.length === 0 ? (
                    <div className="px-4 py-8 text-center">
                      <Bell className="mx-auto h-6 w-6 text-slate-400" />
                      <p className="mt-2 text-xs font-medium text-slate-600">
                        No notifications yet.
                      </p>
                    </div>
                  ) : (
                    <ul className="divide-y divide-slate-100">
                      {recentNotifications.map((note) => (
                        <li
                          key={note.id}
                          className={`transition ${
                            note.isRead ? 'bg-white' : 'bg-blue-50/40'
                          }`}
                        >
                          <div
                            role="button"
                            tabIndex={0}
                            onClick={() => handleNotificationClick(note)}
                            onKeyDown={(e) => {
                              if (e.key === 'Enter' || e.key === ' ') {
                                e.preventDefault();
                                handleNotificationClick(note);
                              }
                            }}
                            className="flex cursor-pointer items-start gap-3 px-4 py-3 text-left hover:bg-slate-50"
                          >
                            <NotificationTypeIcon
                              notificationType={note.notificationType}
                              size="sm"
                            />
                            <div className="min-w-0 flex-1">
                              <div className="flex items-center justify-between gap-2">
                                <p
                                  className={`truncate text-xs ${
                                    note.isRead
                                      ? 'font-medium text-slate-800'
                                      : 'font-bold text-slate-950'
                                  }`}
                                >
                                  {note.title}
                                </p>
                                {!note.isRead && (
                                  <button
                                    type="button"
                                    disabled={busyId === note.id}
                                    onClick={(e) => handleMarkItemRead(note.id, e)}
                                    title="Mark as read"
                                    aria-label="Mark notification as read"
                                    className="rounded p-1 text-blue-700 hover:bg-blue-100"
                                  >
                                    <Check className="h-3 w-3" />
                                  </button>
                                )}
                              </div>
                              <p className="mt-0.5 line-clamp-2 text-[11px] text-slate-600">
                                {note.message}
                              </p>
                              <p className="mt-1 text-[10px] text-slate-400">
                                {formatRelativeTime(note.createdAt)}
                              </p>
                            </div>
                          </div>
                        </li>
                      ))}
                    </ul>
                  )}
                </div>

                <div className="border-t border-slate-100 bg-slate-50 px-4 py-2.5 text-center">
                  <Link
                    to={centerPath}
                    onClick={() => setDropdownOpen(false)}
                    className="inline-flex items-center gap-1 text-xs font-semibold text-blue-700 hover:underline"
                  >
                    View All Notifications
                    <ArrowRight className="h-3.5 w-3.5" />
                  </Link>
                </div>
              </div>
            )}
          </div>
        )}

        {user && (
          <div className="hidden text-right sm:block">
            <p className="text-sm font-medium text-slate-900">{user.fullName}</p>
            <p className="text-xs text-slate-500">{formatUserRoleLabel(user)}</p>
          </div>
        )}
        {user?.role === 'COMPANY' && (
          <button
            type="button"
            disabled={loggingOut}
            onClick={handleLogoutAll}
            aria-label="Sign out all devices"
            title="Sign out all devices"
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50 sm:px-3"
          >
            <MonitorOff className="h-4 w-4" />
            <span className="hidden md:inline">Sign out all devices</span>
          </button>
        )}
        <button
          type="button"
          disabled={loggingOut}
          onClick={handleLogout}
          aria-label="Logout"
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 px-2.5 py-1.5 text-sm font-medium text-slate-700 hover:bg-slate-100 disabled:opacity-50 sm:px-3"
        >
          <LogOut className="h-4 w-4" />
          <span className="hidden sm:inline">Logout</span>
        </button>
      </div>
    </header>
  );
}
