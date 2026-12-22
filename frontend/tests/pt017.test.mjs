import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import test from 'node:test';
import { createRequire } from 'node:module';
import { fileURLToPath } from 'node:url';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import { MemoryRouter } from 'react-router-dom';
import * as esbuild from 'esbuild';

import {
  NOTIFICATION_TYPE_OPTIONS,
  getNotificationCenterPath,
  resolveNotificationAction,
} from '../src/features/notification/notificationUtils.js';
import { ADMIN_SIDEBAR_NAV_BY_ROLE } from '../src/utils/roleRoutes.js';

const require = createRequire(import.meta.url);
const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const FRONTEND_ROOT = path.resolve(TESTS_DIR, '..');
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('PT-017 resolveNotificationAction maps legacy stored paths to active frontend routes', () => {
  assert.deepEqual(resolveNotificationAction('/student/applications/42'), {
    externalUrl: null,
    internalPath: '/student/applications',
  });
  assert.deepEqual(resolveNotificationAction('/admin/applications/9'), {
    externalUrl: null,
    internalPath: '/admin/applications',
  });
  assert.deepEqual(resolveNotificationAction('/company/applications?driveId=17'), {
    externalUrl: null,
    internalPath: '/company/applicants?driveId=17',
  });
  assert.deepEqual(resolveNotificationAction('/company/applications'), {
    externalUrl: null,
    internalPath: '/company/applicants',
  });
  assert.deepEqual(resolveNotificationAction('/student/interviews/5'), {
    externalUrl: null,
    internalPath: '/student/interviews',
  });
  assert.deepEqual(resolveNotificationAction('/company/interviews/5'), {
    externalUrl: null,
    internalPath: '/company/interviews',
  });
  assert.deepEqual(resolveNotificationAction('/admin/interviews/5'), {
    externalUrl: null,
    internalPath: '/admin/interviews',
  });
  assert.deepEqual(resolveNotificationAction('/student/offers/8'), {
    externalUrl: null,
    internalPath: '/student/offers',
  });
  assert.deepEqual(resolveNotificationAction('/company/offers/8'), {
    externalUrl: null,
    internalPath: '/company/offers',
  });
  assert.deepEqual(resolveNotificationAction('/admin/offers/8'), {
    externalUrl: null,
    internalPath: '/admin/offers',
  });
});

test('PT-017 resolveNotificationAction preserves valid internal and HTTPS external routes', () => {
  assert.deepEqual(resolveNotificationAction('/student/drives/23'), {
    externalUrl: null,
    internalPath: '/student/drives/23',
  });
  assert.deepEqual(resolveNotificationAction('/company/applicants?driveId=11'), {
    externalUrl: null,
    internalPath: '/company/applicants?driveId=11',
  });
  assert.deepEqual(resolveNotificationAction('/admin/drives'), {
    externalUrl: null,
    internalPath: '/admin/drives',
  });
  assert.deepEqual(resolveNotificationAction('https://jecrcfoundation.com/notice'), {
    externalUrl: 'https://jecrcfoundation.com/notice',
    internalPath: null,
  });
});

test('PT-017 resolveNotificationAction blocks unsafe action URLs', () => {
  for (const unsafe of [
    'javascript:alert(1)',
    'data:text/html,<script>alert(1)</script>',
    'file:///etc/passwd',
    '//evil.example/phish',
    '   ',
    null,
    undefined,
  ]) {
    assert.deepEqual(resolveNotificationAction(unsafe), {
      externalUrl: null,
      internalPath: null,
    });
  }
});

