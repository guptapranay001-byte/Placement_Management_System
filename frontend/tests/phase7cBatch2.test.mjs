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

test('PT-021-02: Reports.jsx loads admin verification summary on mount/refresh only, not per analytics filter change', () => {
  const reportsSource = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/pages/admin/Reports.jsx'), 'utf8');

  assert.match(reportsSource, /const\s+loadAdminSummary\s*=\s*useCallback\s*\(\s*async\s*\(\)\s*=>/);
  assert.match(
    reportsSource,
    /loadAdminSummary\(\);[\s\S]*const\s+companiesPromise\s*=\s*canViewCompanies[\s\S]*Promise\.allSettled\(\[\s*companiesPromise,/
  );

  // loadAnalyticsSections must NOT invoke dashboardService.getAdminDashboard
  const analyticsSectionMatch = reportsSource.match(
    /const\s+loadAnalyticsSections\s*=\s*useCallback\([\s\S]*?const\s+loadCompanySection/
  );
  assert.ok(analyticsSectionMatch, 'Expected loadAnalyticsSections block');
  assert.doesNotMatch(analyticsSectionMatch[0], /dashboardService\.getAdminDashboard/);
});

test('PT-021-02: Company Dashboard renders checklist and recruiter details from companyInfo without duplicate getOwnProfile request', async () => {
  const companyDashSource = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/pages/company/Dashboard.jsx'), 'utf8');
  assert.doesNotMatch(companyDashSource, /companyService\.getOwnProfile/);

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pt021-company-'));
  const outFile = path.join(tmpDir, 'CompanyDash.bundle.cjs');
  try {
    await esbuild.build({
      entryPoints: [path.join(FRONTEND_ROOT, 'src/pages/company/Dashboard.jsx')],
      outfile: outFile,
      bundle: true,
      format: 'cjs',
      jsx: 'automatic',
      platform: 'node',
      external: ['react/jsx-runtime'],
      plugins: [
        {
          name: 'pt021-company-mocks',
          setup(build) {
            build.onResolve({ filter: /^react\/jsx-runtime$/ }, () => ({
              path: require.resolve('react/jsx-runtime'),
              external: true,
            }));
            build.onResolve({ filter: /^react$/ }, () => ({ path: 'react', namespace: 'mock-react' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-react' }, () => ({
              contents: `
                let idx = 0;
                const initialStates = ${JSON.stringify([
                  false,
                  '',
                  false,
                  {
                    companyInfo: {
                      companyId: 11,
                      companyName: 'Orion Cloud',
                      verificationStatus: 'VERIFIED',
                      industry: 'Cloud Software',
                      location: 'Bengaluru',
                      companySize: 'MEDIUM_201_1000',
                      website: 'https://orion.example.com',
                      description: 'Cloud infrastructure team',
                      contactEmail: 'hr@orion.example.com',
                      contactNumber: '+919988776655',
                      logoUrl: null,
                      verificationRemarks: 'Approved after campus call',
                      recruiterName: 'Riya Verma',
                      recruiterDesignation: 'Campus Lead',
                      recruiterEmail: 'riya@orion.example.com',
                      recruiterPhone: '+919911223344',
                    },
                    placementDrives: { totalDrivesCreated: 2, openDrives: 1, draftDrives: 0, closedDrives: 1, completedDrives: 0, cancelledDrives: 0 },
                    applications: { totalApplicationsReceived: 10, applied: 4, underReview: 2, shortlisted: 2, selected: 1, rejected: 1, withdrawn: 0 },
                    interviews: { totalInterviews: 4, upcomingInterviews: 2, overdueInterviews: 0, completedInterviews: 2, cancelledInterviews: 0, noShowInterviews: 0 },
                    offers: { totalOffers: 2, totalOffersIssued: 2, draft: 0, pending: 1, accepted: 1, rejected: 0, expired: 0, withdrawn: 0 },
                    hiringMetrics: { totalSelectedCandidates: 1, totalAcceptedOffers: 1, offerAcceptanceRate: 50, hiringConversionRate: 10 },
                  },
                  {
                    companyName: 'Orion Cloud',
                    verificationStatus: 'VERIFIED',
                    industry: 'Cloud Software',
                    location: 'Bengaluru',
                    companySize: 'MEDIUM_201_1000',
                    website: 'https://orion.example.com',
                    description: 'Cloud infrastructure team',
                    contactEmail: 'hr@orion.example.com',
                    contactNumber: '+919988776655',
                    verificationRemarks: 'Approved after campus call',
                    recruiterInfo: {
                      name: 'Riya Verma',
                      designation: 'Campus Lead',
                      email: 'riya@orion.example.com',
                      phone: '+919911223344',
                    },
                  },
                  [],
                  false,
                  [],
                  false,
                  false,
                ])};
                export function useState(init) {
                  const val = idx < initialStates.length ? initialStates[idx] : init;
                  idx += 1;
                  return [val, () => {}];
                }
                export function useCallback(fn) { return fn; }
                export function useEffect() {}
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
                const Icon = (props) => React.jsx('svg', { ...props });
                export const Building2 = Icon;
                export const Briefcase = Icon;
                export const Users = Icon;
                export const Calendar = Icon;
                export const Award = Icon;
                export const Bell = Icon;
                export const CheckCircle2 = Icon;
                export const Clock = Icon;
                export const ShieldAlert = Icon;
                export const AlertTriangle = Icon;
                export const ArrowRight = Icon;
                export const Globe = Icon;
                export const MapPin = Icon;
                export const Mail = Icon;
                export const UserCheck = Icon;
                export const TrendingUp = Icon;
                export const ListChecks = Icon;
                export const Circle = Icon;
              `,
              loader: 'js',
            }));
            build.onResolve({ filter: /\/hooks\/useAuth$/ }, () => ({ path: 'useAuth', namespace: 'mock-auth' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-auth' }, () => ({
              contents: `export function useAuth() { return { user: { fullName: 'Riya Verma', role: 'COMPANY' } }; }`,
              loader: 'js',
            }));
            build.onResolve({ filter: /\/services\/.+$/ }, () => ({ path: 'services', namespace: 'mock-services' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-services' }, () => ({
              contents: `
                const emptyAsync = async () => ({});
                export const dashboardService = { getCompanyDashboard: emptyAsync };
                export const applicationService = { getCompanyApplications: emptyAsync };
                export const notificationService = { getMyNotifications: emptyAsync };
              `,
              loader: 'js',
            }));
          },
        },
      ],
    });

    const mod = require(outFile);
    const Component = mod.default;
    const html = renderToStaticMarkup(React.createElement(Component));
    assert.match(html, /7\/7 completed/);
    assert.match(html, /Approved after campus call/);
    assert.match(html, /Campus Lead/);
    assert.match(html, /\+919911223344/);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});
