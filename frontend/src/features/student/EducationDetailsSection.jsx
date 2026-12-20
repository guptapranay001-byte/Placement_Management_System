import { BookOpen } from 'lucide-react';
import { inputClassName } from './profileFormUtils';

export function EducationDetailsSection({ data, onChange, fieldErrors }) {
  const err = (field) => fieldErrors[`educationDetails.${field}`];

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <div className="mb-5 flex items-center gap-2 border-b border-slate-100 pb-3">
        <BookOpen className="h-5 w-5 text-blue-700" />
        <div>
          <h2 className="text-base font-semibold text-slate-900">
            10th, 12th & Prior Education Details
          </h2>
          <p className="text-xs text-slate-500">
            Schooling percentages, passing years, diploma details (if applicable), and achievements.
          </p>
        </div>
      </div>

      {/* 10th Standard */}
      <div>
        <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">
          10th Standard (Secondary)
        </h3>
        <div className="mt-3 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div>
            <label className="block text-sm font-medium text-slate-700">10th School</label>
            <input
              type="text"
              value={data.tenthSchool}
              onChange={(e) => onChange('tenthSchool', e.target.value)}
              className={inputClassName(err('tenthSchool'))}
            />
            {err('tenthSchool') && (
              <p className="mt-1 text-xs text-red-600">{err('tenthSchool')}</p>
            )}
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700">10th Board</label>
            <input
              type="text"
              placeholder="CBSE / ICSE / State"
              value={data.tenthBoard}
              onChange={(e) => onChange('tenthBoard', e.target.value)}
              className={inputClassName(err('tenthBoard'))}
            />
            {err('tenthBoard') && (
              <p className="mt-1 text-xs text-red-600">{err('tenthBoard')}</p>
            )}
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700">10th Passing Year</label>
            <input
              type="number"
              min={1990}
              max={2100}
              value={data.tenthPassingYear}
              onChange={(e) => onChange('tenthPassingYear', e.target.value)}
              className={inputClassName(err('tenthPassingYear'))}
            />
            {err('tenthPassingYear') && (
              <p className="mt-1 text-xs text-red-600">{err('tenthPassingYear')}</p>
            )}
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700">10th Percentage</label>
            <input
              type="number"
              step="0.01"
              min={0}
              max={100}
              value={data.tenthPercentage}
              onChange={(e) => onChange('tenthPercentage', e.target.value)}
              className={inputClassName(err('tenthPercentage'))}
            />
            {err('tenthPercentage') && (
              <p className="mt-1 text-xs text-red-600">{err('tenthPercentage')}</p>
            )}
          </div>
        </div>
      </div>

      {/* 12th Standard */}
      <div className="mt-6 border-t border-slate-100 pt-5">
        <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">
          12th Standard (Senior Secondary)
        </h3>
        <div className="mt-3 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div>
            <label className="block text-sm font-medium text-slate-700">12th School</label>
            <input
              type="text"
              value={data.twelfthSchool}
              onChange={(e) => onChange('twelfthSchool', e.target.value)}
              className={inputClassName(err('twelfthSchool'))}
            />
            {err('twelfthSchool') && (
              <p className="mt-1 text-xs text-red-600">{err('twelfthSchool')}</p>
            )}
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700">12th Board</label>
            <input
              type="text"
              placeholder="CBSE / ISC / State"
              value={data.twelfthBoard}
              onChange={(e) => onChange('twelfthBoard', e.target.value)}
              className={inputClassName(err('twelfthBoard'))}
            />
            {err('twelfthBoard') && (
              <p className="mt-1 text-xs text-red-600">{err('twelfthBoard')}</p>
            )}
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700">12th Passing Year</label>
            <input
              type="number"
              min={1990}
              max={2100}
              value={data.twelfthPassingYear}
              onChange={(e) => onChange('twelfthPassingYear', e.target.value)}
              className={inputClassName(err('twelfthPassingYear'))}
            />
            {err('twelfthPassingYear') && (
              <p className="mt-1 text-xs text-red-600">{err('twelfthPassingYear')}</p>
            )}
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700">12th Percentage</label>
            <input
              type="number"
              step="0.01"
              min={0}
              max={100}
              value={data.twelfthPercentage}
              onChange={(e) => onChange('twelfthPercentage', e.target.value)}
              className={inputClassName(err('twelfthPercentage'))}
            />
            {err('twelfthPercentage') && (
              <p className="mt-1 text-xs text-red-600">{err('twelfthPercentage')}</p>
            )}
          </div>
        </div>
      </div>

      {/* Diploma & Additional Info */}
      <div className="mt-6 border-t border-slate-100 pt-5">
        <h3 className="text-xs font-semibold uppercase tracking-wide text-slate-500">
          Diploma & Additional Education Info (Optional)
        </h3>
        <div className="mt-3 grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
          <div>
            <label className="block text-sm font-medium text-slate-700">Diploma Institution</label>
            <input
              type="text"
              value={data.diplomaInstitution}
              onChange={(e) => onChange('diplomaInstitution', e.target.value)}
              className={inputClassName(err('diplomaInstitution'))}
            />
            {err('diplomaInstitution') && (
              <p className="mt-1 text-xs text-red-600">{err('diplomaInstitution')}</p>
            )}
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700">Diploma Branch</label>
            <input
              type="text"
              value={data.diplomaBranch}
              onChange={(e) => onChange('diplomaBranch', e.target.value)}
              className={inputClassName(err('diplomaBranch'))}
            />
            {err('diplomaBranch') && (
              <p className="mt-1 text-xs text-red-600">{err('diplomaBranch')}</p>
            )}
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700">Diploma Passing Year</label>
            <input
              type="number"
              min={1990}
              max={2100}
              value={data.diplomaPassingYear}
              onChange={(e) => onChange('diplomaPassingYear', e.target.value)}
              className={inputClassName(err('diplomaPassingYear'))}
            />
            {err('diplomaPassingYear') && (
              <p className="mt-1 text-xs text-red-600">{err('diplomaPassingYear')}</p>
            )}
          </div>
          <div>
            <label className="block text-sm font-medium text-slate-700">Diploma Percentage</label>
            <input
              type="number"
              step="0.01"
              min={0}
              max={100}
              value={data.diplomaPercentage}
              onChange={(e) => onChange('diplomaPercentage', e.target.value)}
              className={inputClassName(err('diplomaPercentage'))}
            />
            {err('diplomaPercentage') && (
              <p className="mt-1 text-xs text-red-600">{err('diplomaPercentage')}</p>
            )}
          </div>

          <div>
            <label className="block text-sm font-medium text-slate-700">Total Credits</label>
            <input
              type="number"
              step="0.01"
              min={0}
              max={1000}
              value={data.totalCredits}
              onChange={(e) => onChange('totalCredits', e.target.value)}
              className={inputClassName(err('totalCredits'))}
            />
            {err('totalCredits') && (
              <p className="mt-1 text-xs text-red-600">{err('totalCredits')}</p>
            )}
          </div>

          <div>
            <label className="block text-sm font-medium text-slate-700">Gap Years</label>
            <input
              type="number"
              min={0}
              max={10}
              value={data.gapYears}
              onChange={(e) => onChange('gapYears', e.target.value)}
              className={inputClassName(err('gapYears'))}
            />
            {err('gapYears') && <p className="mt-1 text-xs text-red-600">{err('gapYears')}</p>}
          </div>

          <div className="sm:col-span-2">
            <label className="block text-sm font-medium text-slate-700">Achievements</label>
            <input
              type="text"
              placeholder="Hackathons, scholarships, coding ranks..."
              value={data.achievements}
              onChange={(e) => onChange('achievements', e.target.value)}
              className={inputClassName(err('achievements'))}
            />
            {err('achievements') && (
              <p className="mt-1 text-xs text-red-600">{err('achievements')}</p>
            )}
          </div>
        </div>
      </div>
    </section>
  );
}
