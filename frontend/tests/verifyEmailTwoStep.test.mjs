import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import os from 'node:os';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
import * as esbuild from 'esbuild';
import React from 'react';
import { renderToStaticMarkup } from 'react-dom/server';
import {
  DEFAULT_RESEND_COOLDOWN_SECONDS,
  GENERIC_OTP_SENT_MESSAGE,
  extractRemainingAttempts,
  parseCooldownSeconds,
  resolveInitialVerificationStep,
  sanitizeOtpInput,
  validateOtpCode,
} from '../src/features/auth/otpValidationUtils.js';

const require = createRequire(import.meta.url);
const __filename = fileURLToPath(import.meta.url);
const __dirname = path.dirname(__filename);
const FRONTEND_ROOT = path.resolve(__dirname, '..');

function loadBundleModule(outfile) {
  delete require.cache[require.resolve(outfile)];
  return require(outfile);
}

async function buildVerifyEmailWithMocks({
  locationState = null,
  queryEmail = '',
  resendOtpImpl,
  verifyEmailImpl,
  onNavigate,
} = {}) {
  const tmpDir = fs.mkdtempSync(path.join(FRONTEND_ROOT, '.tmp-verify-email-'));
  const outfile = path.join(tmpDir, 'VerifyEmailPage.cjs');

  globalThis.__verifyEmailTestMocks = {
    location: { state: locationState },
    searchParams: new URLSearchParams(queryEmail ? `email=${encodeURIComponent(queryEmail)}` : ''),
    navigate: onNavigate || (() => {}),
    resendOtp: resendOtpImpl || (async () => ({ sent: true, cooldownSeconds: 60, expiresAt: null })),
    verifyEmail: verifyEmailImpl || (async ({ email }) => ({ email, emailVerified: true })),
  };

  await esbuild.build({
    entryPoints: [path.join(FRONTEND_ROOT, 'src/pages/auth/VerifyEmailPage.jsx')],
    outfile,
    bundle: true,
    format: 'cjs',
    platform: 'node',
    jsx: 'automatic',
    external: ['react', 'react-dom', 'react/jsx-runtime'],
    plugins: [
      {
        name: 'mock-verify-email-deps',
        setup(build) {
          build.onResolve({ filter: /^react-router-dom$/ }, () => ({
            path: 'react-router-dom',
            namespace: 'mock-rrd',
          }));
          build.onLoad({ filter: /.*/, namespace: 'mock-rrd' }, () => ({
            resolveDir: FRONTEND_ROOT,
            contents: `
              const React = require('react');
              module.exports = {
                Link: ({ to, children, ...props }) => React.createElement('a', { href: to, ...props }, children),
                useLocation: () => globalThis.__verifyEmailTestMocks.location,
                useNavigate: () => globalThis.__verifyEmailTestMocks.navigate,
                useSearchParams: () => [globalThis.__verifyEmailTestMocks.searchParams],
              };
            `,
            loader: 'js',
          }));

          build.onResolve({ filter: /services\/authService$/ }, () => ({
            path: 'authService',
            namespace: 'mock-auth-service',
          }));
          build.onLoad({ filter: /.*/, namespace: 'mock-auth-service' }, () => ({
            contents: `
              module.exports = {
                authService: {
                  resendOtp: (payload) => globalThis.__verifyEmailTestMocks.resendOtp(payload),
                  verifyEmail: (payload) => globalThis.__verifyEmailTestMocks.verifyEmail(payload),
                },
              };
            `,
            loader: 'js',
          }));
        },
      },
    ],
  });

  const mod = loadBundleModule(outfile);
  return {
    VerifyEmailPage: mod.default,
    cleanup: () => {
      delete globalThis.__verifyEmailTestMocks;
      fs.rmSync(tmpDir, { recursive: true, force: true });
    },
  };
}

/**
 * Minimal synchronous React hook harness so we can invoke VerifyEmailPage's
 * event handlers and inspect state transitions without jsdom.
 */