test('PT-017 notification center routes and sidebar entries cover all roles with 18 frozen types', () => {
  assert.equal(getNotificationCenterPath('STUDENT'), '/student/notifications');
  assert.equal(getNotificationCenterPath('COMPANY'), '/company/notifications');
  assert.equal(getNotificationCenterPath('BRANCH_ADMIN'), '/admin/notifications');
  assert.equal(getNotificationCenterPath('SUPER_ADMIN'), '/admin/notifications');

  assert.ok(
    ADMIN_SIDEBAR_NAV_BY_ROLE.BRANCH_ADMIN.some((item) => item.to === '/admin/notifications')
  );
  assert.ok(
    ADMIN_SIDEBAR_NAV_BY_ROLE.SUPER_ADMIN.some((item) => item.to === '/admin/notifications')
  );

  // 18 backend NotificationType enum values + 1 empty "All Types" filter entry = 19
  assert.equal(NOTIFICATION_TYPE_OPTIONS.length, 19);
  assert.equal(
    NOTIFICATION_TYPE_OPTIONS.filter((opt) => opt.value !== '').length,
    18
  );
});

test('PT-017 Navbar and NotificationDetailModal both use role-aware resolveNotificationAction', () => {
  const navbarSource = fs.readFileSync(
    path.join(SRC_DIR, 'components/navbar/Navbar.jsx'),
    'utf8'
  );
  const modalSource = fs.readFileSync(
    path.join(SRC_DIR, 'features/notification/NotificationDetailModal.jsx'),
    'utf8'
  );
  const centerSource = fs.readFileSync(
    path.join(SRC_DIR, 'pages/common/NotificationCenter.jsx'),
    'utf8'
  );

  assert.ok(navbarSource.includes('resolveNotificationAction('));
  assert.ok(navbarSource.includes('user?.role'));
  assert.ok(!navbarSource.includes("note.actionUrl.startsWith('/')"));
  assert.ok(
    modalSource.includes('resolveNotificationAction(notification?.actionUrl, userRole)')
  );
  assert.ok(centerSource.includes("userRole={user?.role || ''}"));
});

test('PT-017 resolveNotificationAction enforces strict role-based navigation boundaries', () => {
  assert.deepEqual(resolveNotificationAction('/admin/applications', 'STUDENT'), {
    externalUrl: null,
    internalPath: null,
  });
  assert.deepEqual(resolveNotificationAction('/company/applicants?driveId=9', 'STUDENT'), {
    externalUrl: null,
    internalPath: null,
  });
  assert.deepEqual(resolveNotificationAction('/student/drives/12', 'COMPANY'), {
    externalUrl: null,
    internalPath: null,
  });
  assert.deepEqual(resolveNotificationAction('/admin/offers', 'COMPANY'), {
    externalUrl: null,
    internalPath: null,
  });
  assert.deepEqual(resolveNotificationAction('/admin/companies', 'BRANCH_ADMIN'), {
    externalUrl: null,
    internalPath: null,
  });
  assert.deepEqual(resolveNotificationAction('/admin/branch-admins', 'BRANCH_ADMIN'), {
    externalUrl: null,
    internalPath: null,
  });
  assert.deepEqual(resolveNotificationAction('/admin/applications', 'BRANCH_ADMIN'), {
    externalUrl: null,
    internalPath: '/admin/applications',
  });
  assert.deepEqual(resolveNotificationAction('/admin/companies', 'SUPER_ADMIN'), {
    externalUrl: null,
    internalPath: '/admin/companies',
  });
  assert.deepEqual(resolveNotificationAction('/company/applications?driveId=17', 'COMPANY'), {
    externalUrl: null,
    internalPath: '/company/applicants?driveId=17',
  });
  assert.deepEqual(
    resolveNotificationAction('https://jecrcfoundation.com/notice', 'STUDENT'),
    {
      externalUrl: 'https://jecrcfoundation.com/notice',
      internalPath: null,
    }
  );
});

