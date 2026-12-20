import assert from 'node:assert/strict';
import test from 'node:test';

import {
  ADMIN_ROLES,
  BRANCH_ADMIN_ROLE,
  SUPER_ADMIN_ROLE,
  formatUserRoleLabel,
  getHomeRouteForRole,
  getLoginRouteForRole,
  isAdminRole,
  isBranchAdminRole,
  isRoleAllowedForPortal,
  isSuperAdminRole,
} from '../src/utils/roleRoutes.js';
import {
  FOUNDATION_BRANCH_CODES,
  FOUNDATION_BRANCH_OPTIONS,
  getBranchLabel,
  validateBranchAdminForm,
} from '../src/features/admin/branchAdminUtils.js';
import {
  ALLOWED_FOUNDATION_BRANCHES,
  evaluateStudentInstitutionalEmail,
} from '../src/features/auth/institutionalEmailUtils.js';
import {
  RECIPIENT_ROLE_OPTIONS,
  getNotificationCenterPath,
} from '../src/features/notification/notificationUtils.js';

test('roleRoutes maps SUPER_ADMIN and BRANCH_ADMIN cleanly while preserving STUDENT and COMPANY', () => {
  assert.deepEqual(ADMIN_ROLES, ['SUPER_ADMIN', 'BRANCH_ADMIN']);
  assert.equal(getHomeRouteForRole(SUPER_ADMIN_ROLE), '/admin/dashboard');
  assert.equal(getHomeRouteForRole(BRANCH_ADMIN_ROLE), '/admin/dashboard');
  assert.equal(getHomeRouteForRole('STUDENT'), '/student/dashboard');
  assert.equal(getHomeRouteForRole('COMPANY'), '/company/dashboard');
  assert.equal(getHomeRouteForRole('ADMIN'), '/');

  assert.equal(getLoginRouteForRole(SUPER_ADMIN_ROLE), '/admin/login');
  assert.equal(getLoginRouteForRole(BRANCH_ADMIN_ROLE), '/admin/login');
  assert.equal(getLoginRouteForRole('STUDENT'), '/student/login');
  assert.equal(getLoginRouteForRole('COMPANY'), '/company/login');

  assert.equal(isSuperAdminRole('SUPER_ADMIN'), true);
  assert.equal(isSuperAdminRole('BRANCH_ADMIN'), false);
  assert.equal(isBranchAdminRole('BRANCH_ADMIN'), true);
  assert.equal(isAdminRole('SUPER_ADMIN'), true);
  assert.equal(isAdminRole('BRANCH_ADMIN'), true);
  assert.equal(isAdminRole('STUDENT'), false);
});

test('portal matching permits SUPER_ADMIN and BRANCH_ADMIN on ADMIN portal and isolates STUDENT/COMPANY', () => {
  assert.equal(isRoleAllowedForPortal({ expectedPortal: 'ADMIN', actualRole: 'SUPER_ADMIN' }), true);
  assert.equal(isRoleAllowedForPortal({ expectedPortal: 'ADMIN', actualRole: 'BRANCH_ADMIN' }), true);
  assert.equal(isRoleAllowedForPortal({ expectedPortal: 'ADMIN', actualRole: 'STUDENT' }), false);
  assert.equal(isRoleAllowedForPortal({ expectedPortal: 'ADMIN', actualRole: 'COMPANY' }), false);

  assert.equal(isRoleAllowedForPortal({ expectedRole: 'STUDENT', actualRole: 'STUDENT' }), true);
  assert.equal(isRoleAllowedForPortal({ expectedRole: 'STUDENT', actualRole: 'BRANCH_ADMIN' }), false);
  assert.equal(isRoleAllowedForPortal({ expectedRole: 'COMPANY', actualRole: 'COMPANY' }), true);
  assert.equal(isRoleAllowedForPortal({ expectedRole: 'COMPANY', actualRole: 'SUPER_ADMIN' }), false);
  assert.equal(isRoleAllowedForPortal({ expectedPortal: 'ADMIN', actualRole: null }), false);
});

test('formatUserRoleLabel displays SUPER_ADMIN and BRANCH_ADMIN with department branch', () => {
  assert.equal(formatUserRoleLabel({ role: 'SUPER_ADMIN' }), 'SUPER_ADMIN');
  assert.equal(formatUserRoleLabel({ role: 'BRANCH_ADMIN', branch: 'IT' }), 'BRANCH_ADMIN · IT');
  assert.equal(formatUserRoleLabel({ role: 'BRANCH_ADMIN' }), 'BRANCH_ADMIN');
  assert.equal(formatUserRoleLabel({ role: 'STUDENT' }), 'STUDENT');
});