async function buildInteractiveVerifyEmail({
  locationState = null,
  queryEmail = '',
  resendOtpImpl,
  verifyEmailImpl,
  onNavigate,
} = {}) {
  const tmpDir = fs.mkdtempSync(path.join(FRONTEND_ROOT, '.tmp-verify-interactive-'));
  const outfile = path.join(tmpDir, 'VerifyEmailInteractive.cjs');

  const states = [];
  let hookIdx = 0;

  globalThis.__interactiveMocks = {
    location: { state: locationState },
    searchParams: new URLSearchParams(queryEmail ? `email=${encodeURIComponent(queryEmail)}` : ''),
    navigate: onNavigate || (() => {}),
    resendOtp: resendOtpImpl || (async () => ({ sent: true, cooldownSeconds: 60, expiresAt: null })),
    verifyEmail: verifyEmailImpl || (async ({ email }) => ({ email, emailVerified: true })),
    useState(initial) {
      const idx = hookIdx++;
      if (!(idx in states)) {
        states[idx] = typeof initial === 'function' ? initial() : initial;
      }
      const setter = (next) => {
        states[idx] = typeof next === 'function' ? next(states[idx]) : next;
      };
      return [states[idx], setter];
    },
    useEffect() {},
  };

  await esbuild.build({
    entryPoints: [path.join(FRONTEND_ROOT, 'src/pages/auth/VerifyEmailPage.jsx')],
    outfile,
    bundle: true,
    format: 'cjs',
    platform: 'node',
    jsx: 'automatic',
    external: ['react', 'react-dom', 'react/jsx-runtime'],
    plugins: [
      {
        name: 'mock-interactive-deps',
        setup(build) {
          build.onResolve({ filter: /^react$/ }, () => ({
            path: 'react',
            namespace: 'mock-react',
          }));
          build.onLoad({ filter: /.*/, namespace: 'mock-react' }, () => ({
            resolveDir: FRONTEND_ROOT,
            contents: `
              const RealReact = ${JSON.stringify(path.join(FRONTEND_ROOT, 'node_modules/react/index.js'))};
              const real = require(RealReact);
              module.exports = {
                ...real,
                default: real,
                useState: (init) => globalThis.__interactiveMocks.useState(init),
                useEffect: (fn, deps) => globalThis.__interactiveMocks.useEffect(fn, deps),
              };
            `,
            loader: 'js',
          }));

          build.onResolve({ filter: /^react-router-dom$/ }, () => ({
            path: 'react-router-dom',
            namespace: 'mock-rrd',
          }));
          build.onLoad({ filter: /.*/, namespace: 'mock-rrd' }, () => ({
            resolveDir: FRONTEND_ROOT,
            contents: `
              const React = require('react');
              module.exports = {
                Link: ({ to, children, ...props }) => React.createElement('a', { href: to, ...props }, children),
                useLocation: () => globalThis.__interactiveMocks.location,
                useNavigate: () => globalThis.__interactiveMocks.navigate,
                useSearchParams: () => [globalThis.__interactiveMocks.searchParams],
              };
            `,
            loader: 'js',
          }));

          build.onResolve({ filter: /services\/authService$/ }, () => ({
            path: 'authService',
            namespace: 'mock-auth-service',
          }));
          build.onLoad({ filter: /.*/, namespace: 'mock-auth-service' }, () => ({
            contents: `
              module.exports = {
                authService: {
                  resendOtp: (payload) => globalThis.__interactiveMocks.resendOtp(payload),
                  verifyEmail: (payload) => globalThis.__interactiveMocks.verifyEmail(payload),
                },
              };
            `,
            loader: 'js',
          }));
        },
      },
    ],
  });

  const mod = loadBundleModule(outfile);
  const VerifyEmailPage = mod.default;

  function renderTree() {
    hookIdx = 0;
    return VerifyEmailPage();
  }

  function findElements(node, predicate, acc = []) {
    if (!node || typeof node !== 'object') return acc;
    if (Array.isArray(node)) {
      node.forEach((child) => findElements(child, predicate, acc));
      return acc;
    }
    if (predicate(node)) acc.push(node);
    if (node.props?.children) findElements(node.props.children, predicate, acc);
    return acc;
  }

  function extractText(node) {
    if (node === null || node === undefined || typeof node === 'boolean') return '';
    if (typeof node === 'string' || typeof node === 'number') return String(node);
    if (Array.isArray(node)) return node.map(extractText).join('');
    if (typeof node === 'object' && node.props?.children !== undefined) {
      return extractText(node.props.children);
    }
    return '';
  }

  return {
    renderTree,
    findElements,
    extractText,
    cleanup: () => {
      delete globalThis.__interactiveMocks;
      fs.rmSync(tmpDir, { recursive: true, force: true });
    },
  };
}

