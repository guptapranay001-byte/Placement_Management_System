import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  REVIEWER_ALLOWED_TRANSITIONS,
  canCreateOfferForApplicationStatus,
  canScheduleInterviewForApplicationStatus,
  getAllowedApplicantTransitions,
} from '../src/features/company/recruitmentUtils.js';
import {
  canWithdrawApplication,
  getApplicationNextStep,
} from '../src/features/application/applicationUtils.js';
import { buildAnalyticsReportCsv } from '../src/features/analytics/analyticsUtils.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('PT-016 CANCELLED application status is terminal across recruiter and student helpers', () => {
  assert.deepEqual(REVIEWER_ALLOWED_TRANSITIONS.CANCELLED, []);
  assert.deepEqual(getAllowedApplicantTransitions('CANCELLED'), []);
  assert.equal(canScheduleInterviewForApplicationStatus('CANCELLED'), false);
  assert.equal(canCreateOfferForApplicationStatus('CANCELLED'), false);
  assert.equal(canWithdrawApplication('CANCELLED'), false);
  assert.match(getApplicationNextStep('CANCELLED'), /cancelled/i);
});

test('PT-016 analytics CSV and dashboards expose CANCELLED application counts', () => {
  const csv = buildAnalyticsReportCsv({
    filters: {},
    placement: null,
    dashboard: null,
    companyAnalyticsRows: [],
    packages: null,
    applications: {
      totalApplications: 5,
      applied: 1,
      underReview: 0,
      shortlisted: 1,
      selected: 1,
      rejected: 0,
      withdrawn: 0,
      cancelled: 2,
      branchBreakdown: [
        { branch: 'CSE', totalApplications: 5, shortlisted: 1, selected: 1, rejected: 0, withdrawn: 0, cancelled: 2 },
      ],
      companyBreakdown: [
        { companyId: 1, companyName: 'Acme', totalApplications: 5, shortlisted: 1, selected: 1, rejected: 0, withdrawn: 0, cancelled: 2 },
      ],
    },
    trends: [],
  });
  assert.match(csv, /Total,Applied,Under Review,Shortlisted,Selected,Rejected,Withdrawn,Cancelled/);
  assert.match(csv, /5,1,0,1,1,0,0,2/);
  assert.match(csv, /CSE,5,1,1,0,0,2/);
  assert.match(csv, /1,Acme,5,1,1,0,0,2/);

  const reports = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/Reports.jsx'), 'utf8');
  assert.match(reports, /key:\s*'cancelled'/);
  assert.match(reports, /apps\?\.cancelled/);

  const adminDash = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/Dashboard.jsx'), 'utf8');
  assert.match(adminDash, /\['Cancelled',\s*applications\?\.cancelled \?\? 0\]/);

  const companyDash = fs.readFileSync(path.join(SRC_DIR, 'pages/company/Dashboard.jsx'), 'utf8');
  assert.match(companyDash, /label="Cancelled"\s+value=\{applications\?\.cancelled \?\? 0\}/);

  const studentDash = fs.readFileSync(path.join(SRC_DIR, 'pages/student/Dashboard.jsx'), 'utf8');
  assert.match(studentDash, /applications\?\.cancelled/);
});
