import { Filter, RotateCcw, Info, AlertCircle } from 'lucide-react';

export function AnalyticsFilterBar({
  filters,
  validationErrors = {},
  branchOptions = [],
  graduationYearOptions = [],
  companyOptions = [],
  driveOptions = [],
  loading = false,
  isBranchAdmin = false,
  lockedBranchLabel = '',
  onChangeFilter,
  onApply,
  onReset,
}) {
  const filteredDrives = filters.companyId
    ? driveOptions.filter((d) => String(d.companyId) === String(filters.companyId))
    : driveOptions;

  return (
    <form
      onSubmit={onApply}
      className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm"
    >
      <div className="mb-4 flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-2">
          <Filter className="h-4 w-4 text-blue-700" />
          <h2 className="text-sm font-semibold text-slate-900">
            Analytics Filters (Backend-Supported Query Criteria)
          </h2>
        </div>
        <span className="text-xs text-slate-500">
          Applies to cohort, company funnel, packages, applications, and monthly trends
        </span>
      </div>

      <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3 xl:grid-cols-6">
        <div>
          <label className="block text-xs font-medium text-slate-600">
            Graduation Year
          </label>
          <select
            value={filters.graduationYear}
            onChange={(e) => onChangeFilter('graduationYear', e.target.value)}
            className={`mt-1 w-full rounded-lg border bg-white px-3 py-2 text-xs text-slate-900 focus:border-blue-600 focus:outline-none ${
              validationErrors.graduationYear ? 'border-red-400' : 'border-slate-300'
            }`}
          >
            <option value="">All Years</option>
            {graduationYearOptions.map((yr) => (
              <option key={yr} value={String(yr)}>
                {yr}
              </option>
            ))}
          </select>
          {validationErrors.graduationYear && (
            <p className="mt-1 text-[11px] text-red-600">
              {validationErrors.graduationYear}
            </p>
          )}
        </div>

        <div>
          <label className="block text-xs font-medium text-slate-600">
            Department / Branch
          </label>
          {isBranchAdmin ? (
            <div className="mt-1 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-xs font-semibold text-slate-700">
              {lockedBranchLabel || 'Assigned Branch'}
            </div>
          ) : (
            <select
              value={filters.branch}
              onChange={(e) => onChangeFilter('branch', e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
            >
              <option value="">All Branches</option>
              {branchOptions.map((branch) => (
                <option key={branch} value={branch}>
                  {branch}
                </option>
              ))}
            </select>
          )}
        </div>

        {!isBranchAdmin && (
          <div>
            <label className="block text-xs font-medium text-slate-600">Company</label>
            <select
              value={filters.companyId}
              onChange={(e) => onChangeFilter('companyId', e.target.value)}
              className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
            >
              <option value="">All Companies</option>
              {companyOptions.map((co) => (
                <option key={co.id} value={String(co.id)}>
                  {co.companyName}
                </option>
              ))}
            </select>
          </div>
        )}

        <div>
          <label className="block text-xs font-medium text-slate-600">
            Placement Drive
          </label>
          <select
            value={filters.driveId}
            onChange={(e) => onChangeFilter('driveId', e.target.value)}
            className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
          >
            <option value="">All Drives</option>
            {filteredDrives.map((drive) => (
              <option key={drive.id} value={String(drive.id)}>
                {drive.companyName} — {drive.jobTitle}
              </option>
            ))}
          </select>
        </div>

        <div>
          <label className="block text-xs font-medium text-slate-600">Date From</label>
          <input
            type="date"
            value={filters.dateFrom}
            onChange={(e) => onChangeFilter('dateFrom', e.target.value)}
            className={`mt-1 w-full rounded-lg border bg-white px-3 py-1.5 text-xs text-slate-900 focus:border-blue-600 focus:outline-none ${
              validationErrors.dateRange ? 'border-red-400' : 'border-slate-300'
            }`}
          />
        </div>

        <div>
          <label className="block text-xs font-medium text-slate-600">Date To</label>
          <input
            type="date"
            value={filters.dateTo}
            onChange={(e) => onChangeFilter('dateTo', e.target.value)}
            className={`mt-1 w-full rounded-lg border bg-white px-3 py-1.5 text-xs text-slate-900 focus:border-blue-600 focus:outline-none ${
              validationErrors.dateRange ? 'border-red-400' : 'border-slate-300'
            }`}
          />
        </div>
      </div>

      {validationErrors.dateRange && (
        <div className="mt-2.5 flex items-center gap-1.5 text-xs text-red-600">
          <AlertCircle className="h-3.5 w-3.5 shrink-0" />
          <span>{validationErrors.dateRange}</span>
        </div>
      )}

      <div className="mt-4 flex flex-col gap-3 border-t border-slate-100 pt-3.5 sm:flex-row sm:items-center sm:justify-between">
        <p className="flex items-start gap-1.5 text-[11px] text-slate-500">
          <Info className="mt-0.5 h-3.5 w-3.5 shrink-0 text-slate-400" />
          <span>
            Date range filters placement activity timestamps (applications, completed interviews,
            offer releases, and offer acceptances). Placement status breakdown (Placed, Unplaced,
            Opted Out) is shown directly below as a student status filter parameter is not exposed
            by the backend analytics filter.
          </span>
        </p>

        <div className="flex shrink-0 items-center gap-2 self-end sm:self-auto">
          <button
            type="button"
            disabled={loading}
            onClick={onReset}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            <RotateCcw className="h-3.5 w-3.5" />
            Reset
          </button>
          <button
            type="submit"
            disabled={loading}
            className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-50"
          >
            <Filter className="h-3.5 w-3.5" />
            Apply Filters
          </button>
        </div>
      </div>
    </form>
  );
}
