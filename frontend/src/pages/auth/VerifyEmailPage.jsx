import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowLeft,
  CheckCircle2,
  Clock,
  GraduationCap,
  MailCheck,
  RefreshCw,
} from 'lucide-react';
import { authService } from '../../services/authService';
import { parseApiError } from '../../utils/apiError';
import {
  evaluateStudentInstitutionalEmail,
  getInstitutionDisplayName,
} from '../../features/auth/institutionalEmailUtils';
import {
  DEFAULT_RESEND_COOLDOWN_SECONDS,
  GENERIC_OTP_SENT_MESSAGE,
  extractRemainingAttempts,
  formatCountdown,
  parseCooldownSeconds,
  resolveInitialVerificationStep,
  sanitizeOtpInput,
  validateOtpCode,
} from '../../features/auth/otpValidationUtils';

export default function VerifyEmailPage() {
  const location = useLocation();
  const navigate = useNavigate();
  const [searchParams] = useSearchParams();

  const stateEmail = location.state?.email || searchParams.get('email') || '';
  const stateInstitution = location.state?.institution || null;
  const stateBranch = location.state?.branch || null;
  const initialStep = resolveInitialVerificationStep(location.state);
  const initialNotice =
    initialStep === 2
      ? location.state?.notice || GENERIC_OTP_SENT_MESSAGE
      : location.state?.notice || '';
  const initialCooldown =
    initialStep === 2 ? DEFAULT_RESEND_COOLDOWN_SECONDS : 0;

  const [step, setStep] = useState(initialStep);
  const [email, setEmail] = useState(stateEmail);
  const [otp, setOtp] = useState('');
  const [cooldownSeconds, setCooldownSeconds] = useState(initialCooldown);
  const [verifying, setVerifying] = useState(false);
  const [resending, setResending] = useState(false);
  const [error, setError] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [remainingAttempts, setRemainingAttempts] = useState(null);
  const [statusMessage, setStatusMessage] = useState(initialNotice);

  const emailCheck = evaluateStudentInstitutionalEmail(email);
  const detectedInstitutionName =
    getInstitutionDisplayName(stateInstitution) || emailCheck.displayName;
  const detectedBranch = stateBranch || emailCheck.branch || '';

  useEffect(() => {
    if (cooldownSeconds <= 0) {
      return undefined;
    }
    const timer = window.setInterval(() => {
      setCooldownSeconds((prev) => (prev > 1 ? prev - 1 : 0));
    }, 1000);
    return () => window.clearInterval(timer);
  }, [cooldownSeconds]);

  const requestVerificationCode = async () => {
    if (resending || verifying || cooldownSeconds > 0) {
      return;
    }

    setError('');
    setFieldErrors({});
    setStatusMessage('');

    const trimmedEmail = email.trim();
    if (!trimmedEmail || !emailCheck.valid) {
      setFieldErrors({
        email: trimmedEmail
          ? emailCheck.error
          : 'Enter your institutional email to receive a verification code.',
      });
      return;
    }

    setResending(true);
    try {
      const data = await authService.resendOtp({ email: trimmedEmail });
      setRemainingAttempts(null);
      setOtp('');
      setCooldownSeconds(data?.cooldownSeconds ?? DEFAULT_RESEND_COOLDOWN_SECONDS);
      setStatusMessage(GENERIC_OTP_SENT_MESSAGE);
      setStep(2);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to send verification code.');
      setError(parsed.message);
      setFieldErrors(parsed.validationErrors || {});
      const waitSeconds = parseCooldownSeconds(parsed.message);
      if (waitSeconds !== null) {
        setCooldownSeconds(waitSeconds);
      }
    } finally {
      setResending(false);
    }
  };

  const handleStepOneSubmit = async (e) => {
    e.preventDefault();
    await requestVerificationCode();
  };

  const handleVerifySubmit = async (e) => {
    e.preventDefault();
    if (verifying || resending) {
      return;
    }

    setError('');
    setFieldErrors({});

    const trimmedEmail = email.trim();
    const nextFieldErrors = {};
    if (!trimmedEmail) {
      nextFieldErrors.email = 'Institutional email is required.';
    } else if (!emailCheck.valid) {
      nextFieldErrors.email = emailCheck.error;
    }

    const otpError = validateOtpCode(otp);
    if (otpError) {
      nextFieldErrors.otp = otpError;
    }

    if (Object.keys(nextFieldErrors).length > 0) {
      setFieldErrors(nextFieldErrors);
      return;
    }

    setVerifying(true);
    try {
      const result = await authService.verifyEmail({
        email: trimmedEmail,
        otp: otp.trim(),
      });
      navigate('/student/login', {
        replace: true,
        state: {
          verificationSuccess: true,
          email: result?.email || trimmedEmail,
          verificationMessage:
            'Your institutional email is verified. Sign in with your email and password.',
        },
      });
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to verify OTP code.');
      setError(parsed.message);
      setFieldErrors(parsed.validationErrors || {});
      const parsedRemaining = extractRemainingAttempts(parsed.message);
      if (parsedRemaining !== null) {
        setRemainingAttempts(parsedRemaining);
      } else if (parsed.status === 429) {
        setRemainingAttempts(0);
      }
    } finally {
      setVerifying(false);
    }
  };

  const handleChangeEmail = () => {
    if (verifying || resending) {
      return;
    }
    setStep(1);
    setOtp('');
    setError('');
    setFieldErrors({});
    setRemainingAttempts(null);
    setStatusMessage('');
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
      <div className="w-full max-w-md space-y-4">
        <Link
          to="/student/register"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          Back to Student Registration
        </Link>

        <div className="rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
          <div className="flex items-center justify-between gap-3">
            <span className="rounded-full bg-blue-50 px-3 py-1 text-xs font-semibold text-blue-700">
              Email OTP Verification
            </span>
            <div className="flex h-9 w-9 items-center justify-center rounded-lg border border-blue-200 bg-blue-50 text-blue-700">
              <GraduationCap className="h-4 w-4" />
            </div>
          </div>

          <h1 className="mt-4 text-2xl font-bold text-slate-900">
            Verify Your Student Email
          </h1>
          <p className="mt-1 text-sm text-slate-600">
            {step === 1
              ? 'Enter your institutional email address to receive a 6-digit verification code.'
              : 'Enter the 6-digit one-time verification code sent to your institutional inbox. The OTP expires in 5 minutes.'}
          </p>

          {detectedInstitutionName && (
            <div
              role="status"
              className="mt-4 inline-flex flex-wrap items-center gap-1.5 rounded-full border border-emerald-200 bg-emerald-50 px-3 py-1 text-xs font-medium text-emerald-800"
            >
              <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600" />
              <span>
                Detected Institution: {detectedInstitutionName}
                {detectedBranch ? ` • Branch: ${detectedBranch}` : ''}
              </span>
            </div>
          )}

          {statusMessage && (
            <div
              role="status"
              className="mt-4 flex items-start gap-2 rounded-lg border border-blue-200 bg-blue-50 px-3.5 py-2.5 text-xs text-blue-900"
            >
              <MailCheck className="mt-0.5 h-4 w-4 shrink-0 text-blue-700" />
              <span>{statusMessage}</span>
            </div>
          )}

          {error && (
            <div
              role="alert"
              className="mt-4 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-red-700"
            >
              <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
              <div>
                <p>{error}</p>
                {remainingAttempts !== null && remainingAttempts > 0 && (
                  <p className="mt-1 text-xs font-medium text-red-800">
                    Remaining attempts for this code: {remainingAttempts}
                  </p>
                )}
                {remainingAttempts === 0 && (
                  <p className="mt-1 text-xs font-medium text-red-800">
                    This OTP has been locked. Request a fresh OTP below when eligible.
                  </p>
                )}
              </div>
            </div>
          )}

          {step === 1 ? (
            <form onSubmit={handleStepOneSubmit} className="mt-6 space-y-4">
              <div>
                <label
                  htmlFor="verify-student-email"
                  className="block text-sm font-medium text-slate-700"
                >
                  Institutional Email
                </label>
                <input
                  id="verify-student-email"
                  type="email"
                  required
                  autoComplete="email"
                  value={email}
                  onChange={(e) => {
                    setEmail(e.target.value);
                    if (fieldErrors.email) {
                      setFieldErrors((prev) => ({ ...prev, email: '' }));
                    }
                  }}
                  placeholder="name.cse27@jecrc.ac.in or student@jecrcu.edu.in"
                  className={`mt-1 w-full rounded-lg border px-3 py-2 text-sm focus:outline-none ${
                    fieldErrors.email
                      ? 'border-red-400 focus:border-red-600'
                      : 'border-slate-300 focus:border-blue-600'
                  }`}
                />
                {fieldErrors.email && (
                  <p className="mt-1 text-xs text-red-600">{fieldErrors.email}</p>
                )}
              </div>

              {cooldownSeconds > 0 && (
                <div className="flex items-center gap-1.5 text-xs text-slate-500">
                  <Clock className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                  <span>You can request another code in {formatCountdown(cooldownSeconds)}</span>
                </div>
              )}

              <button
                type="submit"
                disabled={resending || verifying || cooldownSeconds > 0}
                className="w-full rounded-lg bg-blue-700 py-2.5 text-sm font-semibold text-white transition hover:bg-blue-800 disabled:cursor-not-allowed disabled:opacity-60"
              >
                {resending ? 'Sending Verification Code...' : 'Send Verification Code'}
              </button>
            </form>
          ) : (
            <>
              <div className="mt-6 flex items-center justify-between gap-3 rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5">
                <div className="min-w-0">
                  <p className="text-[11px] font-medium uppercase tracking-wide text-slate-500">
                    Institutional Email
                  </p>
                  <p className="truncate text-sm font-medium text-slate-900">{email.trim()}</p>
                </div>
                <button
                  type="button"
                  onClick={handleChangeEmail}
                  disabled={verifying || resending}
                  className="shrink-0 text-xs font-semibold text-blue-700 hover:underline disabled:cursor-not-allowed disabled:opacity-50"
                >
                  Change Email
                </button>
              </div>

              <form onSubmit={handleVerifySubmit} className="mt-4 space-y-4">
                <div>
                  <label
                    htmlFor="verify-student-otp"
                    className="block text-sm font-medium text-slate-700"
                  >
                    6-Digit Verification OTP
                  </label>
                  <input
                    id="verify-student-otp"
                    type="text"
                    inputMode="numeric"
                    autoComplete="one-time-code"
                    required
                    maxLength={6}
                    placeholder="Enter 6-digit code"
                    aria-invalid={Boolean(fieldErrors.otp)}
                    value={otp}
                    onChange={(e) => {
                      setOtp(sanitizeOtpInput(e.target.value));
                      if (fieldErrors.otp) {
                        setFieldErrors((prev) => ({ ...prev, otp: '' }));
                      }
                    }}
                    className={`mt-1 w-full rounded-lg border px-3 py-2.5 text-center font-mono text-lg tracking-[0.35em] focus:outline-none ${
                      fieldErrors.otp
                        ? 'border-red-400 focus:border-red-600'
                        : 'border-slate-300 focus:border-blue-600'
                    }`}
                  />
                  {fieldErrors.otp && (
                    <p className="mt-1 text-xs text-red-600">{fieldErrors.otp}</p>
                  )}
                </div>

                <button
                  type="submit"
                  disabled={verifying || resending}
                  className="w-full rounded-lg bg-blue-700 py-2.5 text-sm font-semibold text-white transition hover:bg-blue-800 disabled:cursor-not-allowed disabled:opacity-60"
                >
                  {verifying ? 'Verifying OTP...' : 'Verify Email'}
                </button>
              </form>

              <div className="mt-5 flex items-center justify-between gap-3 border-t border-slate-100 pt-4">
                <div className="flex items-center gap-1.5 text-xs text-slate-500">
                  <Clock className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                  {cooldownSeconds > 0 ? (
                    <span>Resend available in {formatCountdown(cooldownSeconds)}</span>
                  ) : (
                    <span>Did not receive a code?</span>
                  )}
                </div>
                <button
                  type="button"
                  onClick={requestVerificationCode}
                  disabled={resending || verifying || cooldownSeconds > 0}
                  className="inline-flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-1.5 text-xs font-semibold text-blue-700 transition hover:bg-blue-50 disabled:cursor-not-allowed disabled:opacity-50"
                >
                  <RefreshCw className={`h-3.5 w-3.5 ${resending ? 'animate-spin' : ''}`} />
                  {resending ? 'Sending...' : 'Resend Code'}
                </button>
              </div>
            </>
          )}

          <p className="mt-4 text-center text-xs text-slate-500">
            Already verified?{' '}
            <Link to="/student/login" className="font-semibold text-blue-700 hover:underline">
              Sign In to Student Portal
            </Link>
          </p>
        </div>
      </div>
    </div>
  );
}
