const CONTROL_CHAR_REGEX = /[\u0000-\u001F\u007F]/;

/**
 * Validates that a URL is a well-formed HTTP or HTTPS external URL.
 * Returns the trimmed URL string when safe, or null otherwise.
 */
export function getSafeExternalUrl(url) {
  if (typeof url !== 'string') {
    return null;
  }
  const trimmed = url.trim();
  if (!trimmed || CONTROL_CHAR_REGEX.test(trimmed)) {
    return null;
  }
  try {
    const parsed = new URL(trimmed);
    if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
      return null;
    }
    if (!parsed.hostname) {
      return null;
    }
    return trimmed;
  } catch {
    return null;
  }
}

/**
 * Validates that a path is an application-relative route (starts with '/', not '//')
 * and cannot trigger an external or protocol-based open redirect.
 */
export function isSafeInternalPath(path) {
  if (typeof path !== 'string') {
    return false;
  }
  const trimmed = path.trim();
  if (
    !trimmed ||
    !trimmed.startsWith('/') ||
    trimmed.startsWith('//') ||
    trimmed.includes('\\') ||
    CONTROL_CHAR_REGEX.test(trimmed)
  ) {
    return false;
  }
  try {
    const parsed = new URL(trimmed, 'http://localhost');
    return parsed.origin === 'http://localhost' && parsed.pathname.startsWith('/');
  } catch {
    return false;
  }
}
