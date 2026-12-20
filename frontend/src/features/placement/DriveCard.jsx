import { Link } from 'react-router-dom';
import {
  Building2,
  MapPin,
  Briefcase,
  IndianRupee,
  CalendarClock,
  GraduationCap,
  Users,
  ArrowRight,
  CheckCircle2,
} from 'lucide-react';
import {
  formatCompensation,
  formatDateTime,
  formatEnumLabel,
  formatOfficialEligibleBranches,
} from './driveFormatters';

export function DriveCard({ drive, appliedStatus }) {
  const eligibleBranches = formatOfficialEligibleBranches(drive.eligibleBranches);
  return (
    <article className="flex flex-col justify-between rounded-xl border border-slate-200 bg-white p-5 shadow-sm transition hover:border-blue-300 hover:shadow-md">
      <div>
        <div className="flex items-start justify-between gap-3">
          <div className="flex items-center gap-3">
            {drive.companyLogoUrl ? (
              <img
                src={drive.companyLogoUrl}
                alt={drive.companyName}
                className="h-10 w-10 rounded-lg border border-slate-200 object-cover"
              />
            ) : (
              <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-blue-50 text-blue-700">
                <Building2 className="h-5 w-5" />
              </div>
            )}
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                {drive.companyName}
              </p>
              <h3 className="text-base font-bold text-slate-900">{drive.jobTitle}</h3>
            </div>
          </div>

          <div className="flex flex-col items-end gap-1">
            <span className="rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700">
              {formatEnumLabel(drive.status)}
            </span>
            {appliedStatus && (
              <span className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-blue-50 px-2.5 py-0.5 text-[11px] font-medium text-blue-800">
                <CheckCircle2 className="h-3 w-3" />
                {formatEnumLabel(appliedStatus)}
              </span>
            )}
          </div>
        </div>

        <div className="mt-4 grid grid-cols-1 gap-2 text-xs text-slate-600 sm:grid-cols-2">
          <div className="flex items-center gap-1.5">
            <IndianRupee className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            <span className="font-medium text-slate-800">{formatCompensation(drive)}</span>
          </div>
          <div className="flex items-center gap-1.5">
            <MapPin className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            <span>
              {drive.jobLocation} · {formatEnumLabel(drive.workMode)}
            </span>
          </div>
          <div className="flex items-center gap-1.5">
            <Briefcase className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            <span>{formatEnumLabel(drive.employmentType)}</span>
          </div>
          <div className="flex items-center gap-1.5">
            <GraduationCap className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            <span>
              Min CGPA: <strong className="text-slate-800">{drive.minCgpa}</strong>
            </span>
          </div>
          <div className="flex items-center gap-1.5">
            <Users className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            <span>Vacancies: {drive.vacancies}</span>
          </div>
          <div className="flex items-center gap-1.5">
            <CalendarClock className="h-3.5 w-3.5 shrink-0 text-slate-400" />
            <span>Closes: {formatDateTime(drive.applicationClosingDate)}</span>
          </div>
        </div>

        {(eligibleBranches.length > 0 || drive.eligibleGraduationYears?.length > 0) && (
          <div className="mt-3 flex flex-wrap gap-1.5">
            {eligibleBranches.map((branch) => (
              <span
                key={branch}
                className="rounded-md bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-700"
              >
                {branch}
              </span>
            ))}
            {drive.eligibleGraduationYears?.map((year) => (
              <span
                key={year}
                className="rounded-md bg-blue-50 px-2 py-0.5 text-[11px] font-medium text-blue-700"
              >
                Batch {year}
              </span>
            ))}
          </div>
        )}
      </div>

      <div className="mt-4 flex items-center justify-end border-t border-slate-100 pt-3">
        <Link
          to={`/student/drives/${drive.id}`}
          state={{ drive }}
          className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-800"
        >
          View Details
          <ArrowRight className="h-3.5 w-3.5" />
        </Link>
      </div>
    </article>
  );
}
