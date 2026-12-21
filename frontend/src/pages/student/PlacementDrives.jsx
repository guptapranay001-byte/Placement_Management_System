import { useCallback, useEffect, useMemo, useState } from 'react';
import {
  Search,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  AlertTriangle,
  Compass,
  Lock,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { placementService } from '../../services/placementService';
import { applicationService } from '../../services/applicationService';
import { parseApiError } from '../../utils/apiError';
import { fetchAllPages } from '../../utils/paginationUtils';
import { getBranchLabel } from '../../features/admin/branchAdminUtils';
import { DriveCard } from '../../features/placement/DriveCard';
import {
  EMPLOYMENT_TYPE_OPTIONS,
  WORK_MODE_OPTIONS,
  buildStudentOpenDriveListParams,
} from '../../features/placement/driveFormatters';

const PAGE_SIZE = 8;

const INITIAL_FILTERS = {
  search: '',
  location: '',
  workMode: '',
  employmentType: '',
  graduationYear: '',
};

export default function PlacementDrives() {
  const { branch } = useAuth();
  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pagedDrives, setPagedDrives] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });
  const [appliedDriveMap, setAppliedDriveMap] = useState({});

  const loadDrives = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = buildStudentOpenDriveListParams({
      page,
      size: PAGE_SIZE,
      filters: appliedFilters,
    });

    const [drivesRes, appsRes] = await Promise.allSettled([
      placementService.getOpenDrives(params),
      fetchAllPages((pageParams) => applicationService.getMyApplications(pageParams)),
    ]);

    if (drivesRes.status === 'fulfilled') {
      setPagedDrives(
        drivesRes.value || {
          content: [],
          page: 0,
          size: PAGE_SIZE,
          totalElements: 0,
          totalPages: 0,
          last: true,
        }
      );
    } else {
      const parsed = parseApiError(drivesRes.reason, 'Unable to load open placement drives');
      setError(parsed.message);
      setPagedDrives((prev) => ({ ...prev, content: [] }));
    }

    if (appsRes.status === 'fulfilled') {
      const map = {};
      for (const app of appsRes.value || []) {
        map[app.driveId] = app.status;
      }
      setAppliedDriveMap(map);
    }

    setLoading(false);
  }, [appliedFilters, page]);

  useEffect(() => {
    loadDrives();
  }, [loadDrives]);

  const visibleDrives = useMemo(() => {
    const drives = pagedDrives.content || [];
    const locTerm = appliedFilters.location.trim().toLowerCase();
    if (!locTerm || !appliedFilters.search.trim()) {
      return drives;
    }
    // When both Search and Location are filled simultaneously, refine returned results by location
    return drives.filter((d) => (d.jobLocation || '').toLowerCase().includes(locTerm));
  }, [pagedDrives.content, appliedFilters.location, appliedFilters.search]);

  const handleApplyFilters = (e) => {
    e.preventDefault();
    setPage(0);
    setAppliedFilters({ ...filters });
  };

  const handleResetFilters = () => {
    setFilters(INITIAL_FILTERS);
    setAppliedFilters(INITIAL_FILTERS);
    setPage(0);
  };

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-2 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <Compass className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Open Placement Drives
              </h1>
              {branch && (
                <span
                  data-testid="student-branch-badge"
                  className="inline-flex items-center gap-1 rounded-full border border-indigo-200 bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-800"
                >
                  <Lock className="h-3 w-3" />
                  Branch: {getBranchLabel(branch)}
                </span>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Browse currently active hiring drives, filter opportunities, check eligibility, and apply.
            </p>
          </div>
          {!loading && (
            <span className="inline-flex w-fit items-center rounded-full bg-blue-50 px-3 py-1 text-xs font-semibold text-blue-700">
              {pagedDrives.totalElements || 0} open drive{pagedDrives.totalElements === 1 ? '' : 's'}
            </span>
          )}
        </div>

        {/* Search & Filters */}
        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-6">
            <div className="lg:col-span-2">
              <label className="block text-xs font-medium text-slate-600">
                Search Role or Company
              </label>
              <div className="relative mt-1">
                <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
                <input
                  type="text"
                  placeholder="Title, company, or location..."
                  value={filters.search}
                  onChange={(e) => setFilters((prev) => ({ ...prev, search: e.target.value }))}
                  className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Location</label>
              <input
                type="text"
                placeholder="e.g. Bengaluru"
                value={filters.location}
                onChange={(e) => setFilters((prev) => ({ ...prev, location: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">
                Assigned Branch
              </label>
              <div
                aria-readonly="true"
                className="mt-1 flex items-center gap-1.5 rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-sm font-medium text-slate-700"
              >
                <Lock className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                <span>{branch || 'Assigned Branch'}</span>
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Employment Type</label>
              <select
                value={filters.employmentType}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, employmentType: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Types</option>
                {EMPLOYMENT_TYPE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Work Mode</label>
              <select
                value={filters.workMode}
                onChange={(e) => setFilters((prev) => ({ ...prev, workMode: e.target.value }))}
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                <option value="">All Modes</option>
                {WORK_MODE_OPTIONS.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="mt-3 flex flex-wrap items-center justify-between gap-3">
            <div className="flex items-center gap-2">
              <label className="text-xs font-medium text-slate-600">Batch Year:</label>
              <input
                type="number"
                min={2000}
                max={2100}
                placeholder="e.g. 2027"
                value={filters.graduationYear}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, graduationYear: e.target.value }))
                }
                className="w-28 rounded-lg border border-slate-300 px-2.5 py-1.5 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div className="flex items-center gap-2">
              <button
                type="button"
                onClick={handleResetFilters}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Reset
              </button>
              <button
                type="submit"
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
              >
                <Filter className="h-3.5 w-3.5" />
                Apply Filters
              </button>
            </div>
          </div>
        </form>
      </header>

      {error && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={loadDrives}
            className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
          >
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
          {[1, 2, 3, 4].map((i) => (
            <div
              key={i}
              className="h-56 animate-pulse rounded-xl border border-slate-200 bg-white p-5"
            />
          ))}
        </div>
      ) : visibleDrives.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <Compass className="mx-auto h-8 w-8 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">No Matching Open Drives</h2>
          <p className="mt-1 text-sm text-slate-600">
            No currently open placement drives matched your criteria.
          </p>
          <button
            type="button"
            onClick={handleResetFilters}
            className="mt-4 rounded-lg border border-slate-300 px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
          >
            Clear All Filters
          </button>
        </div>
      ) : (
        <>
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            {visibleDrives.map((drive) => (
              <DriveCard
                key={drive.id}
                drive={drive}
                appliedStatus={appliedDriveMap[drive.id]}
              />
            ))}
          </div>

          {pagedDrives.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedDrives.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedDrives.totalPages}</strong> (
                {pagedDrives.totalElements} drives)
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={page === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Previous
                </button>
                <button
                  type="button"
                  disabled={pagedDrives.last}
                  onClick={() => setPage((p) => p + 1)}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          )}
        </>
      )}
    </div>
  );
}
