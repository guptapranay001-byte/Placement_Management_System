import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  ArrowLeft,
  Building2,
  CheckCircle2,
  Eye,
  EyeOff,
  GraduationCap,
  Info,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { authService } from '../../services/authService';
import { parseApiError } from '../../utils/apiError';
import { getHomeRouteForRole } from '../../utils/roleRoutes';
import {
  ALLOWED_FOUNDATION_BRANCHES,
  UNIVERSITY_REGISTRATION_ENABLED,
  evaluateStudentInstitutionalEmail,
} from './institutionalEmailUtils';

const REGISTER_META = {
  STUDENT: {
    badge: 'Student Registration',
    title: 'Create Student Account',
    subtitle: 'Register to build your student profile, upload resumes, and apply for placement drives.',
    icon: GraduationCap,
    badgeClass: 'bg-blue-50 text-blue-700',
    iconClass: 'bg-blue-50 text-blue-700 border-blue-200',
    buttonClass: 'bg-blue-700 hover:bg-blue-800',
    loginPath: '/student/login',
    loginPrompt: 'Already have a student account?',
  },
  COMPANY: {
    badge: 'Company / Recruiter Registration',
    title: 'Create Recruiter Account',
    subtitle: 'Register your organization to connect with the placement cell and manage campus hiring.',
    icon: Building2,
    badgeClass: 'bg-indigo-50 text-indigo-700',
    iconClass: 'bg-indigo-50 text-indigo-700 border-indigo-200',
    buttonClass: 'bg-indigo-700 hover:bg-indigo-800',
    loginPath: '/company/login',
    loginPrompt: 'Already have a company account?',
  },
};

