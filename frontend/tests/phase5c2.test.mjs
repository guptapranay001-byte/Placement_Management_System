import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  formatCompensation,
  formatDateTime,
  formatEnumLabel,
  resolveStudentDriveError,
} from '../src/features/placement/driveFormatters.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('placementService exposes getOpenDriveById(driveId), removes pagination workaround, and preserves listing/eligibility', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'services/placementService.js'), 'utf8');

  assert.match(
    source,
    /getOpenDriveById:\s*\(driveId\)\s*=>\s*api\.get\(`\/drives\/open\/\$\{driveId\}`\)\.then\(\(res\)\s*=>\s*res\.data\.data\)/
  );
  assert.equal(source.includes('findOpenDriveByIdForStudent'), false);

  // Existing listing & eligibility methods preserved
  assert.match(source, /getOpenDrives:\s*\(params\)\s*=>\s*api\.get\('\/drives\/open'/);
  assert.match(source, /checkEligibility:\s*\(driveId\)\s*=>\s*api\.get\(`\/drives\/\$\{driveId\}\/eligibility`/);
  assert.match(source, /getDrives:\s*\(params\)\s*=>\s*api\.get\('\/drives'/);
});

test('resolveStudentDriveError handles 403, 404, recoverable errors, and sanitizes internal stack traces', () => {
  const forbidden = resolveStudentDriveError({
    response: { status: 403, data: { message: 'Access denied: cross-branch' } },
  });
  assert.equal(forbidden.status, 403);
  assert.equal(forbidden.retryable, false);
  assert.match(forbidden.message, /not available to your branch or is currently closed/i);

  const notFound = resolveStudentDriveError({
    response: { status: 404, data: { message: 'Placement drive not found with id: 99' } },
  });
  assert.equal(notFound.status, 404);
  assert.equal(notFound.retryable, false);
  assert.match(notFound.message, /could not be found/i);

  const serverError = resolveStudentDriveError({
    response: {
      status: 500,
      data: { message: 'NullPointerException at com.placement.Service.load(Service.java:42)' },
    },
  });
  assert.equal(serverError.status, 500);
  assert.equal(serverError.retryable, true);
  assert.equal(serverError.message.includes('NullPointerException'), false);
  assert.equal(serverError.message.includes('com.placement'), false);

  const networkError = resolveStudentDriveError({ message: 'Network Error' });
  assert.equal(networkError.status, null);
  assert.equal(networkError.retryable, true);
});

test('DriveDetails fetches direct /drives/open/{driveId}, renders full DTO fields, handles loading/retry/stale guards, and preserves eligibility/apply', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'pages/student/DriveDetails.jsx'), 'utf8');

  assert.match(source, /placementService\.getOpenDriveById\(driveId\)/);
  assert.match(source, /placementService\.checkEligibility\(driveId\)/);
  assert.match(source, /applicationService\.getMyApplications\(/);
  assert.match(source, /applicationService\.applyToDrive\(Number\(driveId\)\)/);
  assert.equal(source.includes('findOpenDriveByIdForStudent'), false);
  assert.equal(source.includes('initialDriveFromState'), false);

  // Full PlacementDriveResponse fields rendered
  for (const field of [
    'drive.jobTitle',
    'drive.jobDescription',
    'drive.companyName',
    'drive.companyIndustry',
    'drive.salaryDetails',
    'drive.selectionProcess',
    'drive.requiredSkills',
    'drive.eligibleBranches',
    'drive.applicationOpeningDate',
    'drive.applicationClosingDate',
  ]) {
    assert.ok(source.includes(field), `Expected DriveDetails to render ${field}`);
  }

  // Loading, error, retry, and stale-request protection
  assert.match(source, /aria-label="Loading placement drive details"/);
  assert.match(source, /resolveStudentDriveError/);
  assert.match(source, /errorInfo\.retryable/);
  assert.match(source, /onClick=\{loadDriveDetails\}/);
  assert.match(source, /activeRequestIdRef/);
  assert.match(source, /setDrive\(null\)/);
  assert.match(source, /if \(requestId !== activeRequestIdRef\.current\)/);
});

test('student drive routes and DriveCard navigation remain intact', () => {
  const routesSource = fs.readFileSync(path.join(SRC_DIR, 'routes/AppRoutes.jsx'), 'utf8');
  const cardSource = fs.readFileSync(path.join(SRC_DIR, 'features/placement/DriveCard.jsx'), 'utf8');

  assert.match(routesSource, /<Route path="drives" element=\{<PlacementDrives \/>\} \/>/);
  assert.match(routesSource, /<Route path="drives\/:driveId" element=\{<DriveDetails \/>\} \/>/);
  assert.match(cardSource, /to=\{`\/student\/drives\/\$\{drive\.id\}`\}/);

  assert.equal(formatEnumLabel('FULL_TIME'), 'Full Time');
  assert.equal(formatCompensation({ ctcLpa: 12 }), '12 LPA');
  assert.notEqual(formatDateTime('2027-01-10T10:00:00'), 'N/A');
});