test('branchAdminUtils enforces the 8 approved JECRC Foundation branches and validation rules', () => {
  assert.deepEqual(FOUNDATION_BRANCH_CODES, ['CSE', 'IT', 'CSAI', 'ME', 'CE', 'EE', 'AIDS', 'ECE']);
  assert.equal(FOUNDATION_BRANCH_OPTIONS.length, 8);
  assert.equal(FOUNDATION_BRANCH_CODES.includes('AI'), false);
  assert.match(getBranchLabel('IT'), /Information Technology/);
  assert.match(getBranchLabel('AIDS'), /Artificial Intelligence & Data Science/);

  const validCreate = validateBranchAdminForm(
    {
      fullName: 'Dr. Meera Nair',
      email: 'meera.aids@jecrc.ac.in',
      password: 'BranchPass@123',
      branch: 'AIDS',
    },
    'create'
  );
  assert.deepEqual(validCreate, {});

  const rejectedAiCreate = validateBranchAdminForm(
    {
      fullName: 'Dr. Old Branch',
      email: 'old.ai@jecrc.ac.in',
      password: 'BranchPass@123',
      branch: 'AI',
    },
    'create'
  );
  assert.ok(rejectedAiCreate.branch);

  const invalidCreate = validateBranchAdminForm(
    {
      fullName: 'A',
      email: 'bad-email',
      password: 'short',
      branch: 'BIOTECH',
    },
    'create'
  );
  assert.ok(invalidCreate.fullName);
  assert.ok(invalidCreate.email);
  assert.ok(invalidCreate.password);
  assert.ok(invalidCreate.branch);

  // Edit mode permits omitting password while validating non-empty passwords
  const validEditNoPwd = validateBranchAdminForm(
    {
      fullName: 'Dr. Meera Nair',
      email: 'meera.it@jecrc.ac.in',
      password: '',
      branch: 'CSAI',
    },
    'edit'
  );
  assert.deepEqual(validEditNoPwd, {});

  const invalidEditShortPwd = validateBranchAdminForm(
    {
      fullName: 'Dr. Meera Nair',
      email: 'meera.it@jecrc.ac.in',
      password: '123',
      branch: 'CSAI',
    },
    'edit'
  );
  assert.ok(invalidEditShortPwd.password);
});

test('institutionalEmailUtils maps all 8 approved branches cleanly, keeps CSE/CSAI/AIDS distinct, and rejects AI', () => {
  assert.deepEqual(ALLOWED_FOUNDATION_BRANCHES, ['CSE', 'IT', 'CSAI', 'ME', 'CE', 'EE', 'AIDS', 'ECE']);
  assert.equal(ALLOWED_FOUNDATION_BRANCHES.includes('AI'), false);

  for (const branch of ALLOWED_FOUNDATION_BRANCHES) {
    const email = `student.test.${branch.toLowerCase()}27@jecrc.ac.in`;
    const result = evaluateStudentInstitutionalEmail(email);
    assert.equal(result.valid, true, `Expected ${email} to validate`);
    assert.equal(result.institution, 'JECRC_FOUNDATION');
    assert.equal(result.branch, branch);
  }

  const aiResult = evaluateStudentInstitutionalEmail('student.ai27@jecrc.ac.in');
  assert.equal(aiResult.valid, false);
  assert.equal(aiResult.branch, null);
  assert.match(aiResult.error, /AIDS/);
});

test('notificationUtils routes both admin roles to /admin/notifications and splits role targets', () => {
  const values = RECIPIENT_ROLE_OPTIONS.map((opt) => opt.value);
  assert.deepEqual(values, ['STUDENT', 'COMPANY', 'BRANCH_ADMIN', 'SUPER_ADMIN']);
  assert.equal(getNotificationCenterPath('SUPER_ADMIN'), '/admin/notifications');
  assert.equal(getNotificationCenterPath('BRANCH_ADMIN'), '/admin/notifications');
  assert.equal(getNotificationCenterPath('STUDENT'), '/student/notifications');
  assert.equal(getNotificationCenterPath('COMPANY'), '/company/notifications');
});