export function PortalRegisterPage({ fixedRole }) {
  const safeRole = fixedRole === 'COMPANY' ? 'COMPANY' : 'STUDENT';
  const isStudent = safeRole === 'STUDENT';
  const meta = REGISTER_META[safeRole];
  const Icon = meta.icon;

  const { register } = useAuth();
  const navigate = useNavigate();

  const [form, setForm] = useState({
    fullName: '',
    email: '',
    password: '',
  });
  const [showPassword, setShowPassword] = useState(false);
  const [googleOAuthEnabled, setGoogleOAuthEnabled] = useState(false);
  const [googleRedirecting, setGoogleRedirecting] = useState(false);
  const [emailTouched, setEmailTouched] = useState(false);

  useEffect(() => {
    let active = true;
    if (!isStudent) {
      setGoogleOAuthEnabled(false);
      return () => {
        active = false;
      };
    }
    authService.checkGoogleOAuthEnabled('STUDENT').then((enabled) => {
      if (active) {
        setGoogleOAuthEnabled(Boolean(enabled));
      }
    });
    return () => {
      active = false;
    };
  }, [isStudent]);

  const handleGoogleStudentSignUp = () => {
    if (!isStudent || !googleOAuthEnabled || googleRedirecting) return;
    setGoogleRedirecting(true);
    window.location.assign(authService.getGoogleOAuthAuthorizeUrl('STUDENT'));
  };
  const [error, setError] = useState('');
  const [pendingVerifyHint, setPendingVerifyHint] = useState(null);
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);

  const liveEmailCheck = isStudent
    ? evaluateStudentInstitutionalEmail(form.email)
    : null;
  const hasTypedAtSign = form.email.includes('@');
  const liveEmailError =
    isStudent &&
    form.email.trim().length > 0 &&
    (hasTypedAtSign || emailTouched) &&
    !liveEmailCheck?.valid
      ? liveEmailCheck?.error
      : '';
  const effectiveEmailError = fieldErrors.email || liveEmailError;

  const handleChange = (field, value) => {
    setForm((prev) => ({ ...prev, [field]: value }));
    if (fieldErrors[field]) {
      setFieldErrors((prev) => {
        const next = { ...prev };
        delete next[field];
        return next;
      });
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setPendingVerifyHint(null);
    setFieldErrors({});

    if (isStudent) {
      setEmailTouched(true);
      const emailCheck = evaluateStudentInstitutionalEmail(form.email);
      if (!emailCheck.valid) {
        setFieldErrors({ email: emailCheck.error });
        return;
      }
    }

    const trimmedEmail = form.email.trim();
    setSubmitting(true);
    try {
      const authData = await register({
        fullName: form.fullName,
        email: trimmedEmail,
        password: form.password,
        role: safeRole,
      });
      if (isStudent && (authData?.verificationRequired || !authData?.accessToken)) {
        const verifiedEmail = authData?.user?.email || trimmedEmail;
        const detectedInstitution =
          authData?.user?.institution || liveEmailCheck?.institution || null;
        const detectedBranch =
          authData?.user?.branch || liveEmailCheck?.branch || null;
        navigate(`/student/verify-email?email=${encodeURIComponent(verifiedEmail)}`, {
          replace: true,
          state: {
            email: verifiedEmail,
            institution: detectedInstitution,
            branch: detectedBranch,
            expiresAt: authData?.verificationExpiresAt || null,
            notice:
              'Account created! Check your institutional inbox for the 6-digit OTP code to verify your email.',
          },
        });
        return;
      }
      navigate(getHomeRouteForRole(authData.user.role), { replace: true });
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to create account');
      setError(parsed.message);
      setFieldErrors(parsed.validationErrors || {});
      const isPendingStudentConflict =
        isStudent &&
        (parsed.status === 503 ||
          (parsed.status === 409 &&
            parsed.message?.toLowerCase().includes('pending email verification')));
      if (isPendingStudentConflict) {
        setPendingVerifyHint({
          email: trimmedEmail,
          institution: liveEmailCheck?.institution || null,
          branch: liveEmailCheck?.branch || null,
          smtpPending: parsed.status === 503,
        });
      }
    } finally {
      setSubmitting(false);
    }
  };

  const prefix = safeRole.toLowerCase();

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
      <div className="w-full max-w-md space-y-4">
        <Link
          to="/"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          Back to Portal Selection
        </Link>

        <div className="rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
          <div className="flex items-center justify-between gap-3">
            <span className={`rounded-full px-3 py-1 text-xs font-semibold ${meta.badgeClass}`}>
              {meta.badge}
            </span>
            <div
              className={`flex h-9 w-9 items-center justify-center rounded-lg border ${meta.iconClass}`}
            >
              <Icon className="h-4 w-4" />
            </div>
          </div>

          <h1 className="mt-4 text-2xl font-bold text-slate-900">{meta.title}</h1>
          <p className="mt-1 text-sm text-slate-600">{meta.subtitle}</p>

          {isStudent && (
            <div className="mt-4 rounded-xl border border-blue-200 bg-blue-50/70 p-3.5 text-xs text-slate-700">
              <div className="flex items-start gap-2">
                <Info className="mt-0.5 h-4 w-4 shrink-0 text-blue-700" />
                <div className="space-y-1.5">
                  <p className="font-semibold text-blue-950">
                    JECRC Foundation Institutional Email Only
                  </p>
                  <p>
                    <span className="font-medium text-slate-900">JECRC Foundation</span> (
                    <code className="rounded bg-white px-1 py-0.5 font-mono text-[11px] text-blue-800">
                      @jecrc.ac.in
                    </code>
                    ): must match{' '}
                    <code className="rounded bg-white px-1 py-0.5 font-mono text-[11px] text-slate-800">
                      name.branchYY@jecrc.ac.in
                    </code>{' '}
                    with 2 digits and allowed branch:{' '}
                    <span className="font-medium text-slate-900">
                      {ALLOWED_FOUNDATION_BRANCHES.join(', ')}
                    </span>
                    . Your department branch is detected automatically.
                  </p>
                  {UNIVERSITY_REGISTRATION_ENABLED && (
                    <p>
                      <span className="font-medium text-slate-900">JECRC University</span> (
                      <code className="rounded bg-white px-1 py-0.5 font-mono text-[11px] text-blue-800">
                        @jecrcu.edu.in
                      </code>
                      ): any valid email address ending in{' '}
                      <code className="rounded bg-white px-1 py-0.5 font-mono text-[11px] text-slate-800">
                        @jecrcu.edu.in
                      </code>
                      .
                    </p>
                  )}
                </div>
              </div>
            </div>
          )}

          {error && (
            <div
              role="alert"
              className="mt-4 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-red-700"
            >
              <p>{error}</p>
              {pendingVerifyHint && (
                <button
                  type="button"
                  onClick={() =>
                    navigate(
                      `/student/verify-email?email=${encodeURIComponent(pendingVerifyHint.email)}`,
                      {
                        state: {
                          email: pendingVerifyHint.email,
                          institution: pendingVerifyHint.institution,
                          branch: pendingVerifyHint.branch,
                          smtpPending: pendingVerifyHint.smtpPending,
                          notice: pendingVerifyHint.smtpPending
                            ? 'Your student account is pending verification. Use Resend OTP below to send a fresh code.'
                            : 'Enter your 6-digit OTP or click Resend OTP below to verify your pending student account.',
                        },
                      }
                    )
                  }
                  className="mt-2 inline-flex items-center font-semibold text-blue-700 hover:underline"
                >
                  Continue to Email Verification & Resend OTP →
                </button>
              )}
            </div>
          )}

          <form onSubmit={handleSubmit} className="mt-6 space-y-4">
            <div>
              <label
                htmlFor={`${prefix}-register-fullName`}
                className="block text-sm font-medium text-slate-700"
              >
                Full Name
              </label>
              <input
                id={`${prefix}-register-fullName`}
                type="text"
                required
                minLength={2}
                maxLength={120}
                autoComplete="name"
                aria-invalid={Boolean(fieldErrors.fullName)}
                value={form.fullName}
                onChange={(e) => handleChange('fullName', e.target.value)}
                className={`mt-1 w-full rounded-lg border px-3 py-2 text-sm focus:outline-none ${
                  fieldErrors.fullName
                    ? 'border-red-400 focus:border-red-600'
                    : 'border-slate-300 focus:border-blue-600'
                }`}
              />
              {fieldErrors.fullName && (
                <p className="mt-1 text-xs text-red-600">{fieldErrors.fullName}</p>
              )}
            </div>

            <div>
              <label
                htmlFor={`${prefix}-register-email`}
                className="block text-sm font-medium text-slate-700"
              >
                Email
              </label>
              <input
                id={`${prefix}-register-email`}
                type="email"
                required
                autoComplete="email"
                placeholder={
                  isStudent
                    ? UNIVERSITY_REGISTRATION_ENABLED
                      ? 'name.cse27@jecrc.ac.in or student@jecrcu.edu.in'
                      : 'name.cse27@jecrc.ac.in'
                    : undefined
                }
                aria-invalid={Boolean(effectiveEmailError)}
                value={form.email}
                onChange={(e) => handleChange('email', e.target.value)}
                onBlur={() => setEmailTouched(true)}
                className={`mt-1 w-full rounded-lg border px-3 py-2 text-sm focus:outline-none ${
                  effectiveEmailError
                    ? 'border-red-400 focus:border-red-600'
                    : isStudent && liveEmailCheck?.valid
                      ? 'border-emerald-500 focus:border-emerald-600'
                      : 'border-slate-300 focus:border-blue-600'
                }`}
              />
              {isStudent && liveEmailCheck?.valid && !fieldErrors.email && (
                <div
                  role="status"
                  className="mt-2 inline-flex flex-wrap items-center gap-1.5 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-1 text-xs font-medium text-emerald-800"
                >
                  <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600" />
                  <span>
                    Detected: {liveEmailCheck.displayName}
                    {liveEmailCheck.branch ? ` • Branch: ${liveEmailCheck.branch}` : ''}
                  </span>
                </div>
              )}
              {effectiveEmailError && (
                <p className="mt-1 text-xs text-red-600">{effectiveEmailError}</p>
              )}
            </div>

            <div>
              <label
                htmlFor={`${prefix}-register-password`}
                className="block text-sm font-medium text-slate-700"
              >
                Password
              </label>
              <div className="relative mt-1">
                <input
                  id={`${prefix}-register-password`}
                  type={showPassword ? 'text' : 'password'}
                  required
                  minLength={8}
                  maxLength={72}
                  autoComplete="new-password"
                  aria-invalid={Boolean(fieldErrors.password)}
                  value={form.password}
                  onChange={(e) => handleChange('password', e.target.value)}
                  className={`w-full rounded-lg border py-2 pr-10 pl-3 text-sm focus:outline-none ${
                    fieldErrors.password
                      ? 'border-red-400 focus:border-red-600'
                      : 'border-slate-300 focus:border-blue-600'
                  }`}
                />
                <button
                  type="button"
                  onClick={() => setShowPassword((prev) => !prev)}
                  aria-label={showPassword ? 'Hide password' : 'Show password'}
                  className="absolute inset-y-0 right-0 flex items-center px-3 text-slate-500 hover:text-slate-800"
                >
                  {showPassword ? (
                    <EyeOff className="h-4 w-4" />
                  ) : (
                    <Eye className="h-4 w-4" />
                  )}
                </button>
              </div>
              {fieldErrors.password && (
                <p className="mt-1 text-xs text-red-600">{fieldErrors.password}</p>
              )}
            </div>

            <button
              type="submit"
              disabled={submitting}
              className={`w-full rounded-lg py-2.5 text-sm font-semibold text-white transition disabled:opacity-60 ${meta.buttonClass}`}
            >
              {submitting ? 'Creating account...' : meta.title}
            </button>
          </form>

          {isStudent && googleOAuthEnabled && (
            <div className="mt-5 border-t border-slate-100 pt-5">
              <button
                type="button"
                onClick={handleGoogleStudentSignUp}
                disabled={googleRedirecting || submitting}
                className="flex w-full items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-semibold text-slate-800 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-60"
              >
                <span>
                  {googleRedirecting ? 'Redirecting to Google...' : 'Continue with Google'}
                </span>
              </button>
              <p className="mt-1.5 text-center text-[11px] text-slate-500">
                Requires an eligible JECRC institutional email address.
              </p>
            </div>
          )}

          <p className="mt-5 border-t border-slate-100 pt-5 text-center text-sm text-slate-600">
            {meta.loginPrompt}{' '}
            <Link to={meta.loginPath} className="font-semibold text-blue-700 hover:underline">
              Sign In
            </Link>
          </p>
        </div>
      </div>
    </div>
  );
}
