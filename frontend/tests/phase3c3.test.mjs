import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import {
  applyLockedAcademicValues,
  buildUnprofiledStudentParams,
  resolveStudentAcademicLocks,
} from '../src/features/admin/adminUtils.js';
import {
  extractDownloadFilename,
  formatFileSize,
} from '../src/features/resume/resumeUtils.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('resumeService exposes admin current, version history, active download, and version download while preserving student methods', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'services/resumeService.js'), 'utf8');

  // Existing student self-service methods preserved
  assert.match(source, /uploadResume:\s*\(/);
  assert.match(source, /replaceResume:\s*\(/);
  assert.match(source, /getCurrentResume:\s*\(/);
  assert.match(source, /downloadCurrentResume:\s*\(/);
  assert.match(source, /getVersionHistory:\s*\(/);
  assert.match(source, /downloadVersion:\s*\(/);
  assert.match(source, /deleteCurrentResume:\s*\(/);

  // Admin branch-scoped resume methods
  assert.match(
    source,
    /getStudentCurrentResumeByAdmin:\s*\(studentId\)\s*=>[\s\S]*?api\.get\(`\/resumes\/students\/\$\{studentId\}`\)/
  );
  assert.match(
    source,
    /getStudentResumeVersionsByAdmin:\s*\(studentId\)\s*=>[\s\S]*?api\.get\(`\/resumes\/students\/\$\{studentId\}\/versions`\)/
  );
  assert.match(
    source,
    /downloadStudentResumeByAdmin:\s*\(studentId,\s*config\s*=\s*\{\}\)\s*=>[\s\S]*?downloadBlob\(`\/resumes\/students\/\$\{studentId\}\/download`,\s*config\)/
  );
  assert.match(
    source,
    /downloadStudentResumeVersionByAdmin:\s*\(studentId,\s*versionId,\s*config\s*=\s*\{\}\)\s*=>[\s\S]*?downloadBlob\(`\/resumes\/students\/\$\{studentId\}\/versions\/\$\{versionId\}\/download`,\s*config\)/
  );
});

test('ManageStudents handles 404 empty resume gracefully and triggers active and historical PDF downloads', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/ManageStudents.jsx'), 'utf8');

  assert.match(source, /resumeService\.getStudentCurrentResumeByAdmin\(studentId\)/);
  assert.match(source, /resumeService\.getStudentResumeVersionsByAdmin\(studentId\)/);
  // 404 must not trigger resumeError
  assert.match(source, /currentResult\.reason\?\.response\?\.status\s*!==\s*404/);
  assert.match(source, /historyResult\.reason\?\.response\?\.status\s*!==\s*404/);

  // Active and versioned PDF downloads
  assert.match(source, /resumeService\.downloadStudentResumeByAdmin\(studentId\)/);
  assert.match(source, /resumeService\.downloadStudentResumeVersionByAdmin\(\s*studentId,\s*version\.id/);
  assert.match(source, /triggerBlobDownload\(/);

  // Resume utility helpers work as expected
  assert.equal(formatFileSize(1024 * 512), '512 KB');
  assert.equal(
    extractDownloadFilename({ 'content-disposition': 'attachment; filename="rohan_cv.pdf"' }, 'fallback.pdf'),
    'rohan_cv.pdf'
  );
});

test('StudentDetailsModal renders resume viewer, empty state, and complete personal/education fields', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'features/admin/StudentDetailsModal.jsx'), 'utf8');

  // Resume viewer states
  assert.match(source, /No resume uploaded by this student yet\./);
  assert.match(source, /Download Active PDF/);
  assert.match(source, /Version History/);
  assert.match(source, /onDownloadActiveResume\?\.\(student\.id,\s*activeResume\)/);
  assert.match(source, /onDownloadResumeVersion\?\.\(student\.id,\s*version\)/);

  // Complete student details fields
  for (const field of [
    'linkedinUrl',
    'githubUrl',
    'portfolioUrl',
    'tenthBoard',
    'tenthSchool',
    'tenthPassingYear',
    'twelfthBoard',
    'twelfthSchool',
    'twelfthPassingYear',
    'diplomaInstitution',
    'diplomaBranch',
    'diplomaPassingYear',
    'diplomaPercentage',
    'gapYears',
  ]) {
    assert.ok(source.includes(field), `Expected StudentDetailsModal to render ${field}`);
  }
});

test('studentService exposes listUnprofiledUsers and buildUnprofiledStudentParams enforces Branch Admin isolation', () => {
  const serviceSource = fs.readFileSync(path.join(SRC_DIR, 'services/studentService.js'), 'utf8');
  assert.match(
    serviceSource,
    /listUnprofiledUsers:\s*\(params\)\s*=>[\s\S]*?api\.get\('\/students\/unprofiled-users',\s*\{\s*params\s*\}\)/
  );

  // Branch Admin must never send client branch filter
  const branchParams = buildUnprofiledStudentParams({
    page: 0,
    size: 20,
    sort: 'createdAt,desc',
    search: '  rohan ',
    branch: 'CSE',
    isBranchAdmin: true,
  });
  assert.equal('branch' in branchParams, false);
  assert.equal(branchParams.search, 'rohan');

  // Super Admin can filter by any branch or search all branches
  const superBranchParams = buildUnprofiledStudentParams({
    search: 'chirag',
    branch: 'AIDS',
    isBranchAdmin: false,
  });
  assert.equal(superBranchParams.branch, 'AIDS');
  assert.equal(superBranchParams.search, 'chirag');

  const superAllParams = buildUnprofiledStudentParams({
    branch: '',
    isBranchAdmin: false,
  });
  assert.equal('branch' in superAllParams, false);
});

test('StudentFormModal integrates searchable unprofiled selector, userId population, manual userId fallback, and Branch Admin lock', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'features/admin/StudentFormModal.jsx'), 'utf8');

  assert.match(source, /studentService\.listUnprofiledUsers\(params\)/);
  assert.match(source, /handleSelectUnprofiledUser/);
  assert.match(source, /setUserId\(String\(candidate\.userId\)\)/);
  assert.match(source, /Registered Student User ID/);
  assert.match(source, /if\s*\(submitting\)\s*return;/);
  assert.match(source, /!isBranchAdmin && \(/);

  // Branch Admin academic locks remain enforced
  const locks = resolveStudentAcademicLocks({
    isBranchAdmin: true,
    branch: 'IT',
    mode: 'create',
  });
  assert.equal(locks.isLocked, true);
  assert.equal(locks.lockedInstitutionName, 'JECRC Foundation');
  assert.equal(locks.lockedBranch, 'IT');

  const lockedPayload = applyLockedAcademicValues(
    { collegeName: 'Other', branch: 'CSE' },
    locks
  );
  assert.equal(lockedPayload.collegeName, 'JECRC Foundation');
  assert.equal(lockedPayload.branch, 'IT');
});
