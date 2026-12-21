import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import * as esbuild from 'esbuild';

const require = createRequire(import.meta.url);
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const FRONTEND_ROOT = path.resolve(__dirname, '..');

async function bundleAndRender(entryRelativePath, { authValue, states }) {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pt7c-test-'));
  const outFile = path.join(tmpDir, 'Component.bundle.cjs');

  try {
    await esbuild.build({
      entryPoints: [path.join(FRONTEND_ROOT, entryRelativePath)],
      outfile: outFile,
      bundle: true,
      format: 'cjs',
      jsx: 'automatic',
      platform: 'node',
      external: ['react/jsx-runtime'],
      plugins: [
        {
          name: 'phase7c-test-mocks',
          setup(build) {
            build.onResolve({ filter: /^react\/jsx-runtime$/ }, () => ({
              path: require.resolve('react/jsx-runtime'),
              external: true,
            }));
            build.onResolve({ filter: /^react$/ }, () => ({ path: 'react', namespace: 'mock-react' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-react' }, () => ({
              contents: `
                let stateIndex = 0;
                const initialStates = ${JSON.stringify(states)};
                export function useState(init) {
                  const val = stateIndex < initialStates.length ? initialStates[stateIndex] : init;
                  stateIndex += 1;
                  return [val, () => {}];
                }
                export function useCallback(fn) { return fn; }
                export function useEffect() {}
                export function useMemo(fn) { return fn(); }
              `,
              loader: 'js',
            }));

            build.onResolve({ filter: /^react-router-dom$/ }, () => ({ path: 'rrd', namespace: 'mock-rrd' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-rrd' }, () => ({
              contents: `
                import React from 'react/jsx-runtime';
                export function Link({ to, children, ...rest }) {
                  return React.jsx('a', { href: to, ...rest, children });
                }
              `,
              loader: 'js',
            }));

            build.onResolve({ filter: /^lucide-react$/ }, () => ({ path: 'lucide', namespace: 'mock-lucide' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-lucide' }, () => ({
              contents: `
                import React from 'react/jsx-runtime';
                const Icon = (props) => React.jsx('svg', { 'data-icon': true, ...props });
                export const Users = Icon;
                export const Building2 = Icon;
                export const Briefcase = Icon;
                export const FileText = Icon;
                export const Calendar = Icon;
                export const Award = Icon;
                export const TrendingUp = Icon;
                export const Bell = Icon;
                export const Clock = Icon;
                export const CheckCircle2 = Icon;
                export const AlertTriangle = Icon;
                export const ArrowRight = Icon;
                export const BarChart3 = Icon;
                export const ShieldCheck = Icon;
                export const Lock = Icon;
                export const Compass = Icon;
                export const UserCheck = Icon;
                export const MapPin = Icon;
                export const Video = Icon;
                export const ShieldAlert = Icon;
                export const Globe = Icon;
                export const Mail = Icon;
                export const ListChecks = Icon;
                export const Circle = Icon;
                export const Filter = Icon;
                export const RotateCcw = Icon;
                export const Info = Icon;
                export const AlertCircle = Icon;
                export const Search = Icon;
                export const IndianRupee = Icon;
                export const CalendarClock = Icon;
                export const GraduationCap = Icon;
              `,
              loader: 'js',
            }));

            build.onResolve({ filter: /\/hooks\/useAuth$/ }, () => ({ path: 'useAuth', namespace: 'mock-auth' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-auth' }, () => ({
              contents: `export function useAuth() { return ${JSON.stringify(authValue || {})}; }`,
              loader: 'js',
            }));

            build.onResolve({ filter: /\/services\/.+$/ }, () => ({ path: 'services', namespace: 'mock-services' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-services' }, () => ({
              contents: `
                const emptyAsync = async () => ({});
                export const dashboardService = {
                  getAdminDashboard: emptyAsync,
                  getBranchAdminDashboard: emptyAsync,
                  getStudentDashboard: emptyAsync,
                  getCompanyDashboard: emptyAsync,
                };
                export const analyticsService = {
                  getPlacementAnalytics: emptyAsync,
                  getRecruitmentTrends: emptyAsync,
                };
                export const studentService = { listStudents: emptyAsync };
                export const companyService = { listCompanies: emptyAsync, getOwnProfile: emptyAsync };
                export const applicationService = {
                  getAdminApplications: emptyAsync,
                  getMyApplications: emptyAsync,
                  getCompanyApplications: emptyAsync,
                };
                export const placementService = { getOpenDrives: emptyAsync };
                export const notificationService = {
                  getAdminNotifications: emptyAsync,
                  getMyNotifications: emptyAsync,
                };
              `,
              loader: 'js',
            }));
          },
        },
      ],
    });

    const mod = require(outFile);
    const Component = mod.default || mod[Object.keys(mod)[0]];
    return renderToStaticMarkup(React.createElement(Component));
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
}

test('dashboardService exposes getBranchAdminDashboard targeting /dashboard/branch-admin', async () => {
  const source = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/services/dashboardService.js'), 'utf8');
  assert.match(source, /getBranchAdminDashboard:\s*\(\)\s*=>\s*api\.get\('\/dashboard\/branch-admin'\)/);

  const built = await esbuild.build({
    entryPoints: [path.join(FRONTEND_ROOT, 'src/services/dashboardService.js')],
    bundle: true,
    write: false,
    format: 'cjs',
    platform: 'node',
    plugins: [
      {
        name: 'mock-api-client',
        setup(build) {
          build.onResolve({ filter: /^\.\/api$/ }, () => ({
            path: 'mock-api',
            namespace: 'mock-api',
          }));
          build.onLoad({ filter: /.*/, namespace: 'mock-api' }, () => ({
            contents: 'export default { get: (url) => Promise.resolve({ data: { data: { calledPath: url } } }) };',
            loader: 'js',
          }));
        },
      },
    ],
  });

  const mod = { exports: {} };
  const fn = new Function('exports', 'module', built.outputFiles[0].text);
  fn(mod.exports, mod);
  const { dashboardService } = mod.exports;

  assert.equal(typeof dashboardService.getBranchAdminDashboard, 'function');
  assert.deepEqual(await dashboardService.getBranchAdminDashboard(), { calledPath: '/dashboard/branch-admin' });
  assert.deepEqual(await dashboardService.getAdminDashboard(), { calledPath: '/dashboard/admin' });
});

test('PT-006-01: admin Dashboard renders live branch KPIs and /admin/drives link for BRANCH_ADMIN without Super Admin calls', async () => {
  const adminDashSource = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/pages/admin/Dashboard.jsx'), 'utf8');
  assert.match(adminDashSource, /dashboardService\.getBranchAdminDashboard\(\)/);
  assert.match(adminDashSource, /to="\/admin\/drives"/);

  const html = await bundleAndRender('src/pages/admin/Dashboard.jsx', {
    authValue: {
      user: { fullName: 'Dr. Kavita', role: 'BRANCH_ADMIN', branch: 'CSAI' },
      isSuperAdmin: false,
      isBranchAdmin: true,
      branch: 'CSAI',
    },
    states: [
      false, // loading
      '', // error
      null, // dashboard (super)
      {
        assignedBranch: 'CSAI',
        assignedBranchName: 'Computer Science & Artificial Intelligence',
        studentStatistics: {
          totalRegisteredStudents: 42,
          verifiedStudents: 38,
          pendingVerificationStudents: 3,
          rejectedStudents: 1,
          placedStudents: 19,
          unplacedStudents: 18,
          optedOutStudents: 5,
        },
        placementStatistics: {
          totalEligibleStudents: 34,
          totalPlacedStudents: 19,
          placementPercentage: 55.88,
          averagePackage: 11.2,
          highestPackage: 24.5,
          lowestPackage: 6.0,
          acceptedOffersCount: 21,
        },
        driveStatistics: {
          totalAccessibleDrives: 9,
          openDrives: 4,
          currentlyOpenDrives: 3,
          draftDrives: 1,
          closedDrives: 2,
          completedDrives: 2,
          cancelledDrives: 0,
        },
      },
    ],
  });

  assert.match(html, /Branch: CSAI/);
  assert.match(html, /Branch Students/);
  assert.match(html, /42/);
  assert.match(html, /55\.88%/);
  assert.match(html, /24\.5 LPA/);
  assert.match(html, /href="\/admin\/drives"/);
  assert.match(html, /href="\/admin\/students"/);
  assert.match(html, /3 currently open/);
});

test('PT-006-03: Super Admin Dashboard displays Withdrawn chips on Applications and Offers StageRows', async () => {
  const html = await bundleAndRender('src/pages/admin/Dashboard.jsx', {
    authValue: {
      user: { fullName: 'Chief TPO', role: 'SUPER_ADMIN' },
      isSuperAdmin: true,
      isBranchAdmin: false,
      branch: null,
    },
    states: [
      false, // loading
      '', // error
      {
        studentStatistics: { totalRegisteredStudents: 100, verifiedStudents: 90, pendingVerificationStudents: 10, placedStudents: 40, unplacedStudents: 55, optedOutStudents: 5 },
        companyStatistics: { totalCompanies: 20, verifiedCompanies: 18, pendingVerificationCompanies: 2, rejectedCompanies: 0 },
        driveStatistics: { totalDrives: 15, openDrives: 5, completedDrives: 6 },
        applicationStatistics: { totalApplications: 60, applied: 10, underReview: 10, shortlisted: 15, selected: 12, rejected: 8, withdrawn: 5 },
        interviewStatistics: { totalInterviews: 30, scheduled: 5, rescheduled: 2, completed: 18, cancelled: 3, noShow: 2 },
        offerStatistics: { totalOffers: 25, draft: 3, pending: 4, accepted: 12, rejected: 2, expired: 1, withdrawn: 3 },
        placementStatistics: { totalEligibleStudents: 85, totalPlacedStudents: 40, placementPercentage: 47.06, averagePackage: 12.0, highestPackage: 30.0, lowestPackage: 5.0, acceptedOffersCount: 12 },
      },
      null,
      { branchWisePlacement: [] },
      [],
      [],
      [],
      [],
      [],
    ],
  });

  const withdrawnMatches = html.match(/Withdrawn:.*?\b(5|3)\b/g) || [];
  assert.equal(withdrawnMatches.length, 2, 'Expected Withdrawn chips on both Applications and Offers');
});

test('PT-006-02 / PT-006-03: Company and Student Dashboards surface released vs draft/withdrawn offers and overdue/no-show interviews', async () => {
  const companyHtml = await bundleAndRender('src/pages/company/Dashboard.jsx', {
    authValue: { user: { fullName: 'Acme Recruiter', role: 'COMPANY' } },
    states: [
      false,
      '',
      false,
      {
        companyInfo: { companyName: 'Acme Corp', verificationStatus: 'VERIFIED', industry: 'IT', location: 'Jaipur', companySize: 'MEDIUM_201_1000' },
        placementDrives: { totalDrivesCreated: 3, openDrives: 1, draftDrives: 0, closedDrives: 1, completedDrives: 1, cancelledDrives: 0 },
        applications: { totalApplicationsReceived: 20, applied: 4, underReview: 3, shortlisted: 5, selected: 4, rejected: 3, withdrawn: 1 },
        interviews: { totalInterviews: 10, upcomingInterviews: 3, overdueInterviews: 2, completedInterviews: 3, cancelledInterviews: 1, noShowInterviews: 1 },
        offers: { totalOffers: 6, totalOffersIssued: 4, draft: 2, pending: 1, accepted: 2, rejected: 0, expired: 0, withdrawn: 1 },
        hiringMetrics: { totalSelectedCandidates: 4, totalAcceptedOffers: 2, offerAcceptanceRate: 50, hiringConversionRate: 10 },
      },
      null,
      [],
      false,
      [],
      false,
      false,
    ],
  });

  assert.match(companyHtml, /Offer Breakdown \(4 issued .* 2 draft\)/);
  assert.match(companyHtml, /2 accepted .* 2 draft .* 1 withdrawn .* 50% acceptance/);
  assert.match(companyHtml, /2 overdue .* 1 no-show/);

  const studentHtml = await bundleAndRender('src/pages/student/Dashboard.jsx', {
    authValue: { user: { fullName: 'Ishita', role: 'STUDENT' } },
    states: [
      false,
      '',
      false,
      {
        profile: { verificationStatus: 'VERIFIED', placementStatus: 'UNPLACED', profileCompletionPercentage: 85 },
        applications: { totalApplications: 5, shortlisted: 2, selected: 1 },
        interviews: { totalInterviews: 4, upcomingInterviews: 1, overdueInterviews: 1, completedInterviews: 1, cancelledInterviews: 0, noShowInterviews: 1 },
        offers: { totalReceivedOffers: 3, pendingOffers: 1, acceptedOffers: 0, rejectedOffers: 0, expiredOffers: 1, withdrawnOffers: 1 },
        placementDrives: { totalCurrentlyOpenDrives: 2, totalEligibleDrives: 1 },
        recentApplications: [],
        upcomingInterviews: [],
        recentOffers: [],
        recentNotifications: [],
      },
      [],
      {},
    ],
  });

  assert.match(studentHtml, /1 overdue .* 1 no-show/);
  assert.match(studentHtml, /1 expired .* 1 withdrawn \(3 total\)/);
});

test('PT-009-02: Reports and AnalyticsFilterBar accurately describe placement activity filtering', () => {
  const reportsSource = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/pages/admin/Reports.jsx'), 'utf8');
  const filterBarSource = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/features/analytics/AnalyticsFilterBar.jsx'), 'utf8');

  assert.doesNotMatch(filterBarSource, /student registration timestamps/i);
  assert.match(filterBarSource, /placement activity timestamps/i);
  assert.doesNotMatch(reportsSource, /student registration date range/i);
  assert.match(reportsSource, /matching applications, interviews, or offers/i);
});
