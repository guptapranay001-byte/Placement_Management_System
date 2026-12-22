import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  ADMIN_SIDEBAR_NAV_BY_ROLE,
  BRANCH_ADMIN_ROLE,
  SUPER_ADMIN_ROLE,
  canDeleteAttendanceRole,
  canDeleteInterviewsRole,
  canManageOffersRole,
  canViewCompanyDirectoryRole,
  canViewSystemNotificationLogRole,
} from '../src/utils/roleRoutes.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('PT-015 roleRoutes helpers enforce strict SUPER_ADMIN-only mutations and logs', () => {
  for (const helper of [
    canManageOffersRole,
    canDeleteInterviewsRole,
    canDeleteAttendanceRole,
    canViewCompanyDirectoryRole,
    canViewSystemNotificationLogRole,
  ]) {
    assert.equal(helper(SUPER_ADMIN_ROLE), true);
    assert.equal(helper(BRANCH_ADMIN_ROLE), false);
    assert.equal(helper('STUDENT'), false);
    assert.equal(helper('COMPANY'), false);
  }
});

test('PT-015 Branch Admin sidebar exposes approved operational modules without Super Admin directories', () => {
  const branchRoutes = ADMIN_SIDEBAR_NAV_BY_ROLE.BRANCH_ADMIN.map((item) => item.to);
  assert.deepEqual(branchRoutes, [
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
  ]);
  assert.equal(branchRoutes.includes('/admin/branch-admins'), false);
  assert.equal(branchRoutes.includes('/admin/companies'), false);
});

test('PT-015 notificationService exposes updateAnnouncement and deleteAnnouncement', () => {
  const serviceSource = fs.readFileSync(path.join(SRC_DIR, 'services/notificationService.js'), 'utf8');
  assert.match(serviceSource, /updateAnnouncement:\s*\(announcementId,\s*payload\)/);
  assert.match(serviceSource, /\/notifications\/admin\/announcements\/\$\{announcementId\}/);
  assert.match(serviceSource, /deleteAnnouncement:\s*\(announcementId\)/);
});

test('PT-015 operational admin pages gate Super Admin controls and dropdown fetches', () => {
  const apps = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/AdminApplications.jsx'), 'utf8');
  assert.match(apps, /canViewCompanies\s*\?\s*fetchAllPages/);
  assert.match(apps, /offerBasePath=\{canManageOffers\s*\?\s*'\/admin\/offers'\s*:\s*null\}/);

  const interviews = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/AdminInterviews.jsx'), 'utf8');
  assert.match(interviews, /canViewCompanies\s*\?\s*fetchAllPages/);
  assert.match(interviews, /canDeleteInterviews\s*&&/);
  assert.match(interviews, /onDeleteInterview=\{canDeleteInterviews/);

  const offers = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/AdminOffers.jsx'), 'utf8');
  assert.match(offers, /readOnly=\{!canManageOffers\}/);
  assert.match(offers, /canManageOffers\s*&&\s*\(/);
  assert.match(offers, /onUploadOfferLetter=\{canManageOffers\s*\?\s*handleUploadOfferLetter\s*:\s*undefined\}/);

  const attendance = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/AdminAttendance.jsx'), 'utf8');
  assert.match(attendance, /canDeleteAttendance\s*&&/);

  const announcements = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/AdminAnnouncements.jsx'), 'utf8');
  assert.match(announcements, /canViewSystemLog\s*&&\s*activeTab\s*===\s*'audit'/);
  assert.match(announcements, /updateAnnouncement/);
  assert.match(announcements, /deleteAnnouncement/);
  assert.match(announcements, /isBranchAdmin=\{!isSuperAdmin\}/);

  const reports = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/Reports.jsx'), 'utf8');
  assert.match(reports, /if\s*\(!isSuperAdmin\)/);
  assert.match(reports, /canViewCompanies\s*\?\s*fetchAllPages/);
  assert.match(reports, /isBranchAdmin=\{!isSuperAdmin\}/);
});
