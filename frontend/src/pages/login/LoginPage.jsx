import { Link } from 'react-router-dom';
import {
  ArrowLeft,
  ArrowRight,
  Building2,
  GraduationCap,
  ShieldCheck,
} from 'lucide-react';

const PORTAL_LINKS = [
  {
    title: 'Student Portal',
    description: 'Sign in to browse drives, upload resumes, and manage applications.',
    to: '/student/login',
    icon: GraduationCap,
    iconClass: 'bg-blue-50 text-blue-700 border-blue-200',
  },
  {
    title: 'Company / Recruiter Portal',
    description: 'Sign in to review candidates, schedule interviews, and issue offers.',
    to: '/company/login',
    icon: Building2,
    iconClass: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  },
  {
    title: 'Admin Portal',
    description: 'Placement cell officers sign in to manage campus drives and analytics.',
    to: '/admin/login',
    icon: ShieldCheck,
    iconClass: 'bg-slate-100 text-slate-800 border-slate-300',
  },
];

export default function LoginPage() {
  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
      <div className="w-full max-w-lg space-y-4">
        <Link
          to="/"
          className="inline-flex items-center gap-1.5 text-xs font-semibold text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-3.5 w-3.5" />
          Back to Home
        </Link>

        <div className="rounded-2xl border border-slate-200 bg-white p-8 shadow-sm">
          <span className="inline-block rounded-full bg-blue-50 px-3 py-1 text-xs font-semibold text-blue-700">
            Select Login Portal
          </span>
          <h1 className="mt-3 text-2xl font-bold text-slate-900">Choose Your Portal</h1>
          <p className="mt-1 text-sm text-slate-600">
            Authentication is separated by role. Select your designated portal to continue.
          </p>

          <div className="mt-6 space-y-3">
            {PORTAL_LINKS.map((item) => {
              const Icon = item.icon;
              return (
                <Link
                  key={item.to}
                  to={item.to}
                  className="flex items-center justify-between gap-4 rounded-xl border border-slate-200 bg-slate-50/70 p-4 transition hover:border-blue-300 hover:bg-white"
                >
                  <div className="flex items-start gap-3">
                    <div
                      className={`flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border ${item.iconClass}`}
                    >
                      <Icon className="h-5 w-5" />
                    </div>
                    <div>
                      <h2 className="text-sm font-bold text-slate-900">{item.title}</h2>
                      <p className="mt-0.5 text-xs text-slate-600">{item.description}</p>
                    </div>
                  </div>
                  <ArrowRight className="h-4 w-4 shrink-0 text-slate-400" />
                </Link>
              );
            })}
          </div>
        </div>
      </div>
    </div>
  );
}
