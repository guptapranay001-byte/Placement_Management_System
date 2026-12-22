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
