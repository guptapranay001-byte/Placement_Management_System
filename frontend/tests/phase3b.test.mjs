import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  ADMIN_SIDEBAR_NAV_BY_ROLE,
  BRANCH_ADMIN_ROLE,
  SUPER_ADMIN_ROLE,
  canDeleteStudentsRole,
  canManageStudentsRole,
} from '../src/utils/roleRoutes.js';
import {
  applyLockedAcademicValues,
  buildStudentListParams,
  resolveStudentAcademicLocks,
} from '../src/features/admin/adminUtils.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('roleRoutes grants Manage Students to both admin roles while keeping deletion Super-Admin only', () => {
  assert.equal(canManageStudentsRole(SUPER_ADMIN_ROLE), true);
  assert.equal(canManageStudentsRole(BRANCH_ADMIN_ROLE), true);
  assert.equal(canManageStudentsRole('STUDENT'), false);
  assert.equal(canManageStudentsRole('COMPANY'), false);

  assert.equal(canDeleteStudentsRole(SUPER_ADMIN_ROLE), true);
  assert.equal(canDeleteStudentsRole(BRANCH_ADMIN_ROLE), false);
  assert.equal(canDeleteStudentsRole('STUDENT'), false);
});

test('sidebar navigation gives BRANCH_ADMIN approved operational modules while isolating Super-Admin-only modules', () => {
  const branchItems = ADMIN_SIDEBAR_NAV_BY_ROLE.BRANCH_ADMIN;
  assert.deepEqual(
    branchItems.map((item) => item.to),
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

  const branchRoutes = new Set(branchItems.map((item) => item.to));
  assert.equal(branchRoutes.has('/admin/branch-admins'), false);
  assert.equal(branchRoutes.has('/admin/companies'), false);

  const superRoutes = ADMIN_SIDEBAR_NAV_BY_ROLE.SUPER_ADMIN.map((item) => item.to);
  assert.ok(superRoutes.includes('/admin/branch-admins'));
  assert.ok(superRoutes.includes('/admin/students'));
  assert.ok(superRoutes.includes('/admin/companies'));
  assert.ok(superRoutes.includes('/admin/drives'));
  assert.ok(superRoutes.includes('/admin/reports'));
});

test('AppRoutes exposes approved operational routes to ADMIN_ROLES while isolating branch-admins and companies', () => {
  const routesSource = fs.readFileSync(path.join(SRC_DIR, 'routes/AppRoutes.jsx'), 'utf8');

  const adminRolesBlockMatch = routesSource.match(
    /<Route element=\{<ProtectedRoute allowedRoles=\{ADMIN_ROLES\}[\s\S]*?<Route element=\{<ProtectedRoute allowedRoles=\{\[SUPER_ADMIN_ROLE\]\}/
  );
  assert.ok(adminRolesBlockMatch, 'Expected shared ADMIN_ROLES route block before SUPER_ADMIN_ROLE block');
  assert.match(adminRolesBlockMatch[0], /<Route path="students" element=\{<ManageStudents \/>\} \/>/);
  assert.match(adminRolesBlockMatch[0], /<Route path="drives" element=\{<ManageDrives \/>\} \/>/);
  assert.match(adminRolesBlockMatch[0], /<Route path="applications" element=\{<AdminApplications \/>\} \/>/);
  assert.match(adminRolesBlockMatch[0], /<Route path="interviews" element=\{<AdminInterviews \/>\} \/>/);
  assert.match(adminRolesBlockMatch[0], /<Route path="offers" element=\{<AdminOffers \/>\} \/>/);
  assert.match(adminRolesBlockMatch[0], /<Route path="attendance" element=\{<AdminAttendance \/>\} \/>/);
  assert.match(adminRolesBlockMatch[0], /<Route path="announcements" element=\{<AdminAnnouncements \/>\} \/>/);
  assert.match(adminRolesBlockMatch[0], /<Route path="reports" element=\{<Reports \/>\} \/>/);

  const superOnlyBlockMatch = routesSource.match(
    /<Route element=\{<ProtectedRoute allowedRoles=\{\[SUPER_ADMIN_ROLE\]\}[\s\S]*?<\/Route>\s*<\/Route>\s*<\/Route>/
  );
  assert.ok(superOnlyBlockMatch, 'Expected SUPER_ADMIN_ROLE-only nested route block');
  assert.match(superOnlyBlockMatch[0], /path="branch-admins"/);
  assert.match(superOnlyBlockMatch[0], /path="companies"/);
  assert.doesNotMatch(superOnlyBlockMatch[0], /path="students"/);
  assert.doesNotMatch(superOnlyBlockMatch[0], /path="drives"/);
});

test('buildStudentListParams strips client branch filter for BRANCH_ADMIN and preserves SUPER_ADMIN filters', () => {
  const branchAdminParams = buildStudentListParams({
    page: 1,
    size: 10,
    sort: 'updatedAt,desc',
    isBranchAdmin: true,
    filters: {
      search: 'isha',
      branch: 'CSE', // tampered filter must not be sent by BRANCH_ADMIN UI
      graduationYear: '2027',
      minCgpa: '7.5',
      maxBacklogs: '0',
      verificationStatus: 'PENDING',
      placementStatus: 'UNPLACED',
    },
  });

  assert.equal('branch' in branchAdminParams, false);
  assert.deepEqual(branchAdminParams, {
    page: 1,
    size: 10,
    sort: 'updatedAt,desc',
    search: 'isha',
    graduationYear: 2027,
    minCgpa: 7.5,
    maxBacklogs: 0,
    verificationStatus: 'PENDING',
    placementStatus: 'UNPLACED',
  });

  const superAdminFiltered = buildStudentListParams({
    page: 0,
    size: 10,
    isBranchAdmin: false,
    filters: { branch: 'CSE', search: '' },
  });
  assert.equal(superAdminFiltered.branch, 'CSE');

  const superAdminAll = buildStudentListParams({
    page: 0,
    size: 10,
    isBranchAdmin: false,
    filters: { branch: '' },
  });
  assert.equal('branch' in superAdminAll, false);
});

test('student form academic locks restrict BRANCH_ADMIN to JECRC Foundation and assigned branch while preserving SUPER_ADMIN', () => {
  const branchLocks = resolveStudentAcademicLocks({
    isBranchAdmin: true,
    branch: 'IT',
    mode: 'create',
  });
  assert.deepEqual(branchLocks, {
    isLocked: true,
    lockedInstitutionName: 'JECRC Foundation',
    lockedBranch: 'IT',
  });

  const guardedAcademic = applyLockedAcademicValues(
    { collegeName: 'Spoofed Institute', branch: 'CSE', course: 'B.Tech' },
    branchLocks
  );
  assert.equal(guardedAcademic.collegeName, 'JECRC Foundation');
  assert.equal(guardedAcademic.branch, 'IT');
  assert.equal(guardedAcademic.course, 'B.Tech');

  const superLocks = resolveStudentAcademicLocks({
    isBranchAdmin: false,
    branch: '',
    mode: 'edit',
    initialStudent: { academicDetails: { collegeName: 'JECRC Foundation', branch: 'CSE' } },
  });
  assert.deepEqual(superLocks, {
    isLocked: false,
    lockedInstitutionName: '',
    lockedBranch: '',
  });

  const superAcademic = applyLockedAcademicValues(
    { collegeName: 'Custom College', branch: 'ME', course: 'B.Tech' },
    superLocks
  );
  assert.equal(superAcademic.collegeName, 'Custom College');
  assert.equal(superAcademic.branch, 'ME');

  const aidsLocks = resolveStudentAcademicLocks({
    isBranchAdmin: true,
    branch: 'AIDS',
    mode: 'edit',
    initialStudent: { academicDetails: { collegeName: 'JECRC Foundation', branch: 'AIDS' } },
  });
  assert.deepEqual(aidsLocks, {
    isLocked: true,
    lockedInstitutionName: 'JECRC Foundation',
    lockedBranch: 'AIDS',
  });
  const guardedAids = applyLockedAcademicValues(
    { collegeName: 'Other College', branch: 'CSAI', course: 'B.Tech' },
    aidsLocks
  );
  assert.equal(guardedAids.branch, 'AIDS');
  assert.equal(guardedAids.collegeName, 'JECRC Foundation');
});
