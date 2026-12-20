import { GraduationCap, Info, Lock } from 'lucide-react';
import { inputClassName } from './profileFormUtils';

export function AcademicDetailsSection({
  data,
  onChange,
  fieldErrors,
  isVerified,
  lockedInstitutionName = '',
  lockedBranch = '',
  institutionLockNote = '',
  branchLockNote = '',
}) {
  const err = (field) => fieldErrors[`academicDetails.${field}`];
  const isInstitutionLocked = Boolean(lockedInstitutionName);
  const isBranchLocked = Boolean(lockedBranch);

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <div className="mb-5 flex flex-col gap-2 border-b border-slate-100 pb-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-2">
          <GraduationCap className="h-5 w-5 text-blue-700" />
          <div>
            <h2 className="text-base font-semibold text-slate-900">Academic Information</h2>
            <p className="text-xs text-slate-500">
              College enrollment, branch, semester, CGPA, and backlog metrics used for eligibility.
            </p>
          </div>
        </div>
        {isVerified && (
          <span className="inline-flex items-center gap-1.5 rounded-lg bg-blue-50 px-2.5 py-1 text-xs text-blue-700">
            <Info className="h-3.5 w-3.5 shrink-0" />
            Editing core academic fields requires admin re-verification.
          </span>
        )}
      </div>

      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-3">
        <div className="sm:col-span-2 lg:col-span-1">
          <div className="flex items-center justify-between gap-2">
            <label className="block text-sm font-medium text-slate-700">
              College Name <span className="text-red-500">*</span>
            </label>
            {isInstitutionLocked && (
              <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
                <Lock className="h-3 w-3" />
                Verified Institution
              </span>
            )}
          </div>
          <input
            type="text"
            required
            placeholder="e.g. JECRC University"
            value={isInstitutionLocked ? lockedInstitutionName : data.collegeName}
            disabled={isInstitutionLocked}
            readOnly={isInstitutionLocked}
            onChange={(e) => {
              if (!isInstitutionLocked) {
                onChange('collegeName', e.target.value);
              }
            }}
            className={`${inputClassName(err('collegeName'))}${
              isInstitutionLocked ? ' cursor-not-allowed bg-slate-50 text-slate-700' : ''
            }`}
          />
          {isInstitutionLocked && (
            <p className="mt-1 text-xs text-slate-500">
              {institutionLockNote ||
                `Automatically linked from your ${lockedInstitutionName} registration email.`}
            </p>
          )}
          {err('collegeName') && (
            <p className="mt-1 text-xs text-red-600">{err('collegeName')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Course <span className="text-red-500">*</span>
          </label>
          <input
            type="text"
            required
            placeholder="e.g. B.Tech"
            value={data.course}
            onChange={(e) => onChange('course', e.target.value)}
            className={inputClassName(err('course'))}
          />
          {err('course') && <p className="mt-1 text-xs text-red-600">{err('course')}</p>}
        </div>

        <div>
          <div className="flex items-center justify-between gap-2">
            <label className="block text-sm font-medium text-slate-700">
              Branch <span className="text-red-500">*</span>
            </label>
            {isBranchLocked && (
              <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2 py-0.5 text-[11px] font-medium text-slate-600">
                <Lock className="h-3 w-3" />
                Verified Branch
              </span>
            )}
          </div>
          <input
            type="text"
            required
            placeholder="e.g. IT"
            value={isBranchLocked ? lockedBranch : data.branch}
            disabled={isBranchLocked}
            readOnly={isBranchLocked}
            onChange={(e) => {
              if (!isBranchLocked) {
                onChange('branch', e.target.value);
              }
            }}
            className={`${inputClassName(err('branch'))}${
              isBranchLocked ? ' cursor-not-allowed bg-slate-50 text-slate-700' : ''
            }`}
          />
          {isBranchLocked && (
            <p className="mt-1 text-xs text-slate-500">
              {branchLockNote ||
                `Automatically assigned from your JECRC Foundation email (${lockedBranch}).`}
            </p>
          )}
          {err('branch') && <p className="mt-1 text-xs text-red-600">{err('branch')}</p>}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Enrollment Number <span className="text-red-500">*</span>
          </label>
          <input
            type="text"
            required
            placeholder="e.g. 23BCON101"
            value={data.enrollmentNumber}
            onChange={(e) => onChange('enrollmentNumber', e.target.value)}
            className={inputClassName(err('enrollmentNumber'))}
          />
          {err('enrollmentNumber') && (
            <p className="mt-1 text-xs text-red-600">{err('enrollmentNumber')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Current Semester <span className="text-red-500">*</span>
          </label>
          <input
            type="number"
            required
            min={1}
            max={12}
            value={data.currentSemester}
            onChange={(e) => onChange('currentSemester', e.target.value)}
            className={inputClassName(err('currentSemester'))}
          />
          {err('currentSemester') && (
            <p className="mt-1 text-xs text-red-600">{err('currentSemester')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Graduation Year <span className="text-red-500">*</span>
          </label>
          <input
            type="number"
            required
            min={2000}
            max={2100}
            placeholder="2027"
            value={data.graduationYear}
            onChange={(e) => onChange('graduationYear', e.target.value)}
            className={inputClassName(err('graduationYear'))}
          />
          {err('graduationYear') && (
            <p className="mt-1 text-xs text-red-600">{err('graduationYear')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            CGPA (0 - 10) <span className="text-red-500">*</span>
          </label>
          <input
            type="number"
            required
            step="0.01"
            min={0}
            max={10}
            placeholder="8.50"
            value={data.cgpa}
            onChange={(e) => onChange('cgpa', e.target.value)}
            className={inputClassName(err('cgpa'))}
          />
          {err('cgpa') && <p className="mt-1 text-xs text-red-600">{err('cgpa')}</p>}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">
            Active Backlogs <span className="text-red-500">*</span>
          </label>
          <input
            type="number"
            required
            min={0}
            max={50}
            value={data.activeBacklogs}
            onChange={(e) => onChange('activeBacklogs', e.target.value)}
            className={inputClassName(err('activeBacklogs'))}
          />
          {err('activeBacklogs') && (
            <p className="mt-1 text-xs text-red-600">{err('activeBacklogs')}</p>
          )}
        </div>

        <div>
          <label className="block text-sm font-medium text-slate-700">Total Backlogs</label>
          <input
            type="number"
            min={0}
            max={100}
            value={data.totalBacklogs}
            onChange={(e) => onChange('totalBacklogs', e.target.value)}
            className={inputClassName(err('totalBacklogs'))}
          />
          {err('totalBacklogs') && (
            <p className="mt-1 text-xs text-red-600">{err('totalBacklogs')}</p>
          )}
        </div>
      </div>
    </section>
  );
}
