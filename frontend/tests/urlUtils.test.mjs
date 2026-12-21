import test from 'node:test';
import assert from 'node:assert/strict';
import { getSafeExternalUrl, isSafeInternalPath } from '../src/utils/urlUtils.js';

test('PT-001/PT-020: getSafeExternalUrl accepts valid HTTP/HTTPS URLs and trims whitespace', () => {
  assert.equal(getSafeExternalUrl('https://example.com'), 'https://example.com');
  assert.equal(
    getSafeExternalUrl('  https://meet.google.com/abc-defg-hij?authuser=0  '),
    'https://meet.google.com/abc-defg-hij?authuser=0'
  );
  assert.equal(getSafeExternalUrl('http://localhost:8080/meeting'), 'http://localhost:8080/meeting');
});

test('PT-001/PT-020: getSafeExternalUrl rejects javascript:, data:, file:, httpfoo:, and malformed URLs', () => {
  assert.equal(getSafeExternalUrl('javascript:alert(1)'), null);
  assert.equal(getSafeExternalUrl('  JaVaScRiPt:alert(document.cookie) '), null);
  assert.equal(getSafeExternalUrl('data:text/html,<script>alert(1)</script>'), null);
  assert.equal(getSafeExternalUrl('file:///etc/passwd'), null);
  assert.equal(getSafeExternalUrl('httpfoo://malicious.example'), null);
  assert.equal(getSafeExternalUrl('http://'), null);
  assert.equal(getSafeExternalUrl('not a url'), null);
  assert.equal(getSafeExternalUrl(''), null);
  assert.equal(getSafeExternalUrl('   '), null);
  assert.equal(getSafeExternalUrl(null), null);
  assert.equal(getSafeExternalUrl(undefined), null);
  assert.equal(getSafeExternalUrl('https://example.com/\npath'), null);
});

test('PT-001/PT-020: isSafeInternalPath accepts app-relative paths and prevents open redirects', () => {
  assert.equal(isSafeInternalPath('/student/drives/42'), true);
  assert.equal(isSafeInternalPath('  /admin/notifications?tab=unread#top '), true);

  assert.equal(isSafeInternalPath('//evil.com'), false);
  assert.equal(isSafeInternalPath('/\\evil.com'), false);
  assert.equal(isSafeInternalPath('https://evil.com/phish'), false);
  assert.equal(isSafeInternalPath('http://evil.com'), false);
  assert.equal(isSafeInternalPath('javascript:alert(1)'), false);
  assert.equal(isSafeInternalPath('data:text/html,hi'), false);
  assert.equal(isSafeInternalPath('student/drives'), false);
  assert.equal(isSafeInternalPath(''), false);
  assert.equal(isSafeInternalPath(null), false);
});
