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

export function getHomeRouteForRole(role) {
  return ROLE_HOME_ROUTES[role] || '/';
}

export function getLoginRouteForRole(role) {
  return ROLE_LOGIN_ROUTES[role] || '/';
}
