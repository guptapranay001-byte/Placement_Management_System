import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  DRIVE_BRANCH_CODES,
  DRIVE_BRANCH_OPTIONS,
  buildDrivePayload,
  clearEligibleBranches,
  createEmptyDriveForm,
  mapDriveResponseToForm,
  normalizeEligibleBranches,
  selectAllEligibleBranches,
  toggleEligibleBranch,
  validateDriveForm,
} from '../src/features/admin/driveUtils.js';
import {
  BRANCH_ADMIN_ROLE,
  SUPER_ADMIN_ROLE,
  canManageDrivesRole,
  canViewDrivesRole,
} from '../src/utils/roleRoutes.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

function buildValidBaseForm(overrides = {}) {
  const futureOpen = new Date(Date.now() + 3600_000).toISOString().slice(0, 16);
  const futureClose = new Date(Date.now() + 86_400_000).toISOString().slice(0, 16);
  return {
    ...createEmptyDriveForm(),
    companyId: '12',
    jobTitle: 'Graduate Engineer Trainee',
    jobDescription: 'Design, build, and test scalable backend services.',
    jobLocation: 'Jaipur',
    workMode: 'ONSITE',
    employmentType: 'FULL_TIME',
    ctcLpa: '8.5',
    minCgpa: '7.0',
    maxActiveBacklogs: '0',
    eligibleGraduationYearsText: '2026, 2027',
    requiredSkillsText: 'Java, SQL',
    vacancies: '15',
    applicationOpeningDate: futureOpen,
    applicationClosingDate: futureClose,
    status: 'OPEN',
    ...overrides,
  };
}

test('driveUtils exposes all 8 official JECRC Foundation branches and excludes AI', () => {
  assert.deepEqual(DRIVE_BRANCH_CODES, ['CSE', 'IT', 'CSAI', 'ME', 'CE', 'EE', 'AIDS', 'ECE']);
  assert.equal(DRIVE_BRANCH_OPTIONS.length, 8);
  assert.deepEqual(
    DRIVE_BRANCH_OPTIONS.map((opt) => opt.value),
    ['CSE', 'IT', 'CSAI', 'ME', 'CE', 'EE', 'AIDS', 'ECE']
  );
  assert.equal(DRIVE_BRANCH_CODES.includes('AI'), false);
  assert.deepEqual(normalizeEligibleBranches(['AI', 'cse', 'INVALID', 'aids']), ['CSE', 'AIDS']);
});

test('toggleEligibleBranch supports multiple selection and keeps CSE and CSAI completely independent', () => {
  let selected = createEmptyDriveForm().eligibleBranches;
  assert.deepEqual(selected, []);

  selected = toggleEligibleBranch(selected, 'CSE');
  assert.deepEqual(selected, ['CSE']);
  assert.equal(selected.includes('CSAI'), false);

  selected = toggleEligibleBranch(selected, 'CSAI');
  assert.deepEqual(selected, ['CSE', 'CSAI']);

  selected = toggleEligibleBranch(selected, 'AIDS');
  assert.deepEqual(selected, ['CSE', 'CSAI', 'AIDS']);

  // Removing CSE leaves CSAI intact
  selected = toggleEligibleBranch(selected, 'CSE');
  assert.deepEqual(selected, ['CSAI', 'AIDS']);
  assert.equal(selected.includes('CSE'), false);
  assert.equal(selected.includes('CSAI'), true);

  // Unknown or AI branch toggles are ignored
  selected = toggleEligibleBranch(selected, 'AI');
  assert.deepEqual(selected, ['CSAI', 'AIDS']);
});

test('selectAllEligibleBranches and clearEligibleBranches update all eight official branches', () => {
  const all = selectAllEligibleBranches();
  assert.deepEqual(all, ['CSE', 'IT', 'CSAI', 'ME', 'CE', 'EE', 'AIDS', 'ECE']);
  assert.equal(all.length, 8);
  assert.equal(all.includes('AI'), false);

  // Returned array is mutable-safe copy
  all.pop();
  assert.equal(selectAllEligibleBranches().length, 8);

  const cleared = clearEligibleBranches();
  assert.deepEqual(cleared, []);
});

test('mapDriveResponseToForm preselects branches in edit mode and supports adding/removing branches', () => {
  const driveResponse = {
    id: 42,
    companyId: 7,
    jobTitle: 'Platform Software Engineer',
    jobDescription: 'Build resilient APIs and event pipelines.',
    jobLocation: 'Bengaluru',
    workMode: 'HYBRID',
    employmentType: 'FULL_TIME',
    ctcLpa: 14,
    minCgpa: 7.5,
    maxActiveBacklogs: 0,
    eligibleBranches: ['ECE', 'csai', 'IT'],
    eligibleGraduationYears: [2026, 2027],
    requiredSkills: ['Java', 'Spring Boot'],
    vacancies: 5,
    applicationOpeningDate: '2027-01-10T10:00:00',
    applicationClosingDate: '2027-01-25T18:00:00',
    status: 'OPEN',
  };

  const form = mapDriveResponseToForm(driveResponse);
  assert.deepEqual(form.eligibleBranches, ['IT', 'CSAI', 'ECE']);
  assert.equal('eligibleBranchesText' in form, false);

  form.eligibleBranches = toggleEligibleBranch(form.eligibleBranches, 'AIDS');
  form.eligibleBranches = toggleEligibleBranch(form.eligibleBranches, 'ECE');
  assert.deepEqual(form.eligibleBranches, ['IT', 'CSAI', 'AIDS']);

  const payload = buildDrivePayload(form);
  assert.equal(Array.isArray(payload.eligibleBranches), true);
  assert.deepEqual(payload.eligibleBranches, ['IT', 'CSAI', 'AIDS']);
});

