import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  ADMIN_ROLES,
  ADMIN_SIDEBAR_NAV_BY_ROLE,
  BRANCH_ADMIN_ROLE,
  SUPER_ADMIN_ROLE,
  canManageDrivesRole,
  canViewDrivesRole,
  getHomeRouteForRole,
} from '../src/utils/roleRoutes.js';
import {
  buildAdminDriveListParams,
  resolveAdminDriveError,
} from '../src/features/admin/driveUtils.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('both admin roles can access /admin/drives while students and companies are denied and redirected home', () => {
  assert.deepEqual(ADMIN_ROLES, ['SUPER_ADMIN', 'BRANCH_ADMIN']);
  assert.equal(canViewDrivesRole(SUPER_ADMIN_ROLE), true);
  assert.equal(canViewDrivesRole(BRANCH_ADMIN_ROLE), true);
  assert.equal(canViewDrivesRole('STUDENT'), false);
  assert.equal(canViewDrivesRole('COMPANY'), false);
  assert.equal(getHomeRouteForRole('STUDENT'), '/student/dashboard');
  assert.equal(getHomeRouteForRole('COMPANY'), '/company/dashboard');

  const routesSource = fs.readFileSync(path.join(SRC_DIR, 'routes/AppRoutes.jsx'), 'utf8');
  const adminRolesBlockMatch = routesSource.match(
    /<Route element=\{<ProtectedRoute allowedRoles=\{ADMIN_ROLES\}[\s\S]*?<Route element=\{<ProtectedRoute allowedRoles=\{\[SUPER_ADMIN_ROLE\]\}/
  );
  assert.ok(adminRolesBlockMatch);
  assert.match(adminRolesBlockMatch[0], /<Route path="drives" element=\{<ManageDrives \/>\} \/>/);

  // Student drive routes remain intact
  assert.match(routesSource, /<Route path="drives" element=\{<PlacementDrives \/>\} \/>/);
  assert.match(routesSource, /<Route path="drives\/:driveId" element=\{<DriveDetails \/>\} \/>/);
});

test('Branch Admin sidebar includes approved operational modules while Super Admin sidebar remains complete and unchanged', () => {
  assert.deepEqual(
    ADMIN_SIDEBAR_NAV_BY_ROLE.BRANCH_ADMIN.map((item) => item.to),
    [
      '/admin/dashboard',
      '/admin/students',
      '/admin/drives',
      '/admin/applications',
      '/admin/interviews',
      '/admin/offers',
      '/admin/attendance',
      '/admin/announcements',
      '/admin/notifications',
      '/admin/reports',
    ]
  );

  assert.deepEqual(
    ADMIN_SIDEBAR_NAV_BY_ROLE.SUPER_ADMIN.map((item) => item.to),
    [
      '/admin/dashboard',
      '/admin/branch-admins',
      '/admin/students',
      '/admin/companies',
      '/admin/drives',
      '/admin/applications',
      '/admin/interviews',
      '/admin/offers',
      '/admin/attendance',
      '/admin/announcements',
      '/admin/notifications',
      '/admin/reports',
    ]
  );
});

test('buildAdminDriveListParams strips client branch/companyId for BRANCH_ADMIN and preserves SUPER_ADMIN filters', () => {
  const branchParams = buildAdminDriveListParams({
    page: 1,
    size: 10,
    sort: 'updatedAt,desc',
    isBranchAdmin: true,
    filters: {
      search: 'engineer',
      companyId: '99',
      branch: 'CSE',
      status: 'OPEN',
      workMode: 'HYBRID',
      employmentType: 'FULL_TIME',
      graduationYear: '2027',
      minCtcLpa: '8',
    },
  });

  assert.equal('branch' in branchParams, false);
  assert.equal('companyId' in branchParams, false);
  assert.deepEqual(branchParams, {
    page: 1,
    size: 10,
    sort: 'updatedAt,desc',
    search: 'engineer',
    status: 'OPEN',
    workMode: 'HYBRID',
    employmentType: 'FULL_TIME',
    graduationYear: 2027,
    minCtcLpa: 8,
  });

  const superParams = buildAdminDriveListParams({
    page: 0,
    size: 10,
    isBranchAdmin: false,
    filters: {
      companyId: '12',
      branch: 'CSAI',
      search: '',
    },
  });
  assert.equal(superParams.companyId, 12);
  assert.equal(superParams.branch, 'CSAI');
});

test('resolveAdminDriveError handles cross-branch HTTP 403 responses gracefully', () => {
  const forbiddenWithMsg = resolveAdminDriveError({
    response: { status: 403, data: { message: 'Access denied: cross-branch drive' } },
  });
  assert.equal(forbiddenWithMsg, 'Access denied: cross-branch drive');

  const forbiddenFallback = resolveAdminDriveError({
    response: { status: 403, data: {} },
  });
  assert.match(forbiddenFallback, /outside your assigned department branch/i);
});

test('ManageDrives and AdminDriveDetailsModal enforce read-only Branch Admin UX and preserve Super Admin controls', () => {
  assert.equal(canManageDrivesRole(SUPER_ADMIN_ROLE), true);
  assert.equal(canManageDrivesRole(BRANCH_ADMIN_ROLE), false);

  const pageSource = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/ManageDrives.jsx'), 'utf8');
  const detailsSource = fs.readFileSync(path.join(SRC_DIR, 'features/admin/AdminDriveDetailsModal.jsx'), 'utf8');

  // Branch Admin does not load companies or mount DriveFormModal / Delete ConfirmDialog
  assert.match(pageSource, /if \(!canManageDrives\) \{[\s\S]*?setAllCompanies\(\[\]\)/);
  assert.match(pageSource, /if \(!canManageDrives\) return;/);
  assert.match(pageSource, /buildAdminDriveListParams\(/);
  assert.match(pageSource, /resolveAdminDriveError\(/);
  assert.match(pageSource, /isBranchAdmin \? \([\s\S]*?Assigned Branch Scope/);
  assert.match(pageSource, /\{canManageDrives && \([\s\S]*?<DriveFormModal/);
  assert.match(pageSource, /\{canManageDrives && \([\s\S]*?Delete Placement Drive/);
  assert.match(pageSource, /canManage=\{canManageDrives\}/);

  // Fail-closed details modal
  assert.match(detailsSource, /canManage = false/);
  assert.match(detailsSource, /\{canManage && \([\s\S]*?Change Drive Status/);
  assert.match(detailsSource, /\{drive && canManage && \([\s\S]*?onEditDrive/);
  assert.match(detailsSource, /\{drive && canManage && \([\s\S]*?onRequestDelete/);
});
