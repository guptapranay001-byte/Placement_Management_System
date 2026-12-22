import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import test from 'node:test';

const frontendRoot = path.resolve(import.meta.dirname, '..');
const sidebarPath = path.join(frontendRoot, 'src/components/sidebar/Sidebar.jsx');
const routesPath = path.join(frontendRoot, 'src/routes/AppRoutes.jsx');
const preparationPagePath = path.join(frontendRoot, 'src/pages/student/Preparation.jsx');
const postJobPagePath = path.join(frontendRoot, 'src/pages/company/PostJob.jsx');

function collectSourceFiles(dir) {
  const results = [];
  for (const entry of fs.readdirSync(dir, { withFileTypes: true })) {
    const fullPath = path.join(dir, entry.name);
    if (entry.isDirectory()) {
      results.push(...collectSourceFiles(fullPath));
    } else if (/\.(js|jsx|ts|tsx)$/.test(entry.name)) {
      results.push(fullPath);
    }
  }
  return results;
}

test('PT-022: Sidebar removes student Preparation link while keeping all active student and company navigation', () => {
  const sidebarSource = fs.readFileSync(sidebarPath, 'utf8');

  assert.doesNotMatch(sidebarSource, /label:\s*'Preparation'/);
  assert.doesNotMatch(sidebarSource, /\/student\/preparation/);

  for (const expectedStudentPath of [
    '/student/dashboard',
    '/student/drives',
    '/student/profile',
    '/student/applications',
    '/student/resume',
    '/student/interviews',
    '/student/offers',
    '/student/attendance',
    '/student/notifications',
  ]) {
    assert.ok(
      sidebarSource.includes(expectedStudentPath),
      `Expected STUDENT nav link missing: ${expectedStudentPath}`
    );
  }

  for (const expectedCompanyPath of [
    '/company/dashboard',
    '/company/profile',
    '/company/applicants',
    '/company/interviews',
    '/company/offers',
    '/company/notifications',
  ]) {
    assert.ok(
      sidebarSource.includes(expectedCompanyPath),
      `Expected COMPANY nav link missing: ${expectedCompanyPath}`
    );
  }
});

test('PT-022: AppRoutes redirects bookmarked /student/preparation and /company/post-job safely without dead imports', () => {
  const routesSource = fs.readFileSync(routesPath, 'utf8');

  assert.doesNotMatch(routesSource, /pages\/student\/Preparation/);
  assert.doesNotMatch(routesSource, /pages\/company\/PostJob/);
  assert.match(
    routesSource,
    /<Route\s+path="preparation"\s+element={<Navigate\s+to="\/student\/dashboard"\s+replace\s+\/>}\s*\/>/
  );
  assert.match(
    routesSource,
    /<Route\s+path="post-job"\s+element={<Navigate\s+to="\/company\/dashboard"\s+replace\s+\/>}\s*\/>/
  );
});

test('PT-022: dead Preparation.jsx and PostJob.jsx pages are deleted with zero stale source imports', () => {
  assert.equal(fs.existsSync(preparationPagePath), false);
  assert.equal(fs.existsSync(postJobPagePath), false);

  const srcFiles = collectSourceFiles(path.join(frontendRoot, 'src'));
  for (const file of srcFiles) {
    const content = fs.readFileSync(file, 'utf8');
    assert.doesNotMatch(content, /pages\/student\/Preparation/, `Stale Preparation import in ${file}`);
    assert.doesNotMatch(content, /pages\/company\/PostJob/, `Stale PostJob import in ${file}`);
    assert.doesNotMatch(content, /\/student\/preparation/, `Stale /student/preparation link in ${file}`);
  }
});
