import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import * as esbuild from 'esbuild';

import {
  applyBulkStatusToEligibleRows,
  buildBulkAttendancePayload,
  buildBulkAttendanceRows,
  getIneligibleAttendanceReason,
  isApplicationAttendanceEligible,
} from '../src/features/admin/attendanceUtils.js';

const require = createRequire(import.meta.url);
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const FRONTEND_ROOT = path.resolve(__dirname, '..');
const ATTENDANCE_MODALS_PATH = path.join(
  FRONTEND_ROOT,
  'src/features/admin/AttendanceModals.jsx'
);

const SAMPLE_APPLICATIONS = [
  {
    id: 101,
    studentName: 'Aarav Sharma',
    enrollmentNumber: '22EJCCS001',
    branch: 'CSE',
    status: 'APPLIED',
  },
  {
    id: 102,
    studentName: 'Bhavya Verma',
    enrollmentNumber: '22EJCIT002',
    branch: 'IT',
    status: 'WITHDRAWN',
  },
  {
    id: 103,
    studentName: 'Chirag Mehta',
    enrollmentNumber: '22EJCCS003',
    branch: 'CSE',
    status: 'REJECTED',
  },
  {
    id: 104,
    studentName: 'Diya Patel',
    enrollmentNumber: '22EJCAI004',
    branch: 'CSAI',
    status: 'CANCELLED',
  },
  {
    id: 105,
    studentName: 'Eshan Gupta',
    enrollmentNumber: '22EJCEC005',
    branch: 'ECE',
    status: 'SHORTLISTED',
  },
  {
    id: 106,
    studentName: 'Farah Khan',
    enrollmentNumber: '22EJCSE006',
    branch: 'CSE',
    status: 'SELECTED',
  },
];

const EXISTING_ATTENDANCE = [
  {
    id: 501,
    applicationId: 106,
    status: 'PRESENT',
  },
];

test('AUDIT-03: WITHDRAWN, REJECTED, and CANCELLED applicants are marked ineligible and never preselected', () => {
  assert.equal(isApplicationAttendanceEligible('WITHDRAWN'), false);
  assert.equal(isApplicationAttendanceEligible('REJECTED'), false);
  assert.equal(isApplicationAttendanceEligible('CANCELLED'), false);

  assert.equal(isApplicationAttendanceEligible('APPLIED'), true);
  assert.equal(isApplicationAttendanceEligible('UNDER_REVIEW'), true);
  assert.equal(isApplicationAttendanceEligible('SHORTLISTED'), true);
  assert.equal(isApplicationAttendanceEligible('SELECTED'), true);

  const rows = buildBulkAttendanceRows(SAMPLE_APPLICATIONS, EXISTING_ATTENDANCE);
  const byId = new Map(rows.map((r) => [r.applicationId, r]));

  assert.equal(byId.get(102).eligible, false);
  assert.equal(byId.get(102).selected, false);
  assert.match(byId.get(102).ineligibleReason, /WITHDRAWN/);

  assert.equal(byId.get(103).eligible, false);
  assert.equal(byId.get(103).selected, false);
  assert.match(byId.get(103).ineligibleReason, /REJECTED/);

  assert.equal(byId.get(104).eligible, false);
  assert.equal(byId.get(104).selected, false);
  assert.match(byId.get(104).ineligibleReason, /CANCELLED/);
});

test('AUDIT-03: eligible applicants remain selectable and existing attendance records remain represented', () => {
  const rows = buildBulkAttendanceRows(SAMPLE_APPLICATIONS, EXISTING_ATTENDANCE);
  const byId = new Map(rows.map((r) => [r.applicationId, r]));

  assert.equal(byId.get(101).eligible, true);
  assert.equal(byId.get(101).alreadyMarked, false);
  assert.equal(byId.get(101).selected, true);

  assert.equal(byId.get(105).eligible, true);
  assert.equal(byId.get(105).alreadyMarked, false);
  assert.equal(byId.get(105).selected, true);

  assert.equal(byId.get(106).alreadyMarked, true);
  assert.equal(byId.get(106).existingStatus, 'PRESENT');
  assert.equal(byId.get(106).selected, false);

  const updated = applyBulkStatusToEligibleRows(rows, 'ABSENT');
  const updatedById = new Map(updated.map((r) => [r.applicationId, r]));
  assert.equal(updatedById.get(101).status, 'ABSENT');
  assert.equal(updatedById.get(105).status, 'ABSENT');
  assert.equal(updatedById.get(102).selected, false);
  assert.equal(updatedById.get(103).selected, false);
  assert.equal(updatedById.get(104).selected, false);
  assert.equal(updatedById.get(106).selected, false);
});

