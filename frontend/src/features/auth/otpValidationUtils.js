export const OTP_LENGTH = 6;
export const DEFAULT_RESEND_COOLDOWN_SECONDS = 60;
export const GENERIC_OTP_SENT_MESSAGE =
  'If an unverified student account exists for this email, a verification code has been sent. It expires in 5 minutes.';

export function resolveInitialVerificationStep(locationState) {
  if (locationState?.email && !locationState?.smtpPending && locationState?.notice) {
    return 2;
  }
  return 1;
}

export function sanitizeOtpInput(rawValue) {
  return String(rawValue || '')
    .replace(/\D/g, '')
    .slice(0, OTP_LENGTH);
}

export function validateOtpCode(rawOtp) {
  const cleaned = String(rawOtp || '').trim();
  if (!cleaned) {
    return 'Please enter the 6-digit verification code sent to your email.';
  }
  if (!/^\d{6}$/.test(cleaned)) {
    return 'Verification code must contain exactly 6 numeric digits.';
  }
  return '';
}

export function formatCountdown(totalSeconds) {
  const safe = Math.max(0, Math.floor(Number(totalSeconds) || 0));
  const mins = Math.floor(safe / 60);
  const secs = safe % 60;
  return `${mins}:${String(secs).padStart(2, '0')}`;
}

export function extractRemainingAttempts(message) {
  if (!message || typeof message !== 'string') return null;
  const match = message.match(/(\d+)\s+attempt\(s\)\s+remaining/i);
  if (!match) return null;
  const count = Number.parseInt(match[1], 10);
  return Number.isNaN(count) ? null : count;
}

export function parseCooldownSeconds(message) {
  if (!message || typeof message !== 'string') return null;
  const match = message.match(/wait\s+(\d+)\s+seconds?/i);
  if (!match) return null;
  const secs = Number.parseInt(match[1], 10);
  return Number.isNaN(secs) ? null : secs;
}
