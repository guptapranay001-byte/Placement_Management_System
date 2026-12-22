import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  APPLICATION_STATUS_OPTIONS,
  SUPPORTED_APPLICATION_STATUSES,
  canWithdrawApplication,
  getApplicationNextStep,
  getWithdrawRestrictionMessage,
} from '../src/features/application/applicationUtils.js';
import {
  STATUS_BADGE_MAP,
  canStudentApplyToDrive,
  sanitizeStudentActionError,
} from '../src/features/placement/driveFormatters.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('SUPPORTED_APPLICATION_STATUSES and STATUS_BADGE_MAP match exact backend ApplicationStatus enum', () => {
  assert.deepEqual(SUPPORTED_APPLICATION_STATUSES, [
    'APPLIED',
    'UNDER_REVIEW',
    'SHORTLISTED',
    'SELECTED',
    'REJECTED',
    'WITHDRAWN',
    'CANCELLED',
  ]);

  assert.deepEqual(
    APPLICATION_STATUS_OPTIONS.filter((opt) => opt.value).map((opt) => opt.value),
    SUPPORTED_APPLICATION_STATUSES
  );

  for (const status of SUPPORTED_APPLICATION_STATUSES) {
    assert.ok(STATUS_BADGE_MAP[status], `Expected STATUS_BADGE_MAP entry for ${status}`);
    assert.ok(getApplicationNextStep(status), `Expected next-step text for ${status}`);
  }

  assert.equal(canWithdrawApplication('APPLIED'), true);
  assert.equal(canWithdrawApplication('UNDER_REVIEW'), true);
  assert.equal(canWithdrawApplication('SHORTLISTED'), true);
  assert.equal(canWithdrawApplication('SELECTED'), false);
  assert.equal(canWithdrawApplication('REJECTED'), false);
  assert.equal(canWithdrawApplication('WITHDRAWN'), false);
  assert.equal(canWithdrawApplication('CANCELLED'), false);
  assert.match(getWithdrawRestrictionMessage('SELECTED'), /cannot be withdrawn/i);
  assert.match(getWithdrawRestrictionMessage('CANCELLED'), /cannot be withdrawn/i);
});

test('student application submission gating enforces eligibility, open window, and duplicate prevention', () => {
  const openDrive = { status: 'OPEN', applicationWindowOpen: true };
  const closedDrive = { status: 'CLOSED', applicationWindowOpen: false };

  assert.equal(
    canStudentApplyToDrive({
      drive: openDrive,
      eligibility: { eligible: true, applicationWindowOpen: true },
      existingApplication: null,
      applying: false,
    }),
    true
  );

  // Ineligible
  assert.equal(
    canStudentApplyToDrive({
      drive: openDrive,
      eligibility: { eligible: false, applicationWindowOpen: true },
      existingApplication: null,
    }),
    false
  );

  // Closed window
  assert.equal(
    canStudentApplyToDrive({
      drive: closedDrive,
      eligibility: { eligible: true, applicationWindowOpen: false },
      existingApplication: null,
    }),
    false
  );

  // Existing application
  assert.equal(
    canStudentApplyToDrive({
      drive: openDrive,
      eligibility: { eligible: true, applicationWindowOpen: true },
      existingApplication: { id: 9, status: 'APPLIED' },
    }),
    false
  );

  // In-flight submission
  assert.equal(
    canStudentApplyToDrive({
      drive: openDrive,
      eligibility: { eligible: true, applicationWindowOpen: true },
      existingApplication: null,
      applying: true,
    }),
    false
  );

  // Submission failure sanitization
  assert.equal(
    sanitizeStudentActionError({
      response: { status: 400, data: { message: 'Active resume is required before applying' } },
    }),
    'Active resume is required before applying'
  );
  assert.equal(
    sanitizeStudentActionError(
      { response: { status: 500, data: { message: 'java.lang.IllegalStateException at App.java:10' } } },
      'Unable to submit application. Please try again.'
    ),
    'Unable to submit application. Please try again.'
  );
});

test('DriveDetails and MyApplications integrate submission, refresh, history, status badges, and bidirectional navigation', () => {
  const driveDetailsSource = fs.readFileSync(
    path.join(SRC_DIR, 'pages/student/DriveDetails.jsx'),
    'utf8'
  );
  const myAppsSource = fs.readFileSync(
    path.join(SRC_DIR, 'pages/student/MyApplications.jsx'),
    'utf8'
  );
  const modalSource = fs.readFileSync(
    path.join(SRC_DIR, 'features/application/ApplicationDetailsModal.jsx'),
    'utf8'
  );

  // DriveDetails submission, confirmation, status refresh, and link to /student/applications
  assert.match(driveDetailsSource, /applicationService\.applyToDrive\(Number\(driveId\)\)/);
  assert.match(driveDetailsSource, /applicationService\.getMyApplications\(/);
  assert.match(driveDetailsSource, /Application submitted for/);
  assert.match(driveDetailsSource, /to="\/student\/applications"/);
  assert.match(driveDetailsSource, /Application Status:/);

  // MyApplications empty state, history, badges, withdraw, retry, and link back to drive
  assert.match(myAppsSource, /applicationService\.getMyApplications\(params\)/);
  assert.match(myAppsSource, /No Applications Submitted Yet/);
  assert.match(myAppsSource, /<StatusBadge status=\{app\.status\} \/>/);
  assert.match(myAppsSource, /getApplicationNextStep\(app\.status\)/);
  assert.match(myAppsSource, /to=\{`\/student\/drives\/\$\{app\.driveId\}`\}/);
  assert.match(myAppsSource, /View Drive/);
  assert.match(myAppsSource, /sanitizeStudentActionError/);
  assert.match(myAppsSource, /Retry/);

  // ApplicationDetailsModal preserves drive link, next step, and withdraw restrictions
  assert.match(modalSource, /to=\{`\/student\/drives\/\$\{application\.driveId\}`\}/);
  assert.match(modalSource, /getApplicationNextStep\(application\.status\)/);
  assert.match(modalSource, /canWithdrawApplication\(application\.status\)/);
});