test('PT-017 NotificationDetailModal renders read/unread state, safe legacy links, and blocks cross-role or unsafe URLs', async () => {
  const tmpDir = fs.mkdtempSync(path.join(FRONTEND_ROOT, '.pt017-tmp-'));
  const outfile = path.join(tmpDir, 'NotificationDetailModal.cjs');

  try {
    await esbuild.build({
      entryPoints: [path.join(FRONTEND_ROOT, 'src/features/notification/NotificationDetailModal.jsx')],
      outfile,
      bundle: true,
      format: 'cjs',
      platform: 'node',
      jsx: 'automatic',
      external: ['react', 'react-dom', 'react-router-dom', 'lucide-react'],
    });
    delete require.cache[require.resolve(outfile)];
    const { NotificationDetailModal } = require(outfile);

    const unreadHtml = renderToStaticMarkup(
      React.createElement(
        MemoryRouter,
        null,
        React.createElement(NotificationDetailModal, {
          open: true,
          loading: false,
          error: '',
          userRole: 'COMPANY',
          notification: {
            id: 1,
            title: 'New Application Received',
            message: 'A candidate applied for Software Engineer.',
            notificationType: 'APPLICATION_SUBMITTED',
            isRead: false,
            createdAt: '2026-12-22T09:00:00',
            actionUrl: '/company/applications?driveId=17',
          },
        })
      )
    );
    assert.ok(unreadHtml.includes('Unread'));
    assert.ok(unreadHtml.includes('Mark as Read'));
    assert.ok(unreadHtml.includes('/company/applicants?driveId=17'));

    const crossRoleHtml = renderToStaticMarkup(
      React.createElement(
        MemoryRouter,
        null,
        React.createElement(NotificationDetailModal, {
          open: true,
          loading: false,
          error: '',
          userRole: 'STUDENT',
          notification: {
            id: 2,
            title: 'Read Notification',
            message: 'Status updated.',
            notificationType: 'APPLICATION_SHORTLISTED',
            isRead: true,
            createdAt: '2026-12-22T09:00:00',
            readAt: '2026-12-22T09:05:00',
            actionUrl: '/admin/applications',
          },
        })
      )
    );
    assert.ok(crossRoleHtml.includes('>Read<'));
    assert.ok(!crossRoleHtml.includes('Mark as Read'));
    assert.ok(!crossRoleHtml.includes('/admin/applications'));

    const unsafeHtml = renderToStaticMarkup(
      React.createElement(
        MemoryRouter,
        null,
        React.createElement(NotificationDetailModal, {
          open: true,
          loading: false,
          error: '',
          userRole: 'STUDENT',
          notification: {
            id: 3,
            title: 'Notice',
            message: 'Unsafe link check.',
            notificationType: 'GENERAL_ANNOUNCEMENT',
            isRead: false,
            createdAt: '2026-12-22T09:00:00',
            actionUrl: 'javascript:alert(1)',
          },
        })
      )
    );
    assert.ok(!unsafeHtml.includes('javascript:alert'));
    assert.ok(!unsafeHtml.includes('Open Related Link'));
    assert.ok(!unsafeHtml.includes('Go to Related Page'));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('PT-017 unread badge context and announcement service endpoints remain intact', () => {
  const contextSource = fs.readFileSync(
    path.join(SRC_DIR, 'context/NotificationContext.jsx'),
    'utf8'
  );
  const serviceSource = fs.readFileSync(
    path.join(SRC_DIR, 'services/notificationService.js'),
    'utf8'
  );
  const announcementsSource = fs.readFileSync(
    path.join(SRC_DIR, 'pages/admin/AdminAnnouncements.jsx'),
    'utf8'
  );

  assert.ok(contextSource.includes('notificationService.getUnreadCount()'));
  assert.ok(contextSource.includes('notificationService.getMyNotifications('));
  assert.ok(serviceSource.includes('createAnnouncement'));
  assert.ok(serviceSource.includes('updateAnnouncement'));
  assert.ok(serviceSource.includes('deleteAnnouncement'));
  assert.ok(announcementsSource.includes('canViewSystemNotificationLogRole'));
});

test('AUDIT-09 resolveNotificationAction normalizes dot-segment paths before role checks', () => {
  assert.deepEqual(resolveNotificationAction('/admin/../company/offers', 'SUPER_ADMIN'), {
    externalUrl: null,
    internalPath: null,
  });
  assert.deepEqual(resolveNotificationAction('/admin/../company/offers', 'COMPANY'), {
    externalUrl: null,
    internalPath: '/company/offers',
  });
  assert.deepEqual(resolveNotificationAction('/admin/drives/../branch-admins', 'BRANCH_ADMIN'), {
    externalUrl: null,
    internalPath: null,
  });
});
