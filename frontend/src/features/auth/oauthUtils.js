const OAUTH_ERROR_MESSAGES = {
  google_auth_cancelled: 'Google sign-in was cancelled before completion.',
  invalid_oauth_state: 'Your Google sign-in session expired or was invalid. Please try again.',
  portal_or_account_forbidden:
    'This Google account is not permitted to sign in on this portal or requires prior verification.',
  account_link_conflict:
    'This email is already linked to a different Google account. Please sign in with your password or original Google account.',
  institutional_or_token_rejected:
    'Only verified JECRC institutional student email addresses can register or sign in with Google.',
  oauth_callback_failed: 'Google authentication failed. Please try again.',
};

/**
 * Parses OAuth handoff code or error parameters from a URL hash fragment.
 */
export function parseOAuthFragment(hashString = '') {
  const cleaned = typeof hashString === 'string' ? hashString.replace(/^#/, '') : '';
  if (!cleaned) {
    return { code: '', error: '', message: '' };
  }
  const params = new URLSearchParams(cleaned);
  return {
    code: (params.get('code') || '').trim(),
    error: (params.get('error') || '').trim(),
    message: (params.get('message') || '').trim(),
  };
}

/**
 * Resolves a safe, user-friendly message for an OAuth callback error code.
 */
export function resolveOAuthErrorMessage(errorCode, rawMessage = '') {
  if (rawMessage && rawMessage.length <= 240) {
    return rawMessage;
  }
  return OAUTH_ERROR_MESSAGES[errorCode] || OAUTH_ERROR_MESSAGES.oauth_callback_failed;
}