test('AUDIT-03: bulk payload includes only eligible selected applicants and excludes ineligible or marked rows', () => {
  const rows = buildBulkAttendanceRows(SAMPLE_APPLICATIONS, EXISTING_ATTENDANCE).map((row) =>
    // Even if an ineligible row were somehow flagged selected, payload builder still excludes it
    row.applicationStatus === 'WITHDRAWN' ? { ...row, selected: true } : row
  );

  const payload = buildBulkAttendancePayload(77, rows);
  assert.equal(payload.driveId, 77);
  assert.deepEqual(
    payload.attendanceRecords.map((r) => r.applicationId),
    [101, 105]
  );

  const noEligibleRows = buildBulkAttendanceRows(
    SAMPLE_APPLICATIONS.filter((a) => ['WITHDRAWN', 'REJECTED', 'CANCELLED', 'SELECTED'].includes(a.status)),
    EXISTING_ATTENDANCE
  );
  const emptyPayload = buildBulkAttendancePayload(77, noEligibleRows);
  assert.equal(emptyPayload.attendanceRecords.length, 0);
  assert.equal(getIneligibleAttendanceReason('CANCELLED'), 'Attendance cannot be marked for CANCELLED applications.');
});

async function loadAttendanceModalsWithMockedState({
  applicants = SAMPLE_APPLICATIONS,
  markedIds = new Set([106]),
  bulkRows = buildBulkAttendanceRows(SAMPLE_APPLICATIONS, EXISTING_ATTENDANCE),
  mode = 'bulk',
} = {}) {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'audit03-test-'));
  const outFile = path.join(tmpDir, 'AttendanceModals.bundle.cjs');

  await esbuild.build({
    entryPoints: [ATTENDANCE_MODALS_PATH],
    outfile: outFile,
    bundle: true,
    format: 'cjs',
    jsx: 'automatic',
    platform: 'node',
    external: ['react/jsx-runtime'],
    plugins: [
      {
        name: 'audit03-modal-mocks',
        setup(build) {
          build.onResolve({ filter: /^react\/jsx-runtime$/ }, () => ({
            path: require.resolve('react/jsx-runtime'),
            external: true,
          }));
          build.onResolve({ filter: /^react$/ }, () => ({
            path: 'mock-react',
            namespace: 'mock-react',
          }));
          build.onLoad({ filter: /.*/, namespace: 'mock-react' }, () => ({
            contents: `
              module.exports = {
                useEffect: () => {},
                useState: (initial) => {
                  if (Array.isArray(initial) && globalThis.__AUDIT03_NEXT_ARRAY__) {
                    const next = globalThis.__AUDIT03_NEXT_ARRAY__.shift();
                    if (next !== undefined) return [next, () => {}];
                  }
                  if (initial instanceof Set) {
                    return [globalThis.__AUDIT03_MARKED_IDS__ || new Set(), () => {}];
                  }
                  return [initial, () => {}];
                },
              };
            `,
            loader: 'js',
          }));
          build.onResolve({ filter: /services\/(applicationService|attendanceService)$/ }, (args) => ({
            path: args.path,
            namespace: 'mock-services',
          }));
          build.onLoad({ filter: /.*/, namespace: 'mock-services' }, () => ({
            contents: `
              module.exports = {
                applicationService: { getAdminDriveApplicants: async () => ({ content: [], last: true }) },
                attendanceService: { listDriveAttendance: async () => ({ content: [], last: true }) },
              };
            `,
            loader: 'js',
          }));
          build.onResolve({ filter: /^lucide-react$/ }, () => ({
            path: 'mock-lucide',
            namespace: 'mock-lucide',
          }));
          build.onLoad({ filter: /.*/, namespace: 'mock-lucide' }, () => ({
            contents: `
              const Icon = () => null;
              module.exports = {
                ClipboardCheck: Icon,
                AlertTriangle: Icon,
                Loader2: Icon,
                CheckCircle2: Icon,
                X: Icon,
              };
            `,
            loader: 'js',
          }));
        },
      },
    ],
  });

  globalThis.__AUDIT03_MARKED_IDS__ = markedIds;
  globalThis.__AUDIT03_NEXT_ARRAY__ = mode === 'bulk' ? [bulkRows] : [applicants];

  // Clean require cache for repeated calls if needed
  delete require.cache[require.resolve(outFile)];
  const mod = require(outFile);

  // Clean up globals after synchronous render helper returns
  const cleanup = () => {
    delete globalThis.__AUDIT03_MARKED_IDS__;
    delete globalThis.__AUDIT03_NEXT_ARRAY__;
    fs.rmSync(tmpDir, { recursive: true, force: true });
  };

  return { mod, cleanup };
}

