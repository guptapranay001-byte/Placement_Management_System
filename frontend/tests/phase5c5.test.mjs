import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  buildEligibilityRequirementItems,
  canStudentApplyToDrive,
  resolveApplicationWindowState,
  sanitizeStudentActionError,
} from '../src/features/placement/driveFormatters.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

const SAMPLE_DRIVE = {
  id: 10,
  status: 'OPEN',
  applicationOpeningDate: '2026-12-01T09:00:00',
  applicationClosingDate: '2026-12-30T18:00:00',
  applicationWindowOpen: true,
  minCgpa: 7.0,
  maxActiveBacklogs: 0,
  eligibleBranches: ['CSE', 'IT'],
  eligibleGraduationYears: [2027],
  requiredSkills: ['Java', 'SQL'],
};

const SAMPLE_PROFILE = {
  verificationStatus: 'VERIFIED',
  placementStatus: 'UNPLACED',
  academicDetails: {
    branch: 'IT',
    cgpa: 8.4,
    activeBacklogs: 0,
    graduationYear: 2027,
  },
};

test('buildEligibilityRequirementItems maps eligible and ineligible student details accurately from backend DTOs', () => {
  const eligible = {
    eligible: true,
    applicationWindowOpen: true,
    verificationPassed: true,
    placementStatusPassed: true,
    cgpaPassed: true,
    backlogsPassed: true,
    branchPassed: true,
    graduationYearPassed: true,
    skillsPassed: true,
    matchedSkills: ['Java', 'SQL'],
    missingSkills: [],
    reasons: [],
  };

  const items = buildEligibilityRequirementItems({
    drive: SAMPLE_DRIVE,
    eligibility: eligible,
    studentProfile: SAMPLE_PROFILE,
  });
  assert.equal(items.length, 8);
  assert.equal(items.every((item) => item.passed === true), true);

  const cgpaItem = items.find((item) => item.key === 'cgpa');
  assert.equal(cgpaItem.requiredValue, '7');
  assert.equal(cgpaItem.studentValue, '8.4');

  const backlogsItem = items.find((item) => item.key === 'backlogs');
  assert.equal(backlogsItem.requiredValue, '≤ 0');
  assert.equal(backlogsItem.studentValue, '0');

  const verificationItem = items.find((item) => item.key === 'verification');
  assert.equal(verificationItem.studentValue, 'Verified');

  const placementItem = items.find((item) => item.key === 'placementStatus');
  assert.equal(placementItem.studentValue, 'Unplaced');

  const ineligible = {
    eligible: false,
    applicationWindowOpen: true,
    verificationPassed: true,
    placementStatusPassed: true,
    cgpaPassed: false,
    backlogsPassed: false,
    branchPassed: true,
    graduationYearPassed: true,
    skillsPassed: false,
    matchedSkills: ['Java'],
    missingSkills: ['SQL'],
    reasons: ['Minimum required CGPA is 7.0', 'Missing required skills: [SQL]'],
  };

  const ineligibleItems = buildEligibilityRequirementItems({
    drive: SAMPLE_DRIVE,
    eligibility: ineligible,
    studentProfile: {
      ...SAMPLE_PROFILE,
      academicDetails: { branch: 'IT', cgpa: 6.2, activeBacklogs: 1, graduationYear: 2027 },
    },
  });
  assert.equal(ineligibleItems.find((i) => i.key === 'cgpa').passed, false);
  assert.equal(ineligibleItems.find((i) => i.key === 'backlogs').passed, false);
  assert.equal(ineligibleItems.find((i) => i.key === 'skills').studentValue, '1 matched · 1 missing');
});

test('resolveApplicationWindowState distinguishes OPEN, UPCOMING, and CLOSED windows', () => {
  const now = new Date('2026-12-15T12:00:00').getTime();

  const open = resolveApplicationWindowState(SAMPLE_DRIVE, { applicationWindowOpen: true }, now);
  assert.equal(open.state, 'OPEN');
  assert.equal(open.label, 'Applications Open');

  const upcoming = resolveApplicationWindowState(
    {
      ...SAMPLE_DRIVE,
      applicationOpeningDate: '2026-12-20T09:00:00',
      applicationWindowOpen: false,
    },
    { applicationWindowOpen: false },
    now
  );
  assert.equal(upcoming.state, 'UPCOMING');
  assert.equal(upcoming.label, 'Upcoming Window');

  const closed = resolveApplicationWindowState(
    {
      ...SAMPLE_DRIVE,
      status: 'CLOSED',
      applicationWindowOpen: false,
    },
    { applicationWindowOpen: false },
    now
  );
  assert.equal(closed.state, 'CLOSED');
  assert.equal(closed.label, 'Applications Closed');
});

test('canStudentApplyToDrive gates Apply on eligibility, open window, no existing application, and non-processing state', () => {
  const eligible = { eligible: true, applicationWindowOpen: true };
  const ineligible = { eligible: false, applicationWindowOpen: true };

  assert.equal(
    canStudentApplyToDrive({ drive: SAMPLE_DRIVE, eligibility: eligible, existingApplication: null }),
    true
  );
  assert.equal(
    canStudentApplyToDrive({ drive: SAMPLE_DRIVE, eligibility: ineligible, existingApplication: null }),
    false
  );
  assert.equal(
    canStudentApplyToDrive({
      drive: { ...SAMPLE_DRIVE, applicationWindowOpen: false },
      eligibility: eligible,
      existingApplication: null,
    }),
    false
  );
  assert.equal(
    canStudentApplyToDrive({
      drive: SAMPLE_DRIVE,
      eligibility: eligible,
      existingApplication: { id: 55, status: 'APPLIED' },
    }),
    false
  );
  assert.equal(
    canStudentApplyToDrive({
      drive: SAMPLE_DRIVE,
      eligibility: eligible,
      existingApplication: null,
      applying: true,
    }),
    false
  );
});

test('sanitizeStudentActionError surfaces clean 4xx messages and hides 5xx/internal stack details', () => {
  assert.equal(
    sanitizeStudentActionError({
      response: { status: 409, data: { message: 'You have already applied to this drive' } },
    }),
    'You have already applied to this drive'
  );

  const serverErr = sanitizeStudentActionError(
    {
      response: {
        status: 500,
        data: { message: 'org.hibernate.exception.JDBCConnectionException at Service.java:88' },
      },
    },
    'Unable to submit application. Please try again.'
  );
  assert.equal(serverErr, 'Unable to submit application. Please try again.');
});

test('DriveDetails integrates profile/eligibility/application APIs, duplicate guards, status display, and loading/retry states', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'pages/student/DriveDetails.jsx'), 'utf8');

  assert.match(source, /studentService\.getProfile\(\)/);
  assert.match(source, /placementService\.checkEligibility\(driveId\)/);
  assert.match(source, /applicationService\.applyToDrive\(Number\(driveId\)\)/);
  assert.match(source, /applyingRef\.current/);
  assert.match(source, /Application Status:/);
  assert.match(source, /View in My Applications/);
  assert.match(source, /Missing Requirements:/);
  assert.match(source, /Eligible Requirements/);
  assert.match(source, /Retry Check/);
  assert.match(source, /sanitizeStudentActionError/);
  assert.match(source, /resolveApplicationWindowState/);
});