test('buildDrivePayload sends canonical array of branches and validateDriveForm enforces non-empty selection', () => {
  const emptyForm = buildValidBaseForm({ eligibleBranches: [] });
  const emptyErrors = validateDriveForm(emptyForm, false);
  assert.equal(emptyErrors.eligibleBranches, 'At least one eligible branch is required');

  const aiOnlyErrors = validateDriveForm(buildValidBaseForm({ eligibleBranches: ['AI'] }), false);
  assert.equal(aiOnlyErrors.eligibleBranches, 'At least one eligible branch is required');

  const validForm = buildValidBaseForm({ eligibleBranches: ['it', 'CSAI', 'CSE'] });
  const validErrors = validateDriveForm(validForm, false);
  assert.deepEqual(validErrors, {});

  const payload = buildDrivePayload(validForm);
  assert.equal(Array.isArray(payload.eligibleBranches), true);
  assert.equal(typeof payload.eligibleBranches, 'object');
  assert.deepEqual(payload.eligibleBranches, ['CSE', 'IT', 'CSAI']);
});

test('DriveFormModal renders 8-branch checkboxes, Select All, Clear All, count/chips, validation, and preserves selections on error', () => {
  const modalSource = fs.readFileSync(path.join(SRC_DIR, 'features/admin/DriveFormModal.jsx'), 'utf8');

  assert.equal(modalSource.includes('eligibleBranchesText'), false);
  assert.match(modalSource, /DRIVE_BRANCH_OPTIONS\.map/);
  assert.match(modalSource, /type="checkbox"/);
  assert.match(modalSource, /name="eligibleBranches"/);
  assert.match(modalSource, /Select All/);
  assert.match(modalSource, /Clear All/);
  assert.match(modalSource, /\{selectedBranches\.length\} of \{DRIVE_BRANCH_OPTIONS\.length\} selected/);
  assert.match(modalSource, /No branches selected/);
  assert.match(modalSource, /err\('eligibleBranches'\)/);

  // Reset effect must only run on modal open/mode/initialDrive changes so validation errors keep selections intact
  const resetEffectMatch = modalSource.match(
    /setForm\(mapDriveResponseToForm\(initialDrive\)\)[\s\S]*?\}, \[(.*?)\]\);/
  );
  assert.ok(resetEffectMatch, 'Expected form initialization effect');
  assert.equal(resetEffectMatch[1], 'open, isEdit, initialDrive');
});

test('ManageDrives and AdminDriveDetailsModal hide create, edit, status, and delete controls from Branch Admin', () => {
  assert.equal(canManageDrivesRole(SUPER_ADMIN_ROLE), true);
  assert.equal(canManageDrivesRole(BRANCH_ADMIN_ROLE), false);
  assert.equal(canManageDrivesRole('STUDENT'), false);
  assert.equal(canViewDrivesRole(SUPER_ADMIN_ROLE), true);
  assert.equal(canViewDrivesRole(BRANCH_ADMIN_ROLE), true);

  const pageSource = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/ManageDrives.jsx'), 'utf8');
  const detailsSource = fs.readFileSync(path.join(SRC_DIR, 'features/admin/AdminDriveDetailsModal.jsx'), 'utf8');

  assert.match(pageSource, /canManageDrives\s*=\s*canManageDrivesRole\(role\)/);
  assert.match(pageSource, /\{canManageDrives\s*&&\s*\([\s\S]*?Create Placement Drive/);
  assert.match(pageSource, /\{canManageDrives\s*&&\s*\([\s\S]*?handleOpenEditModal\(drive\.id\)/);
  assert.match(pageSource, /\{canManageDrives\s*&&\s*\([\s\S]*?<DriveFormModal/);
  assert.match(pageSource, /canManage=\{canManageDrives\}/);
  assert.match(pageSource, /if \(!canManageDrives\) return;/);

  // AdminDriveDetailsModal must default canManage=false (fail-closed) and gate status/edit/delete controls
  assert.match(detailsSource, /canManage\s*=\s*false/);
  assert.match(detailsSource, /\{canManage\s*&&\s*\([\s\S]*?Change Drive Status/);
  assert.match(detailsSource, /\{drive\s*&&\s*canManage\s*&&\s*\([\s\S]*?onEditDrive/);
  assert.match(detailsSource, /\{drive\s*&&\s*canManage\s*&&\s*\([\s\S]*?onRequestDelete/);
});
