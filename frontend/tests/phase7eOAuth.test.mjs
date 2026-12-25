import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
import * as esbuild from 'esbuild';
import { parseOAuthFragment, resolveOAuthErrorMessage } from '../src/features/auth/oauthUtils.js';

const require = createRequire(import.meta.url);
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const FRONTEND_ROOT = path.resolve(__dirname, '..');

function loadBundleModule(outfile) {
  delete require.cache[require.resolve(outfile)];
  return require(outfile);
}

test('Phase 7E: parseOAuthFragment and resolveOAuthErrorMessage handle codes and errors safely', () => {
  assert.deepEqual(parseOAuthFragment('#code=handoff-xyz-123'), {
    code: 'handoff-xyz-123',
    error: '',
    message: '',
  });
  assert.deepEqual(parseOAuthFragment('#error=google_auth_cancelled'), {
    code: '',
    error: 'google_auth_cancelled',
    message: '',
  });
  assert.equal(
    resolveOAuthErrorMessage('google_auth_cancelled'),
    'Google sign-in was cancelled before completion.'
  );
  assert.equal(
    resolveOAuthErrorMessage('unknown_code', 'Custom backend error'),
    'Custom backend error'
  );
});

test('Phase 7E: authService exposes exchangeOAuthCode, getGoogleOAuthAuthorizeUrl, and checkGoogleOAuthEnabled', async () => {
  const tmpDir = fs.mkdtempSync(path.join(os.tmpdir(), 'phase7e-auth-svc-'));
  const outfile = path.join(tmpDir, 'authService.cjs');
  const origFetch = globalThis.fetch;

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
                export const API_BASE_URL = 'http://localhost:8080/api/v1';
                export const calls = [];
                const api = {
                  post: async (url, body) => {
                    calls.push({ method: 'POST', url, body });
                    return { data: { data: { accessToken: 'jwt', user: { role: 'STUDENT' } } } };
                  },
                  get: async (url) => ({ data: { data: null } }),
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
    assert.equal(
      authService.getGoogleOAuthAuthorizeUrl('STUDENT'),
      'http://localhost:8080/api/v1/auth/oauth2/google/authorize?portal=STUDENT'
    );

    const res = await authService.exchangeOAuthCode('code-123');
    assert.equal(res.accessToken, 'jwt');

    globalThis.fetch = async () => ({ type: 'opaqueredirect', status: 0 });
    assert.equal(await authService.checkGoogleOAuthEnabled('STUDENT'), true);

    globalThis.fetch = async () => ({ type: 'basic', status: 403 });
    assert.equal(await authService.checkGoogleOAuthEnabled('STUDENT'), false);

    globalThis.fetch = async () => {
      throw new Error('Network down');
    };
    assert.equal(await authService.checkGoogleOAuthEnabled('STUDENT'), false);
  } finally {
    globalThis.fetch = origFetch;
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});

test('Phase 7E: api.js excludes /auth/oauth2/ endpoints from JWT refresh retries', () => {
  const apiSource = fs.readFileSync(path.join(FRONTEND_ROOT, 'src/services/api.js'), 'utf8');
  assert.ok(apiSource.includes("url.includes('/auth/oauth2/')"));
  assert.ok(apiSource.includes("!url.includes('/auth/logout-all')"));
});

test('Phase 7E: OAuthCallbackPage clears fragment immediately, guards StrictMode double exchange, and routes by role', () => {
  const callbackSource = fs.readFileSync(
    path.join(FRONTEND_ROOT, 'src/pages/auth/OAuthCallbackPage.jsx'),
    'utf8'
  );
  const routesSource = fs.readFileSync(
    path.join(FRONTEND_ROOT, 'src/routes/AppRoutes.jsx'),
    'utf8'
  );
  const authContextSource = fs.readFileSync(
    path.join(FRONTEND_ROOT, 'src/context/AuthContext.jsx'),
    'utf8'
  );

  assert.ok(callbackSource.includes('handledRef.current'));
  assert.ok(callbackSource.includes('window.history.replaceState'));
  assert.ok(callbackSource.includes('authService'));
  assert.ok(callbackSource.includes('exchangeOAuthCode(code)'));
  assert.ok(callbackSource.includes('completeOAuthSession(authData)'));
  assert.ok(callbackSource.includes('getHomeRouteForRole(authData.user.role)'));
  assert.ok(callbackSource.includes('Return to Sign In'));
  assert.ok(!callbackSource.includes('googleAccessToken'));
  assert.ok(!callbackSource.includes('idToken'));

  assert.ok(routesSource.includes('/auth/oauth2/callback'));
  assert.ok(authContextSource.includes('completeOAuthSession'));
});

test('Phase 7E: PortalLoginPage and PortalRegisterPage restrict Google OAuth to enabled backend + STUDENT rules', () => {
  const loginSource = fs.readFileSync(
    path.join(FRONTEND_ROOT, 'src/features/auth/PortalLoginPage.jsx'),
    'utf8'
  );
  const registerSource = fs.readFileSync(
    path.join(FRONTEND_ROOT, 'src/features/auth/PortalRegisterPage.jsx'),
    'utf8'
  );

  assert.ok(loginSource.includes('authService.checkGoogleOAuthEnabled(portalKey)'));
  assert.ok(loginSource.includes('authService.getGoogleOAuthAuthorizeUrl(portalKey)'));
  assert.ok(loginSource.includes('meta.showGooglePlaceholder && googleOAuthEnabled'));
  assert.ok(loginSource.includes('Redirecting to Google...'));
  assert.ok(!loginSource.includes('clientSecret'));

  assert.ok(registerSource.includes("authService.checkGoogleOAuthEnabled('STUDENT')"));
  assert.ok(registerSource.includes('isStudent && googleOAuthEnabled'));
  assert.ok(registerSource.includes("getGoogleOAuthAuthorizeUrl('STUDENT')"));
  assert.ok(!registerSource.includes('clientSecret'));
});

async function runOAuthCallbackLifecycle({
  hash = '#code=handoff-strict-123',
  exchangeImpl,
} = {}) {
  const tmpDir = fs.mkdtempSync(path.join(FRONTEND_ROOT, '.tmp-oauth-cb-'));
  const outfile = path.join(tmpDir, 'OAuthCallbackPage.cjs');

  const refs = [];
  const states = [];
  const effects = [];
  let refIdx = 0;
  let stateIdx = 0;
  let effectIdx = 0;

  const replaceStateCalls = [];
  const navigations = [];
  const completedSessions = [];
  const origWindow = globalThis.window;

  globalThis.window = {
    location: {
      hash,
      pathname: '/auth/oauth2/callback',
      search: '',
    },
    history: {
      replaceState: (stateObj, title, url) => {
        replaceStateCalls.push({ stateObj, title, url });
        globalThis.window.location.hash = '';
      },
    },
  };

  globalThis.__oauthCbTest = {
    exchangeOAuthCode: exchangeImpl,
    completeOAuthSession: (authData) => completedSessions.push(authData),
    navigate: (to, opts) => navigations.push({ to, opts }),
    useRef(initial) {
      const idx = refIdx++;
      if (!(idx in refs)) refs[idx] = { current: initial };
      return refs[idx];
    },
    useState(initial) {
      const idx = stateIdx++;
      if (!(idx in states)) states[idx] = typeof initial === 'function' ? initial() : initial;
      const setter = (next) => {
        states[idx] = typeof next === 'function' ? next(states[idx]) : next;
      };
      return [states[idx], setter];
    },
    useEffect(fn) {
      const idx = effectIdx++;
      effects[idx] = fn;
    },
  };

  await esbuild.build({
    entryPoints: [path.join(FRONTEND_ROOT, 'src/pages/auth/OAuthCallbackPage.jsx')],
    outfile,
    bundle: true,
    format: 'cjs',
    platform: 'node',
    jsx: 'automatic',
    external: ['react/jsx-runtime'],
    plugins: [
      {
        name: 'mock-oauth-cb-deps',
        setup(build) {
          build.onResolve({ filter: /^react$/ }, () => ({ path: 'react', namespace: 'mock-react' }));
          build.onLoad({ filter: /.*/, namespace: 'mock-react' }, () => ({
            resolveDir: FRONTEND_ROOT,
            contents: `
              const real = require(${JSON.stringify(path.join(FRONTEND_ROOT, 'node_modules/react/index.js'))});
              module.exports = {
                ...real,
                default: real,
                useRef: (init) => globalThis.__oauthCbTest.useRef(init),
                useState: (init) => globalThis.__oauthCbTest.useState(init),
                useEffect: (fn) => globalThis.__oauthCbTest.useEffect(fn),
              };
            `,
            loader: 'js',
          }));
          build.onResolve({ filter: /^react-router-dom$/ }, () => ({ path: 'rrd', namespace: 'mock-rrd' }));
          build.onLoad({ filter: /.*/, namespace: 'mock-rrd' }, () => ({
            resolveDir: FRONTEND_ROOT,
            contents: `
              const React = require('react');
              module.exports = {
                Link: ({ to, children, ...props }) => React.createElement('a', { href: to, ...props }, children),
                useNavigate: () => globalThis.__oauthCbTest.navigate,
              };
            `,
            loader: 'js',
          }));
          build.onResolve({ filter: /hooks\/useAuth$/ }, () => ({ path: 'useAuth', namespace: 'mock-use-auth' }));
          build.onLoad({ filter: /.*/, namespace: 'mock-use-auth' }, () => ({
            contents: `
              module.exports = {
                useAuth: () => ({
                  completeOAuthSession: globalThis.__oauthCbTest.completeOAuthSession,
                }),
              };
            `,
            loader: 'js',
          }));
          build.onResolve({ filter: /services\/authService$/ }, () => ({ path: 'authSvc', namespace: 'mock-auth-svc' }));
          build.onLoad({ filter: /.*/, namespace: 'mock-auth-svc' }, () => ({
            contents: `
              module.exports = {
                authService: {
                  exchangeOAuthCode: (code) => globalThis.__oauthCbTest.exchangeOAuthCode(code),
                },
              };
            `,
            loader: 'js',
          }));
        },
      },
    ],
  });

  const OAuthCallbackPage = loadBundleModule(outfile).default;
  const renderOnce = () => {
    refIdx = 0;
    stateIdx = 0;
    effectIdx = 0;
    return OAuthCallbackPage();
  };

  return {
    renderOnce,
    runEffect: () => effects[0](),
    getErrorState: () => states[0],
    replaceStateCalls,
    navigations,
    completedSessions,
    cleanup: () => {
      globalThis.window = origWindow;
      delete globalThis.__oauthCbTest;
      fs.rmSync(tmpDir, { recursive: true, force: true });
    },
  };
}

test('Phase 7E StrictMode: single exchange completes session and navigates after setup -> cleanup -> setup', async () => {
  let exchangeCalls = 0;
  let resolveExchange;
  const deferred = new Promise((resolve) => {
    resolveExchange = resolve;
  });

  const harness = await runOAuthCallbackLifecycle({
    hash: '#code=handoff-strict-123',
    exchangeImpl: (code) => {
      exchangeCalls += 1;
      assert.equal(code, 'handoff-strict-123');
      return deferred;
    },
  });

  try {
    // 1. First StrictMode mount + effect setup
    harness.renderOnce();
    const cleanup1 = harness.runEffect();
    assert.equal(exchangeCalls, 1);
    assert.equal(harness.replaceStateCalls.length, 1);
    assert.equal(harness.replaceStateCalls[0].url, '/auth/oauth2/callback');

    // 2. StrictMode simulated cleanup before promise settles
    cleanup1();

    // 3. StrictMode remount + second effect setup re-attaches to same in-flight promise
    harness.renderOnce();
    const cleanup2 = harness.runEffect();
    assert.equal(exchangeCalls, 1);

    // 4. In-flight promise resolves -> completes session and navigates
    const authData = {
      accessToken: 'jwt-access',
      refreshToken: 'jwt-refresh',
      user: { role: 'STUDENT', email: 'student@jecrc.ac.in' },
    };
    resolveExchange(authData);
    await new Promise((r) => setTimeout(r, 0));

    assert.equal(harness.completedSessions.length, 1);
    assert.deepEqual(harness.completedSessions[0], authData);
    assert.equal(harness.navigations.length, 1);
    assert.equal(harness.navigations[0].to, '/student/dashboard');
    assert.equal(harness.navigations[0].opts.replace, true);
    assert.equal(harness.getErrorState(), '');
    cleanup2();
  } finally {
    harness.cleanup();
  }
});

test('Phase 7E StrictMode: failed exchange displays error instead of infinite spinner', async () => {
  let rejectExchange;
  const deferred = new Promise((_, reject) => {
    rejectExchange = reject;
  });

  const harness = await runOAuthCallbackLifecycle({
    hash: '#code=handoff-expired-456',
    exchangeImpl: () => deferred,
  });

  try {
    harness.renderOnce();
    const cleanup1 = harness.runEffect();
    cleanup1();
    harness.renderOnce();
    const cleanup2 = harness.runEffect();

    const err = new Error('Unauthorized');
    err.response = { status: 401, data: { message: 'OAuth handoff code has expired' } };
    rejectExchange(err);
    await new Promise((r) => setTimeout(r, 0));

    assert.equal(harness.completedSessions.length, 0);
    assert.equal(harness.navigations.length, 0);
    assert.equal(harness.getErrorState(), 'OAuth handoff code has expired');
    cleanup2();
  } finally {
    harness.cleanup();
  }
});

test('Phase 7E StrictMode: actual component unmount ignores late settlement without state updates', async () => {
  let resolveExchange;
  const deferred = new Promise((resolve) => {
    resolveExchange = resolve;
  });

  const harness = await runOAuthCallbackLifecycle({
    hash: '#code=handoff-unmount-789',
    exchangeImpl: () => deferred,
  });

  try {
    harness.renderOnce();
    const cleanup1 = harness.runEffect();
    cleanup1();
    harness.renderOnce();
    const cleanup2 = harness.runEffect();

    // Real unmount before promise resolves
    cleanup2();
    resolveExchange({
      accessToken: 'jwt-access',
      refreshToken: 'jwt-refresh',
      user: { role: 'STUDENT' },
    });
    await new Promise((r) => setTimeout(r, 0));

    assert.equal(harness.completedSessions.length, 0);
    assert.equal(harness.navigations.length, 0);
    assert.equal(harness.getErrorState(), '');
  } finally {
    harness.cleanup();
  }
});

test('PROD-02: api.js normalizes VITE_API_BASE_URL for production HTTPS domains without trailing slash', async () => {
  const tmpDir = fs.mkdtempSync(path.join(FRONTEND_ROOT, '.tmp-prod02-api-'));
  const outfile = path.join(tmpDir, 'apiProd.cjs');
  try {
    await esbuild.build({
      entryPoints: [path.join(FRONTEND_ROOT, 'src/services/api.js')],
      outfile,
      bundle: true,
      format: 'cjs',
      platform: 'node',
      define: {
        'import.meta.env.VITE_API_BASE_URL': '"https://api.placetrack.example.com/api/v1/"',
      },
    });
    const apiMod = loadBundleModule(outfile);
    assert.equal(apiMod.API_BASE_URL, 'https://api.placetrack.example.com/api/v1');
  } finally {
    fs.rmSync(tmpDir, { recursive: true, force: true });
  }
});
