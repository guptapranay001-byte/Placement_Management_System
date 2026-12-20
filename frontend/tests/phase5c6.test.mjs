import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  formatCompensation,
  formatOfficialEligibleBranches,
  parseSelectionProcessSteps,
} from '../src/features/placement/driveFormatters.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('parseSelectionProcessSteps preserves round ordering across arrows, pipes, newlines, and commas', () => {
  assert.deepEqual(
    parseSelectionProcessSteps('Online Assessment -> Technical Round 1 -> Technical Round 2 -> HR Interview'),
    ['Online Assessment', 'Technical Round 1', 'Technical Round 2', 'HR Interview']
  );

  assert.deepEqual(
    parseSelectionProcessSteps('1. Aptitude Test\n2. Coding Round\n3. HR'),
    ['Aptitude Test', 'Coding Round', 'HR']
  );

  assert.deepEqual(
    parseSelectionProcessSteps('Resume Shortlist | Group Discussion | Final Interview'),
    ['Resume Shortlist', 'Group Discussion', 'Final Interview']
  );

  assert.deepEqual(parseSelectionProcessSteps('Aptitude, Technical, HR'), [
    'Aptitude',
    'Technical',
    'HR',
  ]);

  assert.deepEqual(parseSelectionProcessSteps('Technical + HR Interview'), [
    'Technical + HR Interview',
  ]);
  assert.deepEqual(parseSelectionProcessSteps(''), []);
  assert.deepEqual(parseSelectionProcessSteps(null), []);
});

test('formatCompensation handles CTC, stipend, combined, and missing optional values cleanly', () => {
  assert.equal(formatCompensation({ ctcLpa: 12.5 }), '12.5 LPA');
  assert.equal(formatCompensation({ stipendMonthly: 40000 }), 'INR 40,000/mo');
  assert.equal(formatCompensation({ ctcLpa: 10, stipendMonthly: 35000 }), '10 LPA | INR 35,000/mo');
  assert.equal(formatCompensation({}), 'Not specified');
});

test('formatOfficialEligibleBranches keeps CSE and CSAI distinct and never includes AI', () => {
  assert.deepEqual(
    formatOfficialEligibleBranches(['CSE', 'IT', 'CSAI', 'AIDS', 'AI']),
    ['CSE', 'IT', 'CSAI', 'AIDS']
  );
});

test('DriveDetails renders all 6 structured sections (Overview, Description, Compensation, Skills, Selection Process, Eligibility) responsively', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'pages/student/DriveDetails.jsx'), 'utf8');

  // Section headings
  for (const heading of [
    'Job Description',
    'Compensation',
    'Required Skills',
    'Selection Process',
    'Eligibility Information',
    'Eligibility Check',
  ]) {
    assert.ok(source.includes(heading), `Expected DriveDetails to render section "${heading}"`);
  }

  // Responsive grid & preserved line breaks
  assert.match(source, /whitespace-pre-line/);
  assert.match(source, /grid-cols-1 gap-6 lg:grid-cols-3/);
  assert.match(source, /sm:grid-cols-2 lg:grid-cols-4/);

  // Optional fields handled gracefully
  assert.match(source, /\{drive\.salaryDetails && \(/);
  assert.match(source, /\{selectionSteps\.length > 0 && \(/);
  assert.match(source, /No specific required skills listed for this drive\./);
  assert.match(source, /All batches/);

  // Existing Phase 5C.2 & 5C.5 functionality preserved
  assert.match(source, /placementService\.getOpenDriveById\(driveId\)/);
  assert.match(source, /placementService\.checkEligibility\(driveId\)/);
  assert.match(source, /applicationService\.applyToDrive\(Number\(driveId\)\)/);
  assert.match(source, /parseSelectionProcessSteps/);
  assert.match(source, /formatOfficialEligibleBranches/);
});