test('AUDIT-03: BulkAttendanceModal displays application statuses, disables ineligible rows, and enables submit only when eligible rows are selected', async () => {
  const bulkRows = buildBulkAttendanceRows(SAMPLE_APPLICATIONS, EXISTING_ATTENDANCE);
  const { mod, cleanup } = await loadAttendanceModalsWithMockedState({ bulkRows });
  try {
    const html = renderToStaticMarkup(
      React.createElement(mod.BulkAttendanceModal, {
        open: true,
        drives: [{ id: 77, jobTitle: 'Backend Engineer', companyName: 'Acme Corp' }],
        defaultDriveId: '77',
      })
    );

    assert.match(html, /Application Status/);
    assert.match(html, /Withdrawn/);
    assert.match(html, /Rejected/);
    assert.match(html, /Cancelled/);
    assert.match(html, /Attendance cannot be marked for WITHDRAWN applications\./);
    assert.match(html, /Attendance cannot be marked for REJECTED applications\./);
    assert.match(html, /Attendance cannot be marked for CANCELLED applications\./);
    assert.match(html, /Already PRESENT/);
    assert.match(html, /2 selected for marking \(2 eligible unmarked of 6, 3 ineligible\)/);
    assert.doesNotMatch(html, /disabled=""[^>]*>Submit Bulk Attendance/);
  } finally {
    cleanup();
  }
});

test('AUDIT-03: BulkAttendanceModal blocks submission when no eligible applicants are selected', async () => {
  const onlyIneligible = buildBulkAttendanceRows(
    SAMPLE_APPLICATIONS.filter((a) => ['WITHDRAWN', 'REJECTED', 'CANCELLED', 'SELECTED'].includes(a.status)),
    EXISTING_ATTENDANCE
  );
  const { mod, cleanup } = await loadAttendanceModalsWithMockedState({ bulkRows: onlyIneligible });
  try {
    const html = renderToStaticMarkup(
      React.createElement(mod.BulkAttendanceModal, {
        open: true,
        drives: [{ id: 77, jobTitle: 'Backend Engineer', companyName: 'Acme Corp' }],
        defaultDriveId: '77',
      })
    );

    assert.match(html, /0 selected for marking \(0 eligible unmarked of 4, 3 ineligible\)/);
    assert.match(html, /<button type="submit" disabled=""[^>]*>.*Submit Bulk Attendance<\/button>/);
  } finally {
    cleanup();
  }
});

test('AUDIT-03: SingleAttendanceModal disables ineligible statuses and explains why attendance cannot be marked', async () => {
  const { mod, cleanup } = await loadAttendanceModalsWithMockedState({ mode: 'single' });
  try {
    const html = renderToStaticMarkup(
      React.createElement(mod.SingleAttendanceModal, {
        open: true,
        drives: [{ id: 77, jobTitle: 'Backend Engineer', companyName: 'Acme Corp' }],
        defaultDriveId: '77',
      })
    );

    assert.match(html, /<option value="102" disabled="">Bhavya Verma \(22EJCIT002\) — Withdrawn — App #102 \[Ineligible\]<\/option>/);
    assert.match(html, /<option value="103" disabled="">Chirag Mehta \(22EJCCS003\) — Rejected — App #103 \[Ineligible\]<\/option>/);
    assert.match(html, /<option value="104" disabled="">Diya Patel \(22EJCAI004\) — Cancelled — App #104 \[Ineligible\]<\/option>/);
    assert.match(html, /<option value="106" disabled="">Farah Khan \(22EJCSE006\) — Selected — App #106 \[Already Marked\]<\/option>/);
    assert.match(html, /<option value="101">Aarav Sharma \(22EJCCS001\) — Applied — App #101<\/option>/);
    assert.match(
      html,
      /Applicants with WITHDRAWN, REJECTED, or CANCELLED applications are disabled because attendance cannot be marked for them\./
    );
  } finally {
    cleanup();
  }
});
