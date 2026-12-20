import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  buildStudentOpenDriveListParams,
  formatOfficialEligibleBranches,
} from '../src/features/placement/driveFormatters.js';
import { FOUNDATION_BRANCH_CODES } from '../src/features/admin/branchAdminUtils.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('buildStudentOpenDriveListParams calls API without ever sending client-supplied branch override', () => {
  const params = buildStudentOpenDriveListParams({
    page: 2,
    size: 8,
    sort: 'applicationClosingDate,asc',
    filters: {
      search: 'backend',
      location: 'Jaipur',
      branch: 'CSAI', // tampered/legacy field must never be forwarded
      workMode: 'HYBRID',
      employmentType: 'FULL_TIME',
      graduationYear: '2027',
    },
  });

  assert.equal('branch' in params, false);
  assert.deepEqual(params, {
    page: 2,
    size: 8,
    sort: 'applicationClosingDate,asc',
    search: 'backend',
    workMode: 'HYBRID',
    employmentType: 'FULL_TIME',
    graduationYear: 2027,
  });

  // Location fallback when search is blank
  const locationOnly = buildStudentOpenDriveListParams({
    filters: { search: '', location: 'Bengaluru' },
  });
  assert.equal(locationOnly.search, 'Bengaluru');
  assert.equal('branch' in locationOnly, false);
});

test('formatOfficialEligibleBranches displays all 8 official branches, excludes AI, and keeps CSE and CSAI independent', () => {
  assert.deepEqual(FOUNDATION_BRANCH_CODES, ['CSE', 'IT', 'CSAI', 'ME', 'CE', 'EE', 'AIDS', 'ECE']);

  // Multi-branch drive containing CSE and IT excludes CSAI unless explicitly present
  assert.deepEqual(formatOfficialEligibleBranches(['IT', 'CSE']), ['CSE', 'IT']);
  assert.deepEqual(formatOfficialEligibleBranches(['CSAI', 'AIDS']), ['CSAI', 'AIDS']);
  assert.deepEqual(
    formatOfficialEligibleBranches(['ECE', 'CSE', 'IT', 'ME', 'CE', 'EE', 'AIDS', 'CSAI']),
    ['CSE', 'IT', 'CSAI', 'ME', 'CE', 'EE', 'AIDS', 'ECE']
  );

  // Legacy AI excluded
  assert.deepEqual(formatOfficialEligibleBranches(['AI', 'cse']), ['CSE']);
  assert.deepEqual(formatOfficialEligibleBranches([]), []);
});

test('PlacementDrives removes free-text branch filter, displays read-only assigned branch, and preserves pagination/empty/loading/error states', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'pages/student/PlacementDrives.jsx'), 'utf8');

  assert.equal(source.includes('filters.branch'), false);
  assert.equal(source.includes('Eligible Branch'), false);
  assert.match(source, /useAuth\(\)/);
  assert.match(source, /buildStudentOpenDriveListParams/);
  assert.match(source, /placementService\.getOpenDrives\(params\)/);
  assert.match(source, /Assigned Branch/);
  assert.match(source, /aria-readonly="true"/);
  assert.match(source, /No Matching Open Drives/);
  assert.match(source, /pagedDrives\.totalPages > 1/);
  assert.match(source, /Retry/);
});

test('DriveCard renders all official eligible branches without truncation and links to direct DriveDetails route', () => {
  const cardSource = fs.readFileSync(path.join(SRC_DIR, 'features/placement/DriveCard.jsx'), 'utf8');
  const detailsSource = fs.readFileSync(path.join(SRC_DIR, 'pages/student/DriveDetails.jsx'), 'utf8');

  assert.match(cardSource, /formatOfficialEligibleBranches\(drive\.eligibleBranches\)/);
  assert.equal(cardSource.includes('.slice(0, 4)'), false);
  assert.match(cardSource, /to=\{`\/student\/drives\/\$\{drive\.id\}`\}/);

  // Direct details, eligibility, and application flows intact
  assert.match(detailsSource, /placementService\.getOpenDriveById\(driveId\)/);
  assert.match(detailsSource, /placementService\.checkEligibility\(driveId\)/);
  assert.match(detailsSource, /applicationService\.applyToDrive\(Number\(driveId\)\)/);
  assert.match(detailsSource, /formatOfficialEligibleBranches\(drive\.eligibleBranches\)/);
});
