import { Link } from 'react-router-dom';
import {
  GraduationCap,
  Building2,
  ShieldCheck,
  ArrowRight,
  Lock,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { formatUserRoleLabel, getHomeRouteForRole } from '../../utils/roleRoutes';

const PORTALS = [
  {
    key: 'STUDENT',
    title: 'Student Portal',
    badge: 'Students',
    description:
      'Browse verified placement drives, check eligibility, upload resumes, track applications, interviews, and respond to offers.',
    loginTo: '/student/login',
    loginLabel: 'Student Sign In',
    registerTo: '/student/register',
    registerLabel: 'Create Student Account',
    icon: GraduationCap,
    accentIcon: 'bg-blue-50 text-blue-700 border-blue-200',
    accentBadge: 'bg-blue-50 text-blue-700',
    accentButton: 'bg-blue-700 hover:bg-blue-800 text-white',
  },
  {
    key: 'COMPANY',
    title: 'Company / Recruiter Portal',
    badge: 'Recruiters',
    description:
      'Manage your company and recruiter profile, review applicants for your drives, schedule interviews, and issue offers.',
    loginTo: '/company/login',
    loginLabel: 'Recruiter Sign In',
    registerTo: '/company/register',
    registerLabel: 'Register Company',
    icon: Building2,
    accentIcon: 'bg-indigo-50 text-indigo-700 border-indigo-200',
    accentBadge: 'bg-indigo-50 text-indigo-700',
    accentButton: 'bg-indigo-700 hover:bg-indigo-800 text-white',
  },
  {
    key: 'ADMIN',
    title: 'Admin Portal',
    badge: 'Placement Cell',
    description:
      'Verify student and recruiter profiles, publish drives, manage attendance, send announcements, and monitor placement analytics.',
    loginTo: '/admin/login',
    loginLabel: 'Admin Sign In',
    registerTo: null,
    registerLabel: null,
    icon: ShieldCheck,
    accentIcon: 'bg-slate-100 text-slate-800 border-slate-300',
    accentBadge: 'bg-slate-100 text-slate-700',
    accentButton: 'bg-slate-900 hover:bg-slate-800 text-white',
  },
];

export default function LandingPage() {
  const { isAuthenticated, user, role } = useAuth();

  return (
    <div className="min-h-screen bg-slate-50 px-4 py-12 sm:px-6 lg:px-8">
      <div className="mx-auto max-w-6xl space-y-10">
        {/* Hero Header */}
        <header className="rounded-2xl border border-slate-200 bg-white px-6 py-10 text-center shadow-sm sm:px-10">
          <span className="inline-block rounded-full bg-blue-50 px-3.5 py-1 text-xs font-semibold uppercase tracking-wide text-blue-700">
            PlaceTrack · Campus Placement Portal
          </span>
          <h1 className="mt-4 text-3xl font-bold tracking-tight text-slate-900 sm:text-4xl">
            College Placement Management System
          </h1>
          <p className="mx-auto mt-3 max-w-2xl text-sm leading-relaxed text-slate-600 sm:text-base">
            Select your designated portal below to sign in securely with role verification across
            student placements, corporate recruiting, and placement cell administration.
          </p>

          {isAuthenticated && (
            <div className="mx-auto mt-6 inline-flex flex-wrap items-center justify-center gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900">
              <span>
                Signed in as <strong>{user?.fullName || 'User'}</strong> (
                {formatUserRoleLabel(user) || role})
              </span>
              <Link
                to={getHomeRouteForRole(role)}
                className="inline-flex items-center gap-1.5 rounded-lg bg-emerald-700 px-4 py-1.5 text-xs font-semibold text-white hover:bg-emerald-800"
              >
                Go to Dashboard
                <ArrowRight className="h-3.5 w-3.5" />
              </Link>
            </div>
          )}
        </header>

        {/* Three Distinct Portal Cards */}
        <section
          aria-label="Authentication Portals"
          className="grid grid-cols-1 gap-6 md:grid-cols-3"
        >
          {PORTALS.map((portal) => {
            const Icon = portal.icon;
            return (
              <article
                key={portal.key}
                className="flex flex-col justify-between rounded-2xl border border-slate-200 bg-white p-6 shadow-sm transition hover:border-slate-300"
              >
                <div>
                  <div className="flex items-center justify-between gap-3">
                    <div
                      className={`flex h-11 w-11 items-center justify-center rounded-xl border ${portal.accentIcon}`}
                    >
                      <Icon className="h-5 w-5" />
                    </div>
                    <span
                      className={`rounded-full px-2.5 py-0.5 text-xs font-semibold ${portal.accentBadge}`}
                    >
                      {portal.badge}
                    </span>
                  </div>

                  <h2 className="mt-4 text-xl font-bold text-slate-900">{portal.title}</h2>
                  <p className="mt-2 text-sm leading-relaxed text-slate-600">
                    {portal.description}
                  </p>
                </div>

                <div className="mt-6 space-y-2.5 border-t border-slate-100 pt-5">
                  <Link
                    to={portal.loginTo}
                    className={`flex w-full items-center justify-center gap-2 rounded-lg px-4 py-2.5 text-sm font-semibold transition ${portal.accentButton}`}
                  >
                    {portal.loginLabel}
                    <ArrowRight className="h-4 w-4" />
                  </Link>

                  {portal.registerTo ? (
                    <Link
                      to={portal.registerTo}
                      className="flex w-full items-center justify-center rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 transition hover:bg-slate-50"
                    >
                      {portal.registerLabel}
                    </Link>
                  ) : (
                    <p className="flex items-center justify-center gap-1.5 pt-1 text-center text-xs text-slate-500">
                      <Lock className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                      Authorized officers only · No public signup
                    </p>
                  )}
                </div>
              </article>
            );
          })}
        </section>
      </div>
    </div>
  );
}