test('resolveInitialVerificationStep starts at Step 1 for direct and smtpPending navigation and Step 2 for registration success', () => {
  assert.equal(resolveInitialVerificationStep(null), 1);
  assert.equal(resolveInitialVerificationStep({}), 1);
  assert.equal(resolveInitialVerificationStep({ email: 'a.cse27@jecrc.ac.in' }), 1);
  assert.equal(
    resolveInitialVerificationStep({
      email: 'a.cse27@jecrc.ac.in',
      smtpPending: true,
      notice: 'SMTP pending',
    }),
    1
  );
  assert.equal(
    resolveInitialVerificationStep({
      email: 'a.cse27@jecrc.ac.in',
      notice: 'Account created! Check your institutional inbox.',
    }),
    2
  );
});

test('1 & 6: Direct navigation and smtpPending registration render Step 1 without OTP fields', async () => {
  const direct = await buildVerifyEmailWithMocks({ queryEmail: 'pranay.cse27@jecrc.ac.in' });
  try {
    const html = renderToStaticMarkup(React.createElement(direct.VerifyEmailPage));
    assert.match(html, /Send Verification Code/);
    assert.match(html, /id="verify-student-email"/);
    assert.doesNotMatch(html, /id="verify-student-otp"/);
    assert.doesNotMatch(html, />Verify Email</);
  } finally {
    direct.cleanup();
  }

  const smtpPending = await buildVerifyEmailWithMocks({
    locationState: {
      email: 'pranay.cse27@jecrc.ac.in',
      smtpPending: true,
      notice: 'Your student account is pending verification. Use Resend OTP below to send a fresh code.',
    },
  });
  try {
    const html = renderToStaticMarkup(React.createElement(smtpPending.VerifyEmailPage));
    assert.match(html, /Send Verification Code/);
    assert.doesNotMatch(html, /id="verify-student-otp"/);
  } finally {
    smtpPending.cleanup();
  }
});

test('5: Registration success opens Step 2 with OTP input, Verify Email, Resend Code countdown, and Change Email', async () => {
  const regSuccess = await buildVerifyEmailWithMocks({
    locationState: {
      email: 'pranay.cse27@jecrc.ac.in',
      institution: 'JECRC_FOUNDATION',
      branch: 'CSE',
      notice: 'Account created! Check your institutional inbox for the 6-digit OTP code to verify your email.',
    },
  });
  try {
    const html = renderToStaticMarkup(React.createElement(regSuccess.VerifyEmailPage));
    assert.match(html, /id="verify-student-otp"/);
    assert.match(html, />Verify Email</);
    assert.match(html, />Change Email</);
    assert.match(html, />Resend Code</);
    assert.match(html, /Resend available in 1:00/);
    assert.doesNotMatch(html, /Send Verification Code/);
  } finally {
    regSuccess.cleanup();
  }
});

test('2, 4, 9 & 10: Successful resend transitions to Step 2 with generic message, enforces cooldown, and Change Email returns to Step 1', async () => {
  let resendCalls = 0;
  const app = await buildInteractiveVerifyEmail({
    queryEmail: 'unknown.cse27@jecrc.ac.in',
    resendOtpImpl: async () => {
      resendCalls += 1;
      // Intentionally return expiresAt: null (as backend does for non-existent/verified accounts)
      return { sent: true, expiresAt: null, cooldownSeconds: DEFAULT_RESEND_COOLDOWN_SECONDS };
    },
  });

  try {
    let tree = app.renderTree();
    let forms = app.findElements(tree, (n) => n.type === 'form');
    assert.equal(forms.length, 1);

    // Step 1 submit -> transitions to Step 2
    await forms[0].props.onSubmit({ preventDefault() {} });
    assert.equal(resendCalls, 1);

    tree = app.renderTree();
    const textAfterSend = app.extractText(tree);
    assert.ok(textAfterSend.includes(GENERIC_OTP_SENT_MESSAGE));
    assert.ok(textAfterSend.includes('Resend available in 1:00'));
    assert.equal(app.findElements(tree, (n) => n.props?.id === 'verify-student-otp').length, 1);

    // Cooldown prevents premature resend
    const resendBtn = app
      .findElements(tree, (n) => n.type === 'button')
      .find((b) => app.extractText(b).includes('Resend Code'));
    assert.equal(resendBtn.props.disabled, true);
    await resendBtn.props.onClick();
    assert.equal(resendCalls, 1);

    // Change Email returns to Step 1
    const changeBtn = app
      .findElements(tree, (n) => n.type === 'button')
      .find((b) => app.extractText(b).includes('Change Email'));
    changeBtn.props.onClick();

    tree = app.renderTree();
    assert.equal(app.findElements(tree, (n) => n.props?.id === 'verify-student-otp').length, 0);
    assert.equal(app.findElements(tree, (n) => n.props?.id === 'verify-student-email').length, 1);
  } finally {
    app.cleanup();
  }
});

