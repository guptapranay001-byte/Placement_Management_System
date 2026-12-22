export const SUPER_ADMIN_ROLE = 'SUPER_ADMIN';
export const BRANCH_ADMIN_ROLE = 'BRANCH_ADMIN';
export const ADMIN_ROLES = Object.freeze([SUPER_ADMIN_ROLE, BRANCH_ADMIN_ROLE]);

export const ROLE_HOME_ROUTES = {
  SUPER_ADMIN: '/admin/dashboard',
  BRANCH_ADMIN: '/admin/dashboard',
  STUDENT: '/student/dashboard',
  COMPANY: '/company/dashboard',
};

export const ROLE_LOGIN_ROUTES = {
  SUPER_ADMIN: '/admin/login',
  BRANCH_ADMIN: '/admin/login',
  STUDENT: '/student/login',
  COMPANY: '/company/login',
};

export function isSuperAdminRole(role) {
  return role === SUPER_ADMIN_ROLE;
}

export function isBranchAdminRole(role) {
  return role === BRANCH_ADMIN_ROLE;
}

export function isAdminRole(role) {
  return role === SUPER_ADMIN_ROLE || role === BRANCH_ADMIN_ROLE;
}

export function isRoleAllowedForPortal({ expectedPortal, expectedRole, actualRole }) {
  if (!actualRole) return false;
  if (expectedPortal === 'ADMIN') {
    return isAdminRole(actualRole);
  }
  if (expectedPortal === 'STUDENT' || expectedPortal === 'COMPANY') {
    return actualRole === expectedPortal;
  }
  if (expectedRole) {
    return actualRole === expectedRole;
  }
  return true;
}

export function formatUserRoleLabel(user) {
  const role = user?.role;
  if (!role) return '';
  if (role === BRANCH_ADMIN_ROLE) {
    return user?.branch ? `BRANCH_ADMIN · ${user.branch}` : 'BRANCH_ADMIN';
  }
  return role;
}

export function canManageStudentsRole(role) {
  return isAdminRole(role);
}

export function canDeleteStudentsRole(role) {
  return isSuperAdminRole(role);
}

export function canViewDrivesRole(role) {
  return isAdminRole(role);
}

export function canManageDrivesRole(role) {
  return isSuperAdminRole(role);
}

export function canManageOffersRole(role) {
  return isSuperAdminRole(role);
}

export function canDeleteInterviewsRole(role) {
  return isSuperAdminRole(role);
}

export function canDeleteAttendanceRole(role) {
  return isSuperAdminRole(role);
}

export function canViewCompanyDirectoryRole(role) {
  return isSuperAdminRole(role);
}

export function canViewSystemNotificationLogRole(role) {
  return isSuperAdminRole(role);
}

export const ADMIN_SIDEBAR_NAV_BY_ROLE = Object.freeze({
  SUPER_ADMIN: Object.freeze([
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
  ]),
  BRANCH_ADMIN: Object.freeze([
    { label: 'Dashboard', to: '/admin/dashboard' },
    { label: 'Manage Students', to: '/admin/students' },
    { label: 'Manage Drives', to: '/admin/drives' },
    { label: 'Applications', to: '/admin/applications' },
    { label: 'Interviews', to: '/admin/interviews' },
    { label: 'Offers', to: '/admin/offers' },
    { label: 'Attendance', to: '/admin/attendance' },
    { label: 'Announcements', to: '/admin/announcements' },
    { label: 'Notifications', to: '/admin/notifications' },
    { label: 'Reports', to: '/admin/reports' },
  ]),
});

export function getHomeRouteForRole(role) {
  return ROLE_HOME_ROUTES[role] || '/';
}

export function getLoginRouteForRole(role) {
  return ROLE_LOGIN_ROUTES[role] || '/';
}
