import { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import {
  ArrowLeft,
  Building2,
  CheckCircle2,
  Eye,
  EyeOff,
  GraduationCap,
  Lock,
  ShieldCheck,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { authService } from '../../services/authService';
import { parseApiError } from '../../utils/apiError';
import { getHomeRouteForRole } from '../../utils/roleRoutes';
import { evaluateStudentInstitutionalEmail } from './institutionalEmailUtils';

const PORTAL_META = {
  STUDENT: {
    badge: 'Student Portal',
    title: 'Student Sign In',
    subtitle: 'Access placement drives, eligibility checks, resumes, applications, and offers.',
    icon: GraduationCap,
    badgeClass: 'bg-blue-50 text-blue-700',
    iconClass: 'bg-blue-50 text-blue-700 border-blue-200',
    buttonClass: 'bg-blue-700 hover:bg-blue-800',
    registerPath: '/student/register',
    registerPrompt: 'New student?',
    registerLinkText: 'Register Student Account',
    showGooglePlaceholder: true,
  },
  COMPANY: {
    badge: 'Company / Recruiter Portal',
    title: 'Recruiter Sign In',
    subtitle: 'Manage your company profile, review applicants, schedule interviews, and issue offers.',
    icon: Building2,
    badgeClass: 'bg-indigo-50 text-indigo-700',
    iconClass: 'bg-indigo-50 text-indigo-700 border-indigo-200',
    buttonClass: 'bg-indigo-700 hover:bg-indigo-800',
    registerPath: '/company/register',
    registerPrompt: 'New recruiting partner?',
    registerLinkText: 'Register Company Account',
    showGooglePlaceholder: false,
  },
  ADMIN: {
    badge: 'Admin Portal',
    title: 'Admin / Placement Officer Sign In',
    subtitle: 'Sign in with your Super Admin or Branch Admin credentials to access placement cell tools.',
    icon: ShieldCheck,
    badgeClass: 'bg-slate-100 text-slate-800',
    iconClass: 'bg-slate-100 text-slate-800 border-slate-300',
    buttonClass: 'bg-slate-900 hover:bg-slate-800',
    registerPath: null,
    registerPrompt: null,
    registerLinkText: null,
    showGooglePlaceholder: false,
  },
};

export function PortalLoginPage({ expectedPortal, expectedRole }) {
  const portalKey = expectedPortal || expectedRole || 'STUDENT';
  const meta = PORTAL_META[portalKey] || PORTAL_META.STUDENT;
  const Icon = meta.icon;

  const { login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const isStudentPortal = portalKey === 'STUDENT';
  const verificationSuccessMessage =
    isStudentPortal && location.state?.verificationSuccess
      ? location.state?.verificationMessage ||
        'Email verified successfully. Sign in with your institutional email and password.'
      : '';

  const [form, setForm] = useState({
    email: isStudentPortal && location.state?.email ? location.state.email : '',
    password: '',
  });
  const [showPassword, setShowPassword] = useState(false);
  const [googleOAuthEnabled, setGoogleOAuthEnabled] = useState(false);
  const [googleRedirecting, setGoogleRedirecting] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    let active = true;
    if (!meta.showGooglePlaceholder) {
      setGoogleOAuthEnabled(false);
      return () => {
        active = false;
      };
    }
    authService.checkGoogleOAuthEnabled(portalKey).then((enabled) => {
      if (active) {
        setGoogleOAuthEnabled(Boolean(enabled));
      }
    });
    return () => {
      active = false;
    };
  }, [meta.showGooglePlaceholder, portalKey]);

  const handleGoogleSignIn = () => {
    if (!googleOAuthEnabled || googleRedirecting) return;
    setGoogleRedirecting(true);
    window.location.assign(authService.getGoogleOAuthAuthorizeUrl(portalKey));
  };
  const [unverifiedEmailPrompt, setUnverifiedEmailPrompt] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});
  const [submitting, setSubmitting] = useState(false);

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
    setUnverifiedEmailPrompt('');
    setFieldErrors({});

    const nextFieldErrors = {};
    const emailTrimmed = form.email.trim();
    if (!emailTrimmed) {
      nextFieldErrors.email = 'Email is required';
    }
    if (!form.password) {
      nextFieldErrors.password = 'Password is required';
    }
    if (Object.keys(nextFieldErrors).length > 0) {
      setFieldErrors(nextFieldErrors);
      return;
    }

    setSubmitting(true);
    try {
      const authData = await login({
        email: emailTrimmed,
        password: form.password,
        ...(expectedPortal ? { expectedPortal } : {}),
        ...(expectedRole ? { expectedRole } : {}),
      });
      navigate(getHomeRouteForRole(authData.user.role), { replace: true });
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to sign in');
      setError(parsed.message);
      setFieldErrors(parsed.validationErrors || {});
      if (
        isStudentPortal &&
        parsed.status === 403 &&
        parsed.message?.toLowerCase().includes('email verification required')
      ) {
        setUnverifiedEmailPrompt(emailTrimmed);
      }
    } finally {
      setSubmitting(false);
    }
  };

  const emailInputId = `${portalKey.toLowerCase()}-login-email`;
  const passwordInputId = `${portalKey.toLowerCase()}-login-password`;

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

          {verificationSuccessMessage && !error && (
            <div
              role="status"
              className="mt-4 flex items-start gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3.5 py-2.5 text-sm text-emerald-800"
            >
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
              <span>{verificationSuccessMessage}</span>
            </div>
          )}

          {error && (
            <div
              role="alert"
              className="mt-4 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-sm text-red-700"
            >
              <p>{error}</p>
              {unverifiedEmailPrompt && (
                <button
                  type="button"
                  onClick={() => {
                    const checked = evaluateStudentInstitutionalEmail(unverifiedEmailPrompt);
                    navigate(
                      `/student/verify-email?email=${encodeURIComponent(unverifiedEmailPrompt)}`,
                      {
                        state: {
                          email: unverifiedEmailPrompt,
                          institution: checked.institution,
                          notice:
                            'Verify your institutional email using the 6-digit OTP or click Resend OTP below.',
                        },
                      }
                    );
                  }}
                  className="mt-2 inline-flex items-center font-semibold text-blue-700 hover:underline"
                >
                  Verify Email / Resend OTP →
                </button>
              )}
            </div>
          )}

          <form onSubmit={handleSubmit} className="mt-6 space-y-4">
            <div>
              <label
                htmlFor={emailInputId}
                className="block text-sm font-medium text-slate-700"
              >
                Email
              </label>
              <input
                id={emailInputId}
                type="email"
                required
                autoComplete="email"
                aria-invalid={Boolean(fieldErrors.email)}
                value={form.email}
                onChange={(e) => handleChange('email', e.target.value)}
                placeholder="name@domain.com"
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

            <div>
              <label
                htmlFor={passwordInputId}
                className="block text-sm font-medium text-slate-700"
              >
                Password
              </label>
              <div className="relative mt-1">
                <input
                  id={passwordInputId}
                  type={showPassword ? 'text' : 'password'}
                  required
                  autoComplete="current-password"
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
              {submitting ? 'Verifying credentials...' : `Sign In to ${meta.badge}`}
            </button>
          </form>

          {meta.showGooglePlaceholder && googleOAuthEnabled && (
            <div className="mt-5 border-t border-slate-100 pt-5">
              <button
                type="button"
                onClick={handleGoogleSignIn}
                disabled={googleRedirecting || submitting}
                className="flex w-full items-center justify-center gap-2 rounded-lg border border-slate-300 bg-white px-3.5 py-2.5 text-sm font-semibold text-slate-800 transition hover:bg-slate-50 disabled:cursor-not-allowed disabled:opacity-60"
              >
                <span>
                  {googleRedirecting ? 'Redirecting to Google...' : 'Continue with Google'}
                </span>
              </button>
              <p className="mt-1.5 text-center text-[11px] text-slate-500">
                Use your verified JECRC institutional Google account.
              </p>
            </div>
          )}

          {meta.registerPath ? (
            <p className="mt-5 border-t border-slate-100 pt-5 text-center text-sm text-slate-600">
              {meta.registerPrompt}{' '}
              <Link
                to={meta.registerPath}
                className="font-semibold text-blue-700 hover:underline"
              >
                {meta.registerLinkText}
              </Link>
            </p>
          ) : (
            <div className="mt-5 flex items-center justify-center gap-1.5 border-t border-slate-100 pt-5 text-center text-xs text-slate-500">
              <Lock className="h-3.5 w-3.5 shrink-0 text-slate-400" />
              <span>Admin accounts are provisioned internally. Self-registration is disabled.</span>
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