test('3: SMTP failure (HTTP 503) keeps user on Step 1 and displays delivery failure message', async () => {
  const app = await buildInteractiveVerifyEmail({
    queryEmail: 'pranay.cse27@jecrc.ac.in',
    resendOtpImpl: async () => {
      const err = new Error('Service Unavailable');
      err.response = {
        status: 503,
        data: { message: 'Unable to deliver verification email right now. Please try again shortly.' },
      };
      throw err;
    },
  });

  try {
    let tree = app.renderTree();
    const form = app.findElements(tree, (n) => n.type === 'form')[0];
    await form.props.onSubmit({ preventDefault() {} });

    tree = app.renderTree();
    const text = app.extractText(tree);
    assert.ok(text.includes('Unable to deliver verification email right now'));
    assert.equal(app.findElements(tree, (n) => n.props?.id === 'verify-student-otp').length, 0);
    assert.equal(app.findElements(tree, (n) => n.props?.id === 'verify-student-email').length, 1);
  } finally {
    app.cleanup();
  }
});

test('7 & 8: Incorrect OTP displays remaining attempts error and valid OTP redirects to /student/login', async () => {
  const navigations = [];
  let shouldSucceed = false;

  const app = await buildInteractiveVerifyEmail({
    locationState: {
      email: 'pranay.cse27@jecrc.ac.in',
      notice: 'Account created!',
    },
    verifyEmailImpl: async ({ email, otp }) => {
      if (!shouldSucceed) {
        const err = new Error('Bad Request');
        err.response = {
          status: 400,
          data: { message: 'Invalid verification OTP. 4 attempt(s) remaining.' },
        };
        throw err;
      }
      return { email, otp, emailVerified: true };
    },
    onNavigate: (to, opts) => navigations.push({ to, opts }),
  });

  try {
    let tree = app.renderTree();
    let otpInput = app.findElements(tree, (n) => n.props?.id === 'verify-student-otp')[0];
    otpInput.props.onChange({ target: { value: '123456' } });

    tree = app.renderTree();
    let form = app.findElements(tree, (n) => n.type === 'form')[0];
    await form.props.onSubmit({ preventDefault() {} });

    tree = app.renderTree();
    const errText = app.extractText(tree);
    assert.ok(errText.includes('Invalid verification OTP. 4 attempt(s) remaining.'));
    assert.ok(errText.includes('Remaining attempts for this code: 4'));
    assert.equal(navigations.length, 0);

    // Valid OTP redirects to /student/login
    shouldSucceed = true;
    await form.props.onSubmit({ preventDefault() {} });
    assert.equal(navigations.length, 1);
    assert.equal(navigations[0].to, '/student/login');
    assert.equal(navigations[0].opts.replace, true);
    assert.equal(navigations[0].opts.state.verificationSuccess, true);
  } finally {
    app.cleanup();
  }
});

test('OTP helpers sanitize input, validate digits, parse cooldown/attempts, and VerifyEmailPage avoids storage', () => {
  assert.equal(sanitizeOtpInput('12a-34b5678'), '123456');
  assert.equal(validateOtpCode('123456'), '');
  assert.notEqual(validateOtpCode('12345'), '');
  assert.equal(parseCooldownSeconds('Please wait 42 seconds before requesting a new verification OTP.'), 42);
  assert.equal(extractRemainingAttempts('Invalid OTP. 3 attempt(s) remaining.'), 3);

  const source = fs.readFileSync(
    path.join(FRONTEND_ROOT, 'src/pages/auth/VerifyEmailPage.jsx'),
    'utf8'
  );
  assert.doesNotMatch(source, /localStorage|sessionStorage/);
  assert.doesNotMatch(source, /expiresAt/);
});
