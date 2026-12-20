import { useEffect } from 'react';
import { NavLink } from 'react-router-dom';
import { X } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { formatUserRoleLabel } from '../../utils/roleRoutes';

const NAV_BY_ROLE = {
  SUPER_ADMIN: [
    { label: 'Dashboard', to: '/admin/dashboard' },
    { label: 'Branch Admins', to: '/admin/branch-admins' },
    { label: 'Manage Students', to: '/admin/students' },
    { label: 'Manage Companies', to: '/admin/companies' },
    { label: 'Manage Drives', to: '/admin/drives' },
    { label: 'Applications', to: '/admin/applications' },
    { label: 'Interviews', to: '/admin/interviews' },
    { label: 'Offers', to: '/admin/offers' },
    { label: 'Attendance', to: '/admin/attendance' },
    { label: 'Announcements', to: '/admin/announcements' },
    { label: 'Notifications', to: '/admin/notifications' },
    { label: 'Reports', to: '/admin/reports' },
  ],
  BRANCH_ADMIN: [
    { label: 'Dashboard', to: '/admin/dashboard' },
    { label: 'Notifications', to: '/admin/notifications' },
  ],
  STUDENT: [
    { label: 'Dashboard', to: '/student/dashboard' },
    { label: 'Placement Drives', to: '/student/drives' },
    { label: 'Profile', to: '/student/profile' },
    { label: 'My Applications', to: '/student/applications' },
    { label: 'My Resume', to: '/student/resume' },
    { label: 'Interviews', to: '/student/interviews' },
    { label: 'Offers', to: '/student/offers' },
    { label: 'Attendance', to: '/student/attendance' },
    { label: 'Preparation', to: '/student/preparation' },
    { label: 'Notifications', to: '/student/notifications' },
  ],
  COMPANY: [
    { label: 'Dashboard', to: '/company/dashboard' },
    { label: 'Company Profile', to: '/company/profile' },
    { label: 'Applicants', to: '/company/applicants' },
    { label: 'Interviews', to: '/company/interviews' },
    { label: 'Offers', to: '/company/offers' },
    { label: 'Notifications', to: '/company/notifications' },
  ],
};

export function Sidebar({ open = false, onClose }) {
  const { role, user } = useAuth();
  const items = NAV_BY_ROLE[role] || [];

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape') {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, onClose]);

  return (
    <>
      {open && (
        <div
          className="fixed inset-0 z-40 bg-slate-900/50 backdrop-blur-[1px] md:hidden"
          aria-hidden="true"
          onClick={() => onClose?.()}
        />
      )}

      <aside
        className={`fixed inset-y-0 left-0 z-50 flex w-64 shrink-0 flex-col border-r border-slate-200 bg-white px-4 py-6 transition-transform duration-200 md:static md:w-56 md:translate-x-0 lg:w-64 ${
          open ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div className="mb-6 flex items-center justify-between px-3">
          <span className="text-lg font-bold tracking-tight text-blue-900">
            PlaceTrack
          </span>
          <button
            type="button"
            onClick={() => onClose?.()}
            aria-label="Close navigation menu"
            className="rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 hover:text-slate-700 md:hidden"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <nav aria-label="Main navigation" className="flex-1 space-y-1 overflow-y-auto">
          {items.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              onClick={() => onClose?.()}
              className={({ isActive }) =>
                `block rounded-lg px-3 py-2 text-sm font-medium transition ${
                  isActive
                    ? 'bg-blue-50 text-blue-800'
                    : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900'
                }`
              }
            >
              {item.label}
            </NavLink>
          ))}
        </nav>

        {user && (
          <div className="mt-4 border-t border-slate-100 pt-4 px-3 md:hidden">
            <p className="truncate text-sm font-semibold text-slate-900">{user.fullName}</p>
            <p className="text-xs text-slate-500">{formatUserRoleLabel(user)}</p>
          </div>
        )}
      </aside>
    </>
  );
}
