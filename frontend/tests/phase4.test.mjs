import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';
import { fileURLToPath } from 'node:url';

import { buildUnprofiledCompanyParams } from '../src/features/admin/adminUtils.js';
import {
  ADMIN_SIDEBAR_NAV_BY_ROLE,
  BRANCH_ADMIN_ROLE,
  SUPER_ADMIN_ROLE,
} from '../src/utils/roleRoutes.js';

const TESTS_DIR = path.dirname(fileURLToPath(import.meta.url));
const SRC_DIR = path.resolve(TESTS_DIR, '../src');

test('companyService exposes listUnprofiledUsers and updateCompanyAccountStatus while preserving existing methods', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'services/companyService.js'), 'utf8');

  // Existing self-service & admin methods preserved
  assert.match(source, /createProfile:\s*\(/);
  assert.match(source, /getOwnProfile:\s*\(/);
  assert.match(source, /updateOwnProfile:\s*\(/);
  assert.match(source, /updateOwnRecruiterInfo:\s*\(/);
  assert.match(source, /createCompanyByAdmin:\s*\(/);
  assert.match(source, /listCompanies:\s*\(/);
  assert.match(source, /getCompanyById:\s*\(/);
  assert.match(source, /updateCompanyByAdmin:\s*\(/);
  assert.match(source, /updateCompanyVerification:\s*\(/);
  assert.match(source, /deleteCompanyByAdmin:\s*\(/);

  // Phase 4B endpoints
  assert.match(
    source,
    /listUnprofiledUsers:\s*\(params\)\s*=>[\s\S]*?api\.get\('\/companies\/unprofiled-users',\s*\{\s*params\s*\}\)/
  );
  assert.match(
    source,
    /updateCompanyAccountStatus:\s*\(companyId,\s*enabled\)\s*=>[\s\S]*?api\.patch\(`\/companies\/\$\{companyId\}\/account-status`,\s*\{\s*enabled\s*\}\)/
  );

  // Param builder trims search and omits blank search
  assert.deepEqual(
    buildUnprofiledCompanyParams({ page: 1, size: 10, sort: 'createdAt,desc', search: '  acme ' }),
    { page: 1, size: 10, sort: 'createdAt,desc', search: 'acme' }
  );
  assert.equal('search' in buildUnprofiledCompanyParams({ search: '   ' }), false);
});

test('CompanyFormModal integrates searchable unprofiled selector, pagination, states, manual userId fallback, and duplicate submit guard', () => {
  const source = fs.readFileSync(path.join(SRC_DIR, 'features/admin/CompanyFormModal.jsx'), 'utf8');

  assert.match(source, /companyService\.listUnprofiledUsers\(params\)/);
  assert.match(source, /handleSelectUnprofiledUser/);
  assert.match(source, /setUserId\(String\(candidate\.userId\)\)/);
  assert.match(source, /Registered Company User ID/);
  assert.match(source, /if\s*\(submitting\)\s*return;/);

  // Loading, error, empty, and pagination states
  assert.match(source, /unprofiledLoading/);
  assert.match(source, /unprofiledError/);
  assert.match(source, /No unprofiled COMPANY accounts found/);
  assert.match(source, /unprofiledMeta\.totalPages\s*>\s*1/);
});

test('ManageCompanies and CompanyDetailsModal support Active/Disabled status display and confirmed account status toggling', () => {
  const pageSource = fs.readFileSync(path.join(SRC_DIR, 'pages/admin/ManageCompanies.jsx'), 'utf8');
  const modalSource = fs.readFileSync(path.join(SRC_DIR, 'features/admin/CompanyDetailsModal.jsx'), 'utf8');

  assert.match(pageSource, /companyService\.updateCompanyAccountStatus\(companyId,\s*enabled\)/);
  assert.match(pageSource, /accountStatusTarget/);
  assert.match(pageSource, /loadCompanies\(\)/);
  assert.match(pageSource, /Activate Company Account/);
  assert.match(pageSource, /Deactivate Company Account/);

  assert.match(modalSource, /onUpdateAccountStatus/);
  assert.match(modalSource, /Deactivate Account/);
  assert.match(modalSource, /Activate Account/);
  assert.match(modalSource, /accountConfirmOpen/);
  assert.match(modalSource, /company\.accountEnabled !== false \? 'Active' : 'Disabled'/);
});

test('company management routes and navigation remain SUPER_ADMIN-only while COMPANY retains own profile', () => {
  const routesSource = fs.readFileSync(path.join(SRC_DIR, 'routes/AppRoutes.jsx'), 'utf8');

  const superRoutes = ADMIN_SIDEBAR_NAV_BY_ROLE[SUPER_ADMIN_ROLE].map((item) => item.to);
  const branchRoutes = ADMIN_SIDEBAR_NAV_BY_ROLE[BRANCH_ADMIN_ROLE].map((item) => item.to);
  assert.ok(superRoutes.includes('/admin/companies'));
  assert.equal(branchRoutes.includes('/admin/companies'), false);

  const superOnlyBlockMatch = routesSource.match(
    /<Route element=\{<ProtectedRoute allowedRoles=\{\[SUPER_ADMIN_ROLE\]\}[\s\S]*?<\/Route>\s*<\/Route>\s*<\/Route>/
  );
  assert.ok(superOnlyBlockMatch, 'Expected SUPER_ADMIN_ROLE-only nested route block');
  assert.match(superOnlyBlockMatch[0], /path="companies"/);

  assert.match(routesSource, /<Route path="profile" element=\{<CompanyProfile \/>\} \/>/);
});
