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

function loadBundleModule(outfile) {
  delete require.cache[require.resolve(outfile)];
  return require(outfile);
}

test('PT-018: offerService exposes deleteCompanyDraftOffer and calls DELETE /offers/company/:id', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pt018-offer-svc-'));
  const outfile = path.join(tmpDir, 'offerService.cjs');

  try {
    await esbuild.build({
      entryPoints: [path.join(FRONTEND_ROOT, 'src/services/offerService.js')],
      outfile,
      bundle: true,
      format: 'cjs',
      platform: 'node',
      plugins: [
        {
          name: 'mock-api',
          setup(build) {
            build.onResolve({ filter: /^\.\/api$/ }, () => ({ path: 'api', namespace: 'mock-api' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-api' }, () => ({
              contents: `
                export const calls = [];
                export function downloadBlob() {}
                export function uploadMultipart() {}
                const api = {
                  get: async () => ({ data: { data: null } }),
                  post: async () => ({ data: { data: null } }),
                  put: async () => ({ data: { data: null } }),
                  patch: async () => ({ data: { data: null } }),
                  delete: async (url) => {
                    calls.push({ method: 'delete', url });
                    return { data: { success: true, message: 'Draft offer deleted successfully', data: null } };
                  },
                };
                export default api;
              `,
              loader: 'js',
            }));
          },
        },
      ],
    });

    const { offerService } = loadBundleModule(outfile);
    assert.equal(typeof offerService.deleteCompanyDraftOffer, 'function');
    const result = await offerService.deleteCompanyDraftOffer(77);
    assert.equal(result.success, true);

    const source = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/services/offerService.js'), 'utf8');
    assert.match(source, /deleteCompanyDraftOffer:\s*\(offerId\)\s*=>\s*api\.delete\(`\/offers\/company\/\$\{offerId\}`\)/);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('PT-018: company Offers.jsx renders Delete Draft action ONLY for DRAFT offers, passes onDeleteDraft to modal, and confirms deletion', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pt018-offers-ui-'));
  const outfile = path.join(tmpDir, 'Offers.cjs');

  try {
    const deleteCalls = [];
    const loadCalls = [];
    globalThis.__pt018OffersMock = {
      deleteCalls,
      loadCalls,
      stateValues: [
        { search: '', driveId: '', status: '', employmentType: '', minCtcLpa: '', maxCtcLpa: '' }, // filters
        { search: '', driveId: '', status: '', employmentType: '', minCtcLpa: '', maxCtcLpa: '' }, // appliedFilters
        0, // page
        false, // loading
        '', // error
        false, // profileMissing
        {
          content: [
            {
              id: 101,
              status: 'DRAFT',
              jobTitle: 'Backend Engineer',
              studentName: 'Aarav Sharma',
              studentEnrollmentNumber: '23BCON101',
              studentBranch: 'CSE',
              ctcLpa: 18.5,
              employmentType: 'FULL_TIME',
              workLocation: 'Bengaluru',
              expectedJoiningDate: '2027-07-01',
              offerExpiryDate: '2027-05-01T18:00:00',
              offerLetterAvailable: true,
            },
            {
              id: 102,
              status: 'PENDING',
              jobTitle: 'Cloud Engineer',
              studentName: 'Neha Verma',
              studentEnrollmentNumber: '23BCON102',
              studentBranch: 'IT',
              ctcLpa: 15.0,
              employmentType: 'FULL_TIME',
              workLocation: 'Pune',
              expectedJoiningDate: '2027-07-01',
              offerExpiryDate: '2027-05-01T18:00:00',
              offerLetterAvailable: false,
            },
            {
              id: 103,
              status: 'ACCEPTED',
              jobTitle: 'SDE I',
              studentName: 'Rohan Gupta',
              studentEnrollmentNumber: '23BCON103',
              studentBranch: 'CSAI',
              ctcLpa: 22.0,
              employmentType: 'FULL_TIME',
              workLocation: 'Hyderabad',
              expectedJoiningDate: '2027-07-01',
              offerExpiryDate: '2027-05-01T18:00:00',
              offerLetterAvailable: true,
            },
          ],
          page: 0,
          size: 10,
          totalPages: 1,
          totalElements: 3,
          last: true,
        }, // pagedOffers
        [], // driveOptions
        [], // selectedApplications
        false, // formOpen
        'create', // formMode
        null, // editingOffer
        false, // submittingForm
        '', // formApiError
        {}, // formFieldErrors
        false, // detailOpen
        null, // selectedOfferId
        false, // detailLoading
        '', // detailError
        null, // detailData
        '', // busyAction
        0, // letterUploadProgress
        '', // letterError
        null, // releaseTarget
        null, // withdrawTarget
        '', // withdrawRemarks
        { id: 101, jobTitle: 'Backend Engineer', studentName: 'Aarav Sharma', status: 'DRAFT' }, // deleteTarget
        '', // actionSuccess
        '', // actionError
      ],
      capturedModals: [],
    };

    await esbuild.build({
      entryPoints: [path.join(FRONTEND_ROOT, 'src/pages/company/Offers.jsx')],
      outfile,
      bundle: true,
      format: 'cjs',
      jsx: 'automatic',
      platform: 'node',
      external: ['react/jsx-runtime'],
      plugins: [
        {
          name: 'mock-offers-deps',
          setup(build) {
            build.onResolve({ filter: /^react\/jsx-runtime$/ }, () => ({
              path: require.resolve('react/jsx-runtime'),
              external: true,
            }));
            build.onResolve({ filter: /^react$/ }, () => ({ path: 'react', namespace: 'mock-react' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-react' }, () => ({
              contents: `
                let idx = 0;
                export function resetHooks() { idx = 0; }
                export function useState(init) {
                  const vals = globalThis.__pt018OffersMock.stateValues;
                  const current = idx < vals.length ? vals[idx] : init;
                  idx += 1;
                  return [current, () => {}];
                }
                export function useCallback(fn) { return fn; }
                export function useEffect() {}
                export function useRef(init) { return { current: init }; }
              `,
              loader: 'js',
            }));
            build.onResolve({ filter: /^react-router-dom$/ }, () => ({ path: 'rrd', namespace: 'mock-rrd' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-rrd' }, () => ({
              contents: `
                import React from 'react/jsx-runtime';
                export function useSearchParams() { return [new URLSearchParams(), () => {}]; }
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
                export const Award = Icon;
                export const Plus = Icon;
                export const Search = Icon;
                export const Filter = Icon;
                export const RotateCcw = Icon;
                export const ChevronLeft = Icon;
                export const ChevronRight = Icon;
                export const Eye = Icon;
                export const Edit3 = Icon;
                export const Trash2 = Icon;
                export const Send = Icon;
                export const FileText = Icon;
                export const Download = Icon;
                export const AlertTriangle = Icon;
                export const CheckCircle2 = Icon;
                export const ArrowRight = Icon;
                export const Loader2 = Icon;
                export const X = Icon;
              `,
              loader: 'js',
            }));
            build.onResolve({ filter: /services\/offerService$/ }, () => ({ path: 'os', namespace: 'mock-os' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-os' }, () => ({
              contents: `
                export const offerService = {
                  getCompanyOffers: async (...args) => {
                    globalThis.__pt018OffersMock.loadCalls.push(args);
                    return { content: [], page: 0, totalPages: 0, totalElements: 0, last: true };
                  },
                  deleteCompanyDraftOffer: async (id) => {
                    globalThis.__pt018OffersMock.deleteCalls.push(id);
                    return { success: true };
                  },
                };
              `,
              loader: 'js',
            }));
            build.onResolve({ filter: /services\/applicationService$/ }, () => ({ path: 'as', namespace: 'mock-as' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-as' }, () => ({
              contents: `export const applicationService = { getCompanyApplications: async () => ({ content: [], totalPages: 1 }) };`,
              loader: 'js',
            }));
            build.onResolve({ filter: /OfferDetailsModal$/ }, () => ({ path: 'odm', namespace: 'mock-odm' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-odm' }, () => ({
              contents: `
                import React from 'react/jsx-runtime';
                export function OfferDetailsModal(props) {
                  globalThis.__pt018OffersMock.capturedDetailsProps = props;
                  return React.jsx('div', { 'data-modal': 'offer-details', 'data-has-delete': Boolean(props.onDeleteDraft) });
                }
              `,
              loader: 'js',
            }));
            build.onResolve({ filter: /ConfirmDialog$/ }, () => ({ path: 'cd', namespace: 'mock-cd' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-cd' }, () => ({
              contents: `
                import React from 'react/jsx-runtime';
                export function ConfirmDialog(props) {
                  globalThis.__pt018OffersMock.capturedModals.push(props);
                  return props.open
                    ? React.jsx('div', { 'data-confirm-title': props.title, children: props.confirmLabel })
                    : null;
                }
              `,
              loader: 'js',
            }));
          },
        },
      ],
    });

    const OffersComponent = loadBundleModule(outfile).default;
    const html = renderToStaticMarkup(React.createElement(OffersComponent));

    // Only the single DRAFT card (101) renders the delete draft button
    const deleteButtons = html.match(/aria-label="Delete Draft Offer"/g) || [];
    assert.equal(deleteButtons.length, 1);

    // Modal receives onDeleteDraft and ConfirmDialog renders for Delete Draft Offer
    assert.equal(typeof globalThis.__pt018OffersMock.capturedDetailsProps?.onDeleteDraft, 'function');
    const deleteDialog = globalThis.__pt018OffersMock.capturedModals.find(
      (m) => m.title === 'Delete Draft Offer'
    );
    assert.ok(deleteDialog, 'Delete Draft Offer ConfirmDialog should be present');
    assert.equal(deleteDialog.open, true);
    assert.equal(deleteDialog.confirmLabel, 'Yes, Delete Draft');

    // Confirming deletion calls deleteCompanyDraftOffer(101) and refreshes offer list
    await deleteDialog.onConfirm();
    assert.deepEqual(deleteCalls, [101]);
    assert.equal(loadCalls.length, 1);
  } finally {
    delete globalThis.__pt018OffersMock;
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('PT-018: authService exposes logoutAll and api.js allows refresh retry on /auth/logout-all', async () => {
  const authServiceSource = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/services/authService.js'), 'utf8');
  assert.match(authServiceSource, /logoutAll:\s*async\s*\(\)\s*=>\s*\{\s*const\s*\{\s*data\s*\}\s*=\s*await\s+api\.post\('\/auth\/logout-all'\);\s*return\s+data;\s*\}/);

  const apiSource = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/services/api.js'), 'utf8');
  assert.match(apiSource, /url\.includes\('\/auth\/logout'\)\s*&&\s*!url\.includes\('\/auth\/logout-all'\)/);

  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pt018-auth-svc-'));
  const outfile = path.join(tmpDir, 'authService.cjs');

  try {
    await esbuild.build({
      entryPoints: [path.join(FRONTEND_ROOT, 'src/services/authService.js')],
      outfile,
      bundle: true,
      format: 'cjs',
      platform: 'node',
      plugins: [
        {
          name: 'mock-api',
          setup(build) {
            build.onResolve({ filter: /^\.\/api$/ }, () => ({ path: 'api', namespace: 'mock-api' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-api' }, () => ({
              contents: `
                export const postCalls = [];
                const api = {
                  post: async (url, body) => {
                    postCalls.push({ url, body });
                    return { data: { success: true, message: 'Logged out from all active sessions', data: null } };
                  },
                  get: async () => ({ data: { data: null } }),
                };
                export default api;
              `,
              loader: 'js',
            }));
          },
        },
      ],
    });

    const { authService } = loadBundleModule(outfile);
    const res = await authService.logoutAll();
    assert.equal(res.success, true);
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('PT-018: AuthContext logoutAll and Navbar Sign out all devices clear session cleanly on success and network failure and redirect to role login portal', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'pt018-logout-all-ui-'));
  const authOut = path.join(tmpDir, 'AuthContext.cjs');
  const navOut = path.join(tmpDir, 'Navbar.cjs');

  try {
    let shouldFailApi = false;
    let clearCount = 0;
    const apiCalls = [];
    const navCalls = [];
    const capturedSetUsers = [];

    globalThis.__pt018AuthMock = {
      get shouldFailApi() { return shouldFailApi; },
      onClear: () => { clearCount += 1; },
      onApiCall: (endpoint) => apiCalls.push(endpoint),
      onNavigate: (to, opts) => navCalls.push({ to, opts }),
      onSetUser: (u) => capturedSetUsers.push(u),
    };

    await esbuild.build({
      entryPoints: [path.join(FRONTEND_ROOT, 'src/context/AuthContext.jsx')],
      outfile: authOut,
      bundle: true,
      format: 'cjs',
      jsx: 'automatic',
      platform: 'node',
      external: ['react/jsx-runtime'],
      plugins: [
        {
          name: 'mock-auth-ctx-deps',
          setup(build) {
            build.onResolve({ filter: /^react\/jsx-runtime$/ }, () => ({
              path: require.resolve('react/jsx-runtime'),
              external: true,
            }));
            build.onResolve({ filter: /^react$/ }, () => ({ path: 'react', namespace: 'mock-react' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-react' }, () => ({
              contents: `
                import React from 'react/jsx-runtime';
                export function createContext() {
                  return {
                    Provider: ({ value, children }) => {
                      globalThis.__pt018AuthMock.contextValue = value;
                      return React.jsx('div', { children });
                    },
                  };
                }
                export function useState(init) {
                  const val = typeof init === 'function' ? init() : init;
                  return [val, (next) => globalThis.__pt018AuthMock.onSetUser(next)];
                }
                export function useCallback(fn) { return fn; }
                export function useEffect() {}
                export function useMemo(fn) { return fn(); }
              `,
              loader: 'js',
            }));
            build.onResolve({ filter: /services\/api$/ }, () => ({ path: 'api', namespace: 'mock-api' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-api' }, () => ({
              contents: `export function setAuthFailureHandler() {} export function setAuthSessionHandler() {}`,
              loader: 'js',
            }));
            build.onResolve({ filter: /services\/authService$/ }, () => ({ path: 'as', namespace: 'mock-as' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-as' }, () => ({
              contents: `
                export const authService = {
                  logoutAll: async () => {
                    globalThis.__pt018AuthMock.onApiCall('/auth/logout-all');
                    if (globalThis.__pt018AuthMock.shouldFailApi) {
                      throw new Error('Network unavailable');
                    }
                    return { success: true };
                  },
                  logout: async () => ({ success: true }),
                  getCurrentUser: async () => null,
                };
              `,
              loader: 'js',
            }));
            build.onResolve({ filter: /utils\/tokenStorage$/ }, () => ({ path: 'ts', namespace: 'mock-ts' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-ts' }, () => ({
              contents: `
                export const tokenStorage = {
                  getAccessToken: () => 'access-token-123',
                  getRefreshToken: () => 'refresh-token-123',
                  setSession: () => {},
                  clear: () => globalThis.__pt018AuthMock.onClear(),
                };
              `,
              loader: 'js',
            }));
          },
        },
      ],
    });

    const { AuthProvider } = loadBundleModule(authOut);
    renderToStaticMarkup(React.createElement(AuthProvider, null, React.createElement('span', null, 'ok')));
    const ctx = globalThis.__pt018AuthMock.contextValue;
    assert.equal(typeof ctx.logoutAll, 'function');

    // Success path
    await ctx.logoutAll();
    assert.deepEqual(apiCalls, ['/auth/logout-all']);
    assert.equal(clearCount, 1);
    assert.equal(capturedSetUsers.at(-1), null);

    // Network failure path: clears local storage & state without throwing
    shouldFailApi = true;
    await ctx.logoutAll();
    assert.deepEqual(apiCalls, ['/auth/logout-all', '/auth/logout-all']);
    assert.equal(clearCount, 2);
    assert.equal(capturedSetUsers.filter((v) => v === null).length >= 2, true);

    // Now test Navbar render + Sign out all devices action across all 4 roles
    await esbuild.build({
      entryPoints: [path.join(FRONTEND_ROOT, 'src/components/navbar/Navbar.jsx')],
      outfile: navOut,
      bundle: true,
      format: 'cjs',
      jsx: 'automatic',
      platform: 'node',
      external: ['react/jsx-runtime'],
      plugins: [
        {
          name: 'mock-navbar-deps',
          setup(build) {
            build.onResolve({ filter: /^react\/jsx-runtime$/ }, () => ({
              path: require.resolve('react/jsx-runtime'),
              external: true,
            }));
            build.onResolve({ filter: /^react$/ }, () => ({ path: 'react', namespace: 'mock-react' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-react' }, () => ({
              contents: `
                import React from 'react/jsx-runtime';
                export function useState(init) { return [init, () => {}]; }
                export function useRef(init) { return { current: init }; }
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
                export function useNavigate() {
                  return (to, opts) => globalThis.__pt018AuthMock.onNavigate(to, opts);
                }
              `,
              loader: 'js',
            }));
            build.onResolve({ filter: /^lucide-react$/ }, () => ({ path: 'lucide', namespace: 'mock-lucide' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-lucide' }, () => ({
              contents: `
                import React from 'react/jsx-runtime';
                const Icon = (props) => React.jsx('svg', { ...props });
                export const Bell = Icon;
                export const Check = Icon;
                export const CheckCheck = Icon;
                export const LogOut = Icon;
                export const MonitorOff = Icon;
                export const ArrowRight = Icon;
                export const Menu = Icon;
                export const FileText = Icon;
                export const Calendar = Icon;
                export const Award = Icon;
                export const Megaphone = Icon;
              `,
              loader: 'js',
            }));
            build.onResolve({ filter: /hooks\/useAuth$/ }, () => ({ path: 'ua', namespace: 'mock-ua' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-ua' }, () => ({
              contents: `export function useAuth() { return globalThis.__pt018AuthMock.navAuth; }`,
              loader: 'js',
            }));
            build.onResolve({ filter: /NotificationContext$/ }, () => ({ path: 'nc', namespace: 'mock-nc' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-nc' }, () => ({
              contents: `export function useNotifications() { return { unreadCount: 0, recentNotifications: [] }; }`,
              loader: 'js',
            }));
            build.onResolve({ filter: /services\/notificationService$/ }, () => ({ path: 'ns', namespace: 'mock-ns' }));
            build.onLoad({ filter: /.*/, namespace: 'mock-ns' }, () => ({
              contents: `export const notificationService = {};`,
              loader: 'js',
            }));
          },
        },
      ],
    });

    const { Navbar } = loadBundleModule(navOut);
    for (const [role, expectedLoginPath] of [
      ['STUDENT', '/student/login'],
      ['COMPANY', '/company/login'],
      ['BRANCH_ADMIN', '/admin/login'],
      ['SUPER_ADMIN', '/admin/login'],
    ]) {
      let logoutAllCalled = 0;
      navCalls.length = 0;
      globalThis.__pt018AuthMock.navAuth = {
        user: { fullName: 'Test User', role, branch: role === 'BRANCH_ADMIN' ? 'CSE' : null },
        logout: async () => {},
        logoutAll: async () => {
          logoutAllCalled += 1;
          await ctx.logoutAll();
        },
      };

      const navTree = Navbar({ onMenuToggle: () => {} });
      const html = renderToStaticMarkup(navTree);

      // Locate button by aria-label from rendered React element tree
      const findButtonByLabel = (node, label) => {
        if (!node || typeof node !== 'object') return null;
        if (node.props?.['aria-label'] === label) return node;
        const children = node.props?.children;
        if (Array.isArray(children)) {
          for (const child of children) {
            const found = findButtonByLabel(child, label);
            if (found) return found;
          }
        } else if (children && typeof children === 'object') {
          return findButtonByLabel(children, label);
        }
        return null;
      };

      const logoutBtn = findButtonByLabel(navTree, 'Logout');
      assert.ok(logoutBtn, `Expected Logout button for ${role}`);

      if (role === 'COMPANY') {
        assert.match(html, /aria-label="Sign out all devices"/);
        assert.match(html, /Sign out all devices/);

        const signOutAllBtn = findButtonByLabel(navTree, 'Sign out all devices');
        assert.ok(signOutAllBtn, `Expected Sign out all devices button for ${role}`);
        await signOutAllBtn.props.onClick();

        assert.equal(logoutAllCalled, 1);
        assert.deepEqual(navCalls, [{ to: expectedLoginPath, opts: { replace: true } }]);
      } else {
        assert.doesNotMatch(html, /aria-label="Sign out all devices"/);
        assert.doesNotMatch(html, /Sign out all devices/);
        assert.equal(findButtonByLabel(navTree, 'Sign out all devices'), null);
        await logoutBtn.props.onClick();
        assert.equal(logoutAllCalled, 0);
        assert.deepEqual(navCalls, [{ to: expectedLoginPath, opts: { replace: true } }]);
      }
    }
  } finally {
    delete globalThis.__pt018AuthMock;
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});
