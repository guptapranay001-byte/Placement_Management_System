import { Link } from 'react-router-dom';
import {
  ArrowLeft,
  ArrowRight,
  Building2,
  GraduationCap,
  Lock,
} from 'lucide-react';

const REGISTER_PORTALS = [
  {
    title: 'Student Registration',
    description: 'Create a STUDENT account to access drives, resumes, and placements.',
    to: '/student/register',
    icon: GraduationCap,
    iconClass: 'bg-blue-50 text-blue-700 border-blue-200',
  },
  {
    title: 'Company / Recruiter Registration',
    description: 'Create a COMPANY account to manage your recruiter profile and candidates.',
    to: '/company/register',
    icon: Building2,
    iconClass: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  },
];

export default function RegisterPage() {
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
            Account Registration
          </span>
          <h1 className="mt-3 text-2xl font-bold text-slate-900">Select Account Type</h1>
          <p className="mt-1 text-sm text-slate-600">
            Choose whether you are registering as a student or a recruiting company.
          </p>

          <div className="mt-6 space-y-3">
            {REGISTER_PORTALS.map((item) => {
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

          <p className="mt-5 flex items-center justify-center gap-1.5 border-t border-slate-100 pt-4 text-xs text-slate-500">
            <Lock className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            Public Admin registration is disabled.
          </p>
        </div>
      </div>
    </div>
  );
}
