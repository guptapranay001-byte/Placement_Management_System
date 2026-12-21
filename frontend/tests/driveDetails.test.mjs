import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
import os from 'node:os';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import * as esbuild from 'esbuild';

const require = createRequire(import.meta.url);

const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const FRONTEND_ROOT = path.resolve(__dirname, '..');
const DRIVE_DETAILS_PATH = path.join(FRONTEND_ROOT, 'src/pages/student/DriveDetails.jsx');

test('PT-024: DriveDetails.jsx has only one legitimate eligibilityItems calculation', () => {
  const source = fs.readFileSync(DRIVE_DETAILS_PATH, 'utf8');
  const matches = source.match(/buildEligibilityRequirementItems\s*\(/g) || [];
  assert.equal(matches.length, 1, 'Expected exactly one buildEligibilityRequirementItems call');

  const detailStatSection = source.slice(source.indexOf('function DetailStat('));
  assert.equal(
    detailStatSection.includes('buildEligibilityRequirementItems'),
    false,
    'DetailStat and EligibilityRow must not reference eligibility calculation or undefined variables'
  );
});

test('PT-024: DriveDetails, DetailStat, and EligibilityRow render genuinely with mocked drive/eligibility/profile without ReferenceError', async () => {
  const mockDrive = {
    id: 42,
    jobTitle: 'Software Engineer',
    companyName: 'Acme Corp',
    companyIndustry: 'Software',
    jobLocation: 'Jaipur',
    workMode: 'HYBRID',
    employmentType: 'FULL_TIME',
    ctcLpa: 12.5,
    vacancies: 5,
    status: 'OPEN',
    applicationOpeningDate: '2026-01-01T00:00:00',
    applicationClosingDate: '2099-12-31T23:59:59',
    minCgpa: 7.0,
    maxActiveBacklogs: 0,
    eligibleBranches: ['CSE', 'IT'],
    eligibleGraduationYears: [2027],
    requiredSkills: ['Java', 'React'],
    jobDescription: 'Build placement systems.',
    selectionProcess: 'Online Test -> Technical Interview -> HR',
  };

  const mockEligibility = {
    eligible: true,
    applicationWindowOpen: true,
    companyVerified: true,
    companyEnabled: true,
    studentVerified: true,
    studentUnplaced: true,
    cgpaMet: true,
    backlogsMet: true,
    branchEligible: true,
    graduationYearEligible: true,
    matchedSkills: ['Java', 'React'],
    missingSkills: [],
    reasons: [],
  };

  const mockProfile = {
    academicDetails: {
      branch: 'IT',
      cgpa: 8.6,
      activeBacklogs: 0,
      graduationYear: 2027,
    },
    verificationStatus: 'VERIFIED',
    placementStatus: 'UNPLACED',
  };

  // Bundle DriveDetails.jsx with mocked React hooks (for loaded state), router, icons, and services.
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pt024-test-'));
  const outFile = path.join(tmpDir, 'DriveDetails.bundle.cjs');

  try {
    await esbuild.build({
      entryPoints: [DRIVE_DETAILS_PATH],
      outfile: outFile,
      bundle: true,
      format: 'cjs',
      jsx: 'automatic',
      platform: 'node',
      external: ['react/jsx-runtime'],
      plugins: [
        {
          name: 'pt024-test-mocks',
          setup(build) {
            build.onResolve({ filter: /^react\/jsx-runtime$/ }, () => ({
              path: require.resolve('react/jsx-runtime'),
              external: true,
            }));
            build.onResolve({ filter: /^react$/ }, () => ({ path: 'react', namespace: 'mock-react' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-react' }, () => ({
              contents: `
                let stateIndex = 0;
                const initialStates = [
                  ${JSON.stringify(mockDrive)},
                  ${JSON.stringify(mockEligibility)},
                  ${JSON.stringify(mockProfile)},
                  null,
                  false,
                  false,
                  false,
                  null,
                  '',
                  '',
                  ''
                ];
                export function resetHookState() { stateIndex = 0; }
                export function useState(init) {
                  const val = stateIndex < initialStates.length ? initialStates[stateIndex] : init;
                  stateIndex += 1;
                  return [val, () => {}];
                }
                export function useRef(init) { return { current: init }; }
                export function useCallback(fn) { return fn; }
                export function useEffect() {}
              `,
              loader: 'js',
            }));

            build.onResolve({ filter: /^react-router-dom$/ }, () => ({ path: 'rrd', namespace: 'mock-rrd' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-rrd' }, () => ({
              contents: `
                import React from 'react/jsx-runtime';
                export function useParams() { return { driveId: '42' }; }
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
                export const ArrowLeft = Icon;
                export const Building2 = Icon;
                export const MapPin = Icon;
                export const IndianRupee = Icon;
                export const CalendarClock = Icon;
                export const Users = Icon;
                export const CheckCircle2 = Icon;
                export const XCircle = Icon;
                export const AlertTriangle = Icon;
                export const RefreshCw = Icon;
                export const Send = Icon;
                export const Loader2 = Icon;
                export const RotateCcw = Icon;
              `,
              loader: 'js',
            }));

            build.onResolve({ filter: /\/services\/(placementService|applicationService|studentService)$/ }, () => ({
              path: 'services',
              namespace: 'mock-services',
            }));
            build.onLoad({ filter: /.*/, namespace: 'mock-services' }, () => ({
              contents: `
                export const placementService = { getOpenDriveById: async () => null, checkEligibility: async () => null };
                export const applicationService = { getMyApplications: async () => ({ content: [] }), applyToDrive: async () => null };
                export const studentService = { getProfile: async () => null };
              `,
              loader: 'js',
            }));
          },
        },
      ],
    });

    const mod = require(outFile);
    const DriveDetails = mod.default;

    const html = renderToStaticMarkup(React.createElement(DriveDetails));

    assert.match(html, /Software Engineer/);
    assert.match(html, /Acme Corp/);
    assert.match(html, /Jaipur/);
    assert.match(html, /Eligible Requirements \(/);
    assert.match(html, /Minimum CGPA/);
    assert.match(html, /Active Backlogs/);
    assert.match(html, /Eligible Branch/);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});
