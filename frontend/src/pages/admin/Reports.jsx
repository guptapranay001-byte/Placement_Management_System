import { useCallback, useEffect, useState } from 'react';
import {
  BarChart3,
  Building2,
  Award,
  FileText,
  TrendingUp,
  Users,
  RefreshCw,
  Download,
  ChevronLeft,
  ChevronRight,
  CheckCircle2,
  Percent,
  GraduationCap,
} from 'lucide-react';
import { analyticsService } from '../../services/analyticsService';
import { dashboardService } from '../../services/dashboardService';
import { companyService } from '../../services/companyService';
import { placementService } from '../../services/placementService';
import { useAuth } from '../../hooks/useAuth';
import { parseApiError } from '../../utils/apiError';
import { fetchAllPages } from '../../utils/paginationUtils';
import { canViewCompanyDirectoryRole, isSuperAdminRole } from '../../utils/roleRoutes';
import { getBranchLabel } from '../../features/admin/branchAdminUtils';
import { AnalyticsFilterBar } from '../../features/analytics/AnalyticsFilterBar';
import {
  AnalyticsKpiCard,
  AnalyticsSectionCard,
  DonutChart,
  VerticalBarChart,
  MultiSeriesLineChart,
  EmptyOrUnavailableState,
} from '../../features/analytics/AnalyticsCharts';
import {
  COMPANY_SORT_OPTIONS,
  INITIAL_ANALYTICS_FILTERS,
  buildAnalyticsQueryParams,
  validateAnalyticsFilterForm,
  hasActiveAnalyticsFilter,
  formatCount,
  formatPercentage,
  calculateRatioPercentage,
  formatLpa,
  buildAnalyticsReportCsv,
  downloadCsvFile,
} from '../../features/analytics/analyticsUtils';

const COMPANY_PAGE_SIZE = 10;

const TREND_SERIES = [
  { key: 'applicationsReceived', label: 'Applications Received', color: '#2563eb' },
  { key: 'interviewsConducted', label: 'Completed Interviews', color: '#7c3aed' },
  { key: 'offersIssued', label: 'Offers Issued', color: '#d97706' },
  { key: 'offersAccepted', label: 'Offers Accepted', color: '#059669' },
  { key: 'studentsPlaced', label: 'Students Placed', color: '#0f766e' },
];

export default function Reports() {
  const { user } = useAuth();
  const isSuperAdmin = isSuperAdminRole(user?.role);
  const canViewCompanies = canViewCompanyDirectoryRole(user?.role);
  const assignedBranchLabel = user?.branch ? getBranchLabel(user.branch) : 'Assigned Branch';

  // Reference dropdown options loaded once on mount
  const [branchOptions, setBranchOptions] = useState([]);
  const [graduationYearOptions, setGraduationYearOptions] = useState([]);
  const [companyOptions, setCompanyOptions] = useState([]);
  const [driveOptions, setDriveOptions] = useState([]);

  // Filter form state
  const [filters, setFilters] = useState(INITIAL_ANALYTICS_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_ANALYTICS_FILTERS);
  const [filterErrors, setFilterErrors] = useState({});

  // Company funnel table pagination & sort
  const [companyPage, setCompanyPage] = useState(0);
  const [companySort, setCompanySort] = useState('companyName,asc');

  // Section datasets, loading, and errors (per-endpoint isolation)
  const [placementState, setPlacementState] = useState({
    data: null,
    loading: true,
    error: '',
  });
  const [companyState, setCompanyState] = useState({
    data: { content: [], page: 0, size: COMPANY_PAGE_SIZE, totalElements: 0, totalPages: 0, last: true },
    loading: true,
    error: '',
  });
  const [dashboardSummary, setDashboardSummary] = useState({
    data: null,
    error: '',
  });
  const [packageState, setPackageState] = useState({
    data: null,
    loading: true,
    error: '',
  });
  const [applicationState, setApplicationState] = useState({
    data: null,
    loading: true,
    error: '',
  });
  const [trendState, setTrendState] = useState({
    data: null,
    loading: true,
    error: '',
  });

  const [exportingCsv, setExportingCsv] = useState(false);
  const [exportFeedback, setExportFeedback] = useState('');

  const loadAdminSummary = useCallback(async () => {
    if (!isSuperAdmin) {
      setDashboardSummary({ data: null, error: '' });
      return;
    }
    try {
      const dashData = await dashboardService.getAdminDashboard();
      setDashboardSummary({ data: dashData, error: '' });
    } catch (err) {
      setDashboardSummary({
        data: null,
        error: parseApiError(err, 'Partner verification summary unavailable').message,
      });
    }
  }, [isSuperAdmin]);

  // Populate reference dropdown lists and unfiltered admin verification summary once on mount
  useEffect(() => {
    loadAdminSummary();
    const companiesPromise = canViewCompanies
      ? fetchAllPages((pageParams) => companyService.listCompanies(pageParams))
      : Promise.resolve([]);
    Promise.allSettled([
      companiesPromise,
      fetchAllPages((pageParams) => placementService.getDrives(pageParams)),
    ]).then(([coRes, drRes]) => {
      if (coRes.status === 'fulfilled') {
        const rows = coRes.value || [];
        setCompanyOptions(
          [...rows].sort((a, b) => (a.companyName || '').localeCompare(b.companyName || ''))
        );
      }
      if (drRes.status === 'fulfilled') {
        setDriveOptions(drRes.value || []);
      }
    });
  }, [canViewCompanies, loadAdminSummary]);

  const loadAnalyticsSections = useCallback(
    async (activeFilterObj) => {
      const scopedFilter = isSuperAdmin
        ? activeFilterObj
        : { ...activeFilterObj, branch: '', companyId: '' };
      const queryParams = buildAnalyticsQueryParams(scopedFilter);

      setPlacementState((prev) => ({ ...prev, loading: true, error: '' }));
      setPackageState((prev) => ({ ...prev, loading: true, error: '' }));
      setApplicationState((prev) => ({ ...prev, loading: true, error: '' }));
      setTrendState((prev) => ({ ...prev, loading: true, error: '' }));

      const [placementRes, pkgRes, appRes, trendRes] = await Promise.allSettled([
        analyticsService.getPlacementAnalytics(queryParams),
        analyticsService.getPackageAnalytics(queryParams),
        analyticsService.getApplicationAnalytics(queryParams),
        analyticsService.getRecruitmentTrends(queryParams),
      ]);

      if (placementRes.status === 'fulfilled') {
        const payload = placementRes.value;
        setPlacementState({ data: payload, loading: false, error: '' });

        // Cache unfiltered cohort branches & graduation years if not yet seeded
        if (!hasActiveAnalyticsFilter(activeFilterObj)) {
          const branches = (payload?.branchWisePlacement || [])
            .map((b) => b.branch)
            .filter(Boolean);
          const years = (payload?.graduationYearWisePlacement || [])
            .map((y) => y.graduationYear)
            .filter((y) => y !== null && y !== undefined)
            .sort((a, b) => b - a);
          if (branches.length > 0) setBranchOptions(branches);
          if (years.length > 0) setGraduationYearOptions(years);
        }
      } else {
        setPlacementState({
          data: null,
          loading: false,
          error: parseApiError(placementRes.reason, 'Failed to fetch placement analytics').message,
        });
      }

      if (pkgRes.status === 'fulfilled') {
        setPackageState({ data: pkgRes.value, loading: false, error: '' });
      } else {
        setPackageState({
          data: null,
          loading: false,
          error: parseApiError(pkgRes.reason, 'Failed to fetch package analytics').message,
        });
      }

      if (appRes.status === 'fulfilled') {
        setApplicationState({ data: appRes.value, loading: false, error: '' });
      } else {
        setApplicationState({
          data: null,
          loading: false,
          error: parseApiError(appRes.reason, 'Failed to fetch application analytics').message,
        });
      }

      if (trendRes.status === 'fulfilled') {
        setTrendState({ data: trendRes.value, loading: false, error: '' });
      } else {
        setTrendState({
          data: null,
          loading: false,
          error: parseApiError(trendRes.reason, 'Failed to fetch recruitment trends').message,
        });
      }
    },
    [isSuperAdmin]
  );

  const loadCompanySection = useCallback(async (activeFilterObj, pageNum, sortStr) => {
    const scopedFilter = isSuperAdmin
      ? activeFilterObj
      : { ...activeFilterObj, branch: '', companyId: '' };
    const queryParams = buildAnalyticsQueryParams(scopedFilter);
    setCompanyState((prev) => ({ ...prev, loading: true, error: '' }));

    try {
      const response = await analyticsService.getCompanyAnalytics({
        ...queryParams,
        page: pageNum,
        size: COMPANY_PAGE_SIZE,
        sort: sortStr,
      });
      setCompanyState({
        data: response || {
          content: [],
          page: pageNum,
          size: COMPANY_PAGE_SIZE,
          totalElements: 0,
          totalPages: 0,
          last: true,
        },
        loading: false,
        error: '',
      });
    } catch (err) {
      setCompanyState((prev) => ({
        ...prev,
        loading: false,
        error: parseApiError(err, 'Failed to fetch company analytics').message,
      }));
    }
  }, [isSuperAdmin]);

  useEffect(() => {
    loadAnalyticsSections(appliedFilters);
  }, [appliedFilters, loadAnalyticsSections]);

  useEffect(() => {
    loadCompanySection(appliedFilters, companyPage, companySort);
  }, [appliedFilters, companyPage, companySort, loadCompanySection]);

  const handleFilterChange = (field, value) => {
    setFilters((prev) => {
      const next = { ...prev, [field]: value };
      if (field === 'companyId' && prev.driveId) {
        const selectedDrive = driveOptions.find((d) => String(d.id) === String(prev.driveId));
        if (value && selectedDrive && String(selectedDrive.companyId) !== String(value)) {
          next.driveId = '';
        }
      }
      return next;
    });
    setFilterErrors((prev) => {
      const next = { ...prev };
      if (field === 'graduationYear') delete next.graduationYear;
      if (field === 'dateFrom' || field === 'dateTo') delete next.dateRange;
      return next;
    });
  };

  const handleApplyFilters = (e) => {
    e.preventDefault();
    const errs = validateAnalyticsFilterForm(filters);
    if (Object.keys(errs).length > 0) {
      setFilterErrors(errs);
      return;
    }
    setFilterErrors({});
    setCompanyPage(0);
    setAppliedFilters({ ...filters });
  };

  const handleResetFilters = () => {
    setFilterErrors({});
    setFilters(INITIAL_ANALYTICS_FILTERS);
    setCompanyPage(0);
    setAppliedFilters(INITIAL_ANALYTICS_FILTERS);
  };

  const handleRefreshAll = () => {
    setExportFeedback('');
    loadAdminSummary();
    loadAnalyticsSections(appliedFilters);
    loadCompanySection(appliedFilters, companyPage, companySort);
  };

  const handleExportFullCsv = async () => {
    setExportingCsv(true);
    setExportFeedback('');
    try {
      let allCompanyRows = companyState.data?.content || [];
      const totalCompanies = companyState.data?.totalElements ?? allCompanyRows.length;
      if (totalCompanies > allCompanyRows.length) {
        try {
          const scopedFilter = isSuperAdmin
            ? appliedFilters
            : { ...appliedFilters, branch: '', companyId: '' };
          const queryParams = buildAnalyticsQueryParams(scopedFilter);
          allCompanyRows = await fetchAllPages(
            (pageParams) => analyticsService.getCompanyAnalytics(pageParams),
            { ...queryParams, sort: companySort }
          );
        } catch {
          // Fall back cleanly to currently loaded company rows
        }
      }

      const csv = buildAnalyticsReportCsv({
        filters: appliedFilters,
        placement: placementState.data,
        dashboard: dashboardSummary.data,
        companyAnalyticsRows: allCompanyRows,
        packages: packageState.data,
        applications: applicationState.data,
        trends: trendState.data?.monthlyTrends || [],
      });

      const dateTag = new Date().toISOString().slice(0, 10);
      const filename = `placement-analytics-report-${dateTag}.csv`;
      downloadCsvFile(csv, filename);
      setExportFeedback(`Downloaded ${filename} using currently filtered analytics data.`);
    } finally {
      setExportingCsv(false);
    }
  };

  const anyLoading =
    placementState.loading ||
    companyState.loading ||
    packageState.loading ||
    applicationState.loading ||
    trendState.loading;

  const hasAnyData = Boolean(
    placementState.data ||
      companyState.data?.content?.length ||
      packageState.data ||
      applicationState.data ||
      trendState.data?.monthlyTrends?.length
  );

  // Derived visual datasets
  const placement = placementState.data;
  const branchStats = placement?.branchWisePlacement || [];
  const yearStats = placement?.graduationYearWisePlacement || [];

  const companyPaged = companyState.data;
  const companyRows = companyPaged?.content || [];
  const companyVerificationStats = dashboardSummary.data?.companyStatistics || null;

  const pkg = packageState.data;
  const ctcDistribution = pkg?.ctcDistribution || [];

  const apps = applicationState.data;
  const appBranches = apps?.branchBreakdown || [];
  const appCompanies = apps?.companyBreakdown || [];

  const monthlyTrends = trendState.data?.monthlyTrends || [];

  const filtersActive = hasActiveAnalyticsFilter(appliedFilters);

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      {/* Header & Global Controls */}
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
              Admin Analytics & Reporting
            </p>
            <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
              {isSuperAdmin
                ? 'Placement Reports & Recruitment Insights'
                : `Branch Placement Reports — ${assignedBranchLabel}`}
            </h1>
            <p className="mt-1 text-sm text-slate-600">
              {isSuperAdmin
                ? 'Cohort placement ratios, company hiring funnels, compensation bands, application outcomes, and monthly recruitment timelines powered live by backend analytics.'
                : `Cohort placement ratios, company hiring funnels, compensation bands, application outcomes, and monthly recruitment timelines scoped exclusively to ${assignedBranchLabel}.`}
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            <button
              type="button"
              onClick={handleRefreshAll}
              disabled={anyLoading}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
            >
              <RefreshCw className={`h-3.5 w-3.5 ${anyLoading ? 'animate-spin' : ''}`} />
              Refresh Data
            </button>
            <button
              type="button"
              onClick={handleExportFullCsv}
              disabled={anyLoading || exportingCsv || !hasAnyData}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-50"
            >
              <Download className="h-3.5 w-3.5" />
              {exportingCsv ? 'Generating CSV...' : 'Export CSV Report'}
            </button>
          </div>
        </div>

        {/* Section Jump Links */}
        <nav
          aria-label="Analytics sections"
          className="mt-5 flex flex-wrap gap-2 border-t border-slate-100 pt-4 text-xs"
        >
          {[
            ['#placement-overview', 'Placement Overview'],
            ['#company-analytics', 'Company Funnel'],
            ['#package-analytics', 'Package Distribution'],
            ['#application-analytics', 'Application Outcomes'],
            ['#recruitment-trends', 'Monthly Trends'],
          ].map(([href, label]) => (
            <a
              key={href}
              href={href}
              className="rounded-full border border-slate-200 bg-slate-50 px-3 py-1 font-medium text-slate-700 hover:border-blue-300 hover:bg-blue-50 hover:text-blue-800"
            >
              {label}
            </a>
          ))}
        </nav>
      </header>

      {exportFeedback && (
        <div className="flex items-center justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-xs text-emerald-800">
          <span className="flex items-center gap-2 font-medium">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
            {exportFeedback}
          </span>
          <button
            type="button"
            onClick={() => setExportFeedback('')}
            className="font-semibold text-emerald-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {/* Filter Bar */}
      <AnalyticsFilterBar
        filters={filters}
        validationErrors={filterErrors}
        branchOptions={branchOptions}
        graduationYearOptions={graduationYearOptions}
        companyOptions={companyOptions}
        driveOptions={driveOptions}
        loading={anyLoading}
        isBranchAdmin={!isSuperAdmin}
        lockedBranchLabel={assignedBranchLabel}
        onChangeFilter={handleFilterChange}
        onApply={handleApplyFilters}
        onReset={handleResetFilters}
      />

      {/* A. PLACEMENT OVERVIEW */}
      <AnalyticsSectionCard
        id="placement-overview"
        icon={GraduationCap}
        iconColor="text-blue-700"
        title="A. Placement Overview"
        subtitle={
          appliedFilters.companyId ||
          appliedFilters.driveId ||
          appliedFilters.dateFrom ||
          appliedFilters.dateTo
            ? 'Placement outcomes scoped to students with matching applications, interviews, or offers under the active company, drive, and date filters.'
            : 'Registered, eligible, placed, unplaced, and opted-out breakdown across branches and graduation years.'
        }
        rightSlot={
          placement && (
            <span className="rounded-full bg-blue-50 px-3 py-1 text-xs font-semibold text-blue-800">
              {formatPercentage(placement.overallPlacementPercentage)} Overall Placed
            </span>
          )
        }
        loading={placementState.loading}
        error={placementState.error}
        onRetry={() => loadAnalyticsSections(appliedFilters)}
      >
        <div className="space-y-6">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <AnalyticsKpiCard
              title="Registered Students"
              value={formatCount(placement?.totalRegisteredStudents)}
              subtitle={`${formatCount(placement?.totalEligibleStudents)} eligible for placement`}
              icon={Users}
              accent="bg-blue-50 text-blue-700 border-blue-200"
            />
            <AnalyticsKpiCard
              title="Placed Students"
              value={formatCount(placement?.placedStudents)}
              subtitle={`Out of ${formatCount(placement?.totalEligibleStudents)} eligible students`}
              icon={CheckCircle2}
              accent="bg-emerald-50 text-emerald-700 border-emerald-200"
            />
            <AnalyticsKpiCard
              title="Unplaced Eligible Pool"
              value={formatCount(placement?.unplacedStudents)}
              subtitle={`${formatCount(placement?.optedOutStudents)} opted out of placements`}
              icon={BarChart3}
              accent="bg-amber-50 text-amber-700 border-amber-200"
            />
            <AnalyticsKpiCard
              title="Placement Rate"
              value={formatPercentage(placement?.overallPlacementPercentage)}
              subtitle="Placed / Eligible student ratio"
              icon={Percent}
              accent="bg-indigo-50 text-indigo-700 border-indigo-200"
            />
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <DonutChart
              title="Student Placement Status Breakdown"
              centerLabel="Registered"
              centerValue={formatCount(placement?.totalRegisteredStudents)}
              emptyMessage="No registered student records matched these cohort filters."
              segments={[
                {
                  key: 'placed',
                  label: 'Placed',
                  value: placement?.placedStudents ?? 0,
                  color: '#059669',
                },
                {
                  key: 'unplaced',
                  label: 'Unplaced',
                  value: placement?.unplacedStudents ?? 0,
                  color: '#2563eb',
                },
                {
                  key: 'optedOut',
                  label: 'Opted Out',
                  value: placement?.optedOutStudents ?? 0,
                  color: '#94a3b8',
                },
              ]}
            />

            <VerticalBarChart
              title="Graduation Year Placement Cohort"
              subtitle="Eligible vs Placed vs Unplaced students by graduation year"
              emptyMessage="No graduation year cohort statistics available."
              categories={yearStats.map((y) => ({
                key: String(y.graduationYear ?? 'NA'),
                label: y.graduationYear ? `Batch ${y.graduationYear}` : 'Unspecified',
                sublabel: formatPercentage(y.placementPercentage),
                badgeText: `${formatPercentage(y.placementPercentage)} placed`,
                values: {
                  eligible: y.eligibleStudents ?? 0,
                  placed: y.placedStudents ?? 0,
                  unplaced: y.unplacedStudents ?? 0,
                },
              }))}
              series={[
                { key: 'eligible', label: 'Eligible', color: '#94a3b8' },
                { key: 'placed', label: 'Placed', color: '#059669' },
                { key: 'unplaced', label: 'Unplaced', color: '#3b82f6' },
              ]}
            />
          </div>

          <VerticalBarChart
            title="Branch-Wise Placement Comparison"
            subtitle="Complete branch comparison across eligible, placed, and unplaced pools"
            emptyMessage="No branch-wise student data found for the current filters."
            categories={branchStats.map((b) => ({
              key: b.branch || 'Unspecified',
              label: b.branch || 'Unspecified',
              sublabel: formatPercentage(b.placementPercentage),
              badgeText: `${formatPercentage(b.placementPercentage)} rate`,
              values: {
                eligible: b.eligibleStudents ?? 0,
                placed: b.placedStudents ?? 0,
                unplaced: b.unplacedStudents ?? 0,
              },
            }))}
            series={[
              { key: 'eligible', label: 'Eligible Students', color: '#64748b' },
              { key: 'placed', label: 'Placed Students', color: '#059669' },
              { key: 'unplaced', label: 'Unplaced Students', color: '#2563eb' },
            ]}
          />

          {branchStats.length > 0 && (
            <div className="overflow-x-auto rounded-xl border border-slate-200">
              <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                <thead className="bg-slate-50 font-semibold text-slate-700">
                  <tr>
                    <th className="px-4 py-3">Branch</th>
                    <th className="px-4 py-3 text-right">Total</th>
                    <th className="px-4 py-3 text-right">Eligible</th>
                    <th className="px-4 py-3 text-right">Placed</th>
                    <th className="px-4 py-3 text-right">Unplaced</th>
                    <th className="px-4 py-3 text-right">Opted Out</th>
                    <th className="px-4 py-3 text-right">Placement %</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {branchStats.map((row) => (
                    <tr key={row.branch || 'unspecified'} className="hover:bg-slate-50/70">
                      <td className="px-4 py-2.5 font-semibold text-slate-900">
                        {row.branch || 'Unspecified'}
                      </td>
                      <td className="px-4 py-2.5 text-right text-slate-700">
                        {formatCount(row.totalStudents)}
                      </td>
                      <td className="px-4 py-2.5 text-right text-slate-700">
                        {formatCount(row.eligibleStudents)}
                      </td>
                      <td className="px-4 py-2.5 text-right font-semibold text-emerald-700">
                        {formatCount(row.placedStudents)}
                      </td>
                      <td className="px-4 py-2.5 text-right text-slate-700">
                        {formatCount(row.unplacedStudents)}
                      </td>
                      <td className="px-4 py-2.5 text-right text-slate-500">
                        {formatCount(row.optedOutStudents)}
                      </td>
                      <td className="px-4 py-2.5 text-right font-semibold text-blue-700">
                        {formatPercentage(row.placementPercentage)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </AnalyticsSectionCard>

      {/* B. COMPANY ANALYTICS */}
      <AnalyticsSectionCard
        id="company-analytics"
        icon={Building2}
        iconColor="text-indigo-700"
        title="B. Company Analytics & Hiring Funnel"
        subtitle="Partner verification standing and paginated per-company recruitment funnel conversion metrics."
        rightSlot={
          <div className="flex items-center gap-2">
            <label htmlFor="company-sort-select" className="text-xs font-medium text-slate-600">
              Sort:
            </label>
            <select
              id="company-sort-select"
              value={companySort}
              onChange={(e) => {
                setCompanyPage(0);
                setCompanySort(e.target.value);
              }}
              className="rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs text-slate-800 focus:border-blue-600 focus:outline-none"
            >
              {COMPANY_SORT_OPTIONS.map((opt) => (
                <option key={opt.value} value={opt.value}>
                  {opt.label}
                </option>
              ))}
            </select>
          </div>
        }
        loading={companyState.loading}
        error={companyState.error}
        onRetry={() => loadCompanySection(appliedFilters, companyPage, companySort)}
      >
        <div className="space-y-6">
          <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
            <div className="space-y-3 lg:col-span-1">
              {companyVerificationStats ? (
                <>
                  <DonutChart
                    title="Partner Verification Status"
                    centerLabel={filtersActive ? 'System Total' : 'Total Companies'}
                    centerValue={formatCount(companyVerificationStats.totalCompanies)}
                    emptyMessage="No partner companies registered."
                    segments={[
                      {
                        key: 'verified',
                        label: 'Verified',
                        value: companyVerificationStats.verifiedCompanies ?? 0,
                        color: '#059669',
                      },
                      {
                        key: 'pending',
                        label: 'Pending Verification',
                        value: companyVerificationStats.pendingVerificationCompanies ?? 0,
                        color: '#d97706',
                      },
                      {
                        key: 'rejected',
                        label: 'Rejected',
                        value: companyVerificationStats.rejectedCompanies ?? 0,
                        color: '#dc2626',
                      },
                    ]}
                  />
                  {filtersActive && (
                    <p className="rounded-lg border border-slate-200 bg-slate-50 px-3 py-2 text-[11px] text-slate-600">
                      Verification counts reflect overall registered companies from `/dashboard/admin`.
                      The funnel chart and table alongside reflect active filters.
                    </p>
                  )}
                </>
              ) : (
                <EmptyOrUnavailableState
                  variant="unavailable"
                  title={
                    isSuperAdmin
                      ? 'Verification Counts Unavailable'
                      : 'Global Verification Totals Restricted'
                  }
                  message={
                    isSuperAdmin
                      ? dashboardSummary.error ||
                        'Unable to retrieve partner verification totals from dashboard summary.'
                      : 'Global company verification totals are available to Super Admin only.'
                  }
                />
              )}
            </div>

            <div className="lg:col-span-2">
              <VerticalBarChart
                title="Company Recruitment Funnel (Current Page)"
                subtitle="Applications received, shortlisted, selected, and offers accepted per company"
                emptyMessage="No company funnel analytics matched your current filter criteria."
                categories={companyRows.map((c) => ({
                  key: String(c.companyId),
                  label: c.companyName,
                  sublabel: formatPercentage(c.hiringConversionRate),
                  badgeText: `${formatPercentage(c.hiringConversionRate)} conversion`,
                  values: {
                    applicationsReceived: c.applicationsReceived ?? 0,
                    shortlistedCandidates: c.shortlistedCandidates ?? 0,
                    selectedCandidates: c.selectedCandidates ?? 0,
                    offersAccepted: c.offersAccepted ?? 0,
                  },
                }))}
                series={[
                  { key: 'applicationsReceived', label: 'Applications', color: '#2563eb' },
                  { key: 'shortlistedCandidates', label: 'Shortlisted', color: '#7c3aed' },
                  { key: 'selectedCandidates', label: 'Selected', color: '#d97706' },
                  { key: 'offersAccepted', label: 'Offers Accepted', color: '#059669' },
                ]}
              />
            </div>
          </div>

          {companyRows.length === 0 ? (
            <EmptyOrUnavailableState
              title="No Company Analytics Records"
              message="No companies matched the selected filters."
            />
          ) : (
            <div className="space-y-3">
              <div className="overflow-x-auto rounded-xl border border-slate-200">
                <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                  <thead className="bg-slate-50 font-semibold text-slate-700">
                    <tr>
                      <th className="px-4 py-3">Company</th>
                      <th className="px-4 py-3 text-right">Applications</th>
                      <th className="px-4 py-3 text-right">Shortlisted</th>
                      <th className="px-4 py-3 text-right">Selected</th>
                      <th className="px-4 py-3 text-right">Offers Issued</th>
                      <th className="px-4 py-3 text-right">Offers Accepted</th>
                      <th className="px-4 py-3 text-right">Hiring Conversion %</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 bg-white">
                    {companyRows.map((c) => (
                      <tr key={c.companyId} className="hover:bg-slate-50/70">
                        <td className="px-4 py-2.5 font-semibold text-slate-900">
                          {c.companyName}
                        </td>
                        <td className="px-4 py-2.5 text-right text-slate-700">
                          {formatCount(c.applicationsReceived)}
                        </td>
                        <td className="px-4 py-2.5 text-right text-purple-700">
                          {formatCount(c.shortlistedCandidates)}
                        </td>
                        <td className="px-4 py-2.5 text-right text-amber-700">
                          {formatCount(c.selectedCandidates)}
                        </td>
                        <td className="px-4 py-2.5 text-right text-slate-700">
                          {formatCount(c.offersIssued)}
                        </td>
                        <td className="px-4 py-2.5 text-right font-semibold text-emerald-700">
                          {formatCount(c.offersAccepted)}
                        </td>
                        <td className="px-4 py-2.5 text-right font-semibold text-blue-700">
                          {formatPercentage(c.hiringConversionRate)}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>

              {companyPaged?.totalPages > 1 && (
                <div className="flex items-center justify-between text-xs text-slate-600">
                  <span>
                    Page {(companyPaged.page ?? 0) + 1} of {companyPaged.totalPages} ·{' '}
                    {formatCount(companyPaged.totalElements)} companies
                  </span>
                  <div className="flex items-center gap-2">
                    <button
                      type="button"
                      disabled={(companyPaged.page ?? 0) === 0}
                      onClick={() => setCompanyPage((p) => Math.max(0, p - 1))}
                      className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                    >
                      <ChevronLeft className="h-3.5 w-3.5" />
                      Prev
                    </button>
                    <button
                      type="button"
                      disabled={Boolean(companyPaged.last)}
                      onClick={() => setCompanyPage((p) => p + 1)}
                      className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-40"
                    >
                      Next
                      <ChevronRight className="h-3.5 w-3.5" />
                    </button>
                  </div>
                </div>
              )}
            </div>
          )}
        </div>
      </AnalyticsSectionCard>

      {/* C. PACKAGE ANALYTICS */}
      <AnalyticsSectionCard
        id="package-analytics"
        icon={Award}
        iconColor="text-emerald-700"
        title="C. Package Analytics (CTC in LPA)"
        subtitle="Accepted-offer CTC distribution, median/average benchmarks, and salary band shares using each student's highest accepted offer."
        rightSlot={
          pkg && (
            <span className="rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-800">
              {formatCount(pkg.placedStudentsWithPackageCount)} placed students ·{' '}
              {formatCount(pkg.acceptedOffersCount)} accepted offers
            </span>
          )
        }
        loading={packageState.loading}
        error={packageState.error}
        onRetry={() => loadAnalyticsSections(appliedFilters)}
      >
        <div className="space-y-6">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <AnalyticsKpiCard
              title="Highest Package"
              value={formatLpa(pkg?.highestCtcLpa)}
              subtitle="Peak accepted offer CTC"
              icon={Award}
              accent="bg-emerald-50 text-emerald-700 border-emerald-200"
            />
            <AnalyticsKpiCard
              title="Median Package"
              value={formatLpa(pkg?.medianCtcLpa)}
              subtitle="50th percentile across placed students"
              icon={TrendingUp}
              accent="bg-blue-50 text-blue-700 border-blue-200"
            />
            <AnalyticsKpiCard
              title="Average Package"
              value={formatLpa(pkg?.averageCtcLpa)}
              subtitle={`Across ${formatCount(pkg?.placedStudentsWithPackageCount)} students with package`}
              icon={BarChart3}
              accent="bg-indigo-50 text-indigo-700 border-indigo-200"
            />
            <AnalyticsKpiCard
              title="Lowest Package"
              value={formatLpa(pkg?.lowestCtcLpa)}
              subtitle={`${formatCount(pkg?.acceptedOffersCount)} total accepted offers`}
              icon={Award}
              accent="bg-slate-100 text-slate-700 border-slate-200"
            />
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <VerticalBarChart
              title="CTC Band Distribution (Student Count)"
              subtitle="Distribution of placed students across standard compensation bands"
              emptyMessage="No accepted offer CTC data matched the current filters."
              categories={ctcDistribution.map((bucket) => ({
                key: bucket.rangeLabel,
                label: bucket.rangeLabel,
                values: { count: bucket.count ?? 0 },
              }))}
              series={[{ key: 'count', label: 'Placed Students', color: '#059669' }]}
            />

            <DonutChart
              title="Package Band Share"
              centerLabel="Placed w/ CTC"
              centerValue={formatCount(pkg?.placedStudentsWithPackageCount)}
              emptyMessage="No accepted offers found for package band visualization."
              segments={ctcDistribution.map((bucket, idx) => {
                const palette = ['#64748b', '#3b82f6', '#7c3aed', '#d97706', '#059669'];
                return {
                  key: bucket.rangeLabel,
                  label: bucket.rangeLabel,
                  value: bucket.count ?? 0,
                  color: palette[idx % palette.length],
                };
              })}
            />
          </div>
        </div>
      </AnalyticsSectionCard>

      {/* D. APPLICATION ANALYTICS */}
      <AnalyticsSectionCard
        id="application-analytics"
        icon={FileText}
        iconColor="text-blue-700"
        title="D. Application Analytics & Conversion"
        subtitle="Pipeline status breakdown, selection/rejection rates, and branch/company application outcomes."
        rightSlot={
          apps && (
            <span className="rounded-full bg-slate-100 px-3 py-1 text-xs font-semibold text-slate-800">
              {formatCount(apps.totalApplications)} Total Applications
            </span>
          )
        }
        loading={applicationState.loading}
        error={applicationState.error}
        onRetry={() => loadAnalyticsSections(appliedFilters)}
      >
        <div className="space-y-6">
          <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <AnalyticsKpiCard
              title="Total Applications"
              value={formatCount(apps?.totalApplications)}
              subtitle={`${formatCount(apps?.applied)} awaiting review · ${formatCount(
                apps?.underReview
              )} in review`}
              icon={FileText}
              accent="bg-blue-50 text-blue-700 border-blue-200"
            />
            <AnalyticsKpiCard
              title="Shortlist Rate"
              value={`${calculateRatioPercentage(
                apps?.shortlisted,
                apps?.totalApplications
              ).toFixed(2)}%`}
              subtitle={`${formatCount(apps?.shortlisted)} currently shortlisted`}
              icon={Percent}
              accent="bg-purple-50 text-purple-700 border-purple-200"
            />
            <AnalyticsKpiCard
              title="Selection Rate"
              value={`${calculateRatioPercentage(
                apps?.selected,
                apps?.totalApplications
              ).toFixed(2)}%`}
              subtitle={`${formatCount(apps?.selected)} selected candidates`}
              icon={CheckCircle2}
              accent="bg-emerald-50 text-emerald-700 border-emerald-200"
            />
            <AnalyticsKpiCard
              title="Rejection & Withdrawal"
              value={`${calculateRatioPercentage(
                apps?.rejected,
                apps?.totalApplications
              ).toFixed(2)}% rej`}
              subtitle={`${formatCount(apps?.rejected)} rejected · ${formatCount(
                apps?.withdrawn
              )} withdrawn · ${formatCount(apps?.cancelled)} cancelled`}
              icon={BarChart3}
              accent="bg-red-50 text-red-700 border-red-200"
            />
          </div>

          <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
            <DonutChart
              title="Application Status Distribution"
              centerLabel="Applications"
              centerValue={formatCount(apps?.totalApplications)}
              emptyMessage="No applications matched the active filters."
              segments={[
                { key: 'applied', label: 'Applied', value: apps?.applied ?? 0, color: '#2563eb' },
                {
                  key: 'underReview',
                  label: 'Under Review',
                  value: apps?.underReview ?? 0,
                  color: '#0284c7',
                },
                {
                  key: 'shortlisted',
                  label: 'Shortlisted',
                  value: apps?.shortlisted ?? 0,
                  color: '#7c3aed',
                },
                {
                  key: 'selected',
                  label: 'Selected',
                  value: apps?.selected ?? 0,
                  color: '#059669',
                },
                {
                  key: 'rejected',
                  label: 'Rejected',
                  value: apps?.rejected ?? 0,
                  color: '#dc2626',
                },
                {
                  key: 'withdrawn',
                  label: 'Withdrawn',
                  value: apps?.withdrawn ?? 0,
                  color: '#94a3b8',
                },
                {
                  key: 'cancelled',
                  label: 'Cancelled',
                  value: apps?.cancelled ?? 0,
                  color: '#f97316',
                },
              ]}
            />

            <VerticalBarChart
              title="Applications by Branch"
              subtitle="Total applications, shortlisted, selected, and rejected counts per branch"
              emptyMessage="No branch-level application breakdown available."
              categories={appBranches.map((b) => ({
                key: b.branch || 'Unspecified',
                label: b.branch || 'Unspecified',
                values: {
                  totalApplications: b.totalApplications ?? 0,
                  shortlisted: b.shortlisted ?? 0,
                  selected: b.selected ?? 0,
                  rejected: b.rejected ?? 0,
                },
              }))}
              series={[
                { key: 'totalApplications', label: 'Total', color: '#2563eb' },
                { key: 'shortlisted', label: 'Shortlisted', color: '#7c3aed' },
                { key: 'selected', label: 'Selected', color: '#059669' },
                { key: 'rejected', label: 'Rejected', color: '#dc2626' },
              ]}
            />
          </div>

          <VerticalBarChart
            title="Top Recruiting Companies by Application Volume"
            subtitle={
              appCompanies.length > 10
                ? `Showing top 10 of ${appCompanies.length} companies sorted by total applications`
                : 'Application outcomes grouped by recruiting company'
            }
            emptyMessage="No company-level application breakdown available."
            categories={appCompanies.slice(0, 10).map((c) => ({
              key: String(c.companyId),
              label: c.companyName,
              values: {
                totalApplications: c.totalApplications ?? 0,
                shortlisted: c.shortlisted ?? 0,
                selected: c.selected ?? 0,
                rejected: c.rejected ?? 0,
              },
            }))}
            series={[
              { key: 'totalApplications', label: 'Total', color: '#2563eb' },
              { key: 'shortlisted', label: 'Shortlisted', color: '#7c3aed' },
              { key: 'selected', label: 'Selected', color: '#059669' },
              { key: 'rejected', label: 'Rejected', color: '#dc2626' },
            ]}
          />

          <EmptyOrUnavailableState
            variant="unavailable"
            title="Per-Drive Grouped Table Unavailable"
            message="The backend /analytics/applications endpoint returns grouped breakdowns by Branch and Company rather than a multi-drive comparison list. To inspect applications for a specific placement drive, select that drive in the Placement Drive filter above."
          />
        </div>
      </AnalyticsSectionCard>

      {/* E. RECRUITMENT TRENDS */}
      <AnalyticsSectionCard
        id="recruitment-trends"
        icon={TrendingUp}
        iconColor="text-purple-700"
        title="E. Monthly Recruitment Trends"
        subtitle="Chronological activity tracking applications received, completed interviews, offers issued, offers accepted, and students placed."
        rightSlot={
          monthlyTrends.length > 0 && (
            <span className="rounded-full bg-purple-50 px-3 py-1 text-xs font-semibold text-purple-800">
              {monthlyTrends.length} month{monthlyTrends.length === 1 ? '' : 's'} tracked
            </span>
          )
        }
        loading={trendState.loading}
        error={trendState.error}
        onRetry={() => loadAnalyticsSections(appliedFilters)}
      >
        <div className="space-y-6">
          <MultiSeriesLineChart
            title="Monthly Recruitment Funnel Trajectory"
            subtitle="Interactive time-series across application, interview, offer, and placement milestones"
            data={monthlyTrends}
            series={TREND_SERIES}
          />

          {monthlyTrends.length > 0 && (
            <div className="overflow-x-auto rounded-xl border border-slate-200">
              <table className="min-w-full divide-y divide-slate-200 text-left text-xs">
                <thead className="bg-slate-50 font-semibold text-slate-700">
                  <tr>
                    <th className="px-4 py-3">Month</th>
                    <th className="px-4 py-3 text-right">Applications Received</th>
                    <th className="px-4 py-3 text-right">Completed Interviews</th>
                    <th className="px-4 py-3 text-right">Offers Issued</th>
                    <th className="px-4 py-3 text-right">Offers Accepted</th>
                    <th className="px-4 py-3 text-right">Students Placed</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {monthlyTrends.map((t) => (
                    <tr key={t.yearMonth} className="hover:bg-slate-50/70">
                      <td className="px-4 py-2.5 font-semibold text-slate-900">
                        {t.yearMonth}
                      </td>
                      <td className="px-4 py-2.5 text-right text-blue-700">
                        {formatCount(t.applicationsReceived)}
                      </td>
                      <td className="px-4 py-2.5 text-right text-purple-700">
                        {formatCount(t.interviewsConducted)}
                      </td>
                      <td className="px-4 py-2.5 text-right text-amber-700">
                        {formatCount(t.offersIssued)}
                      </td>
                      <td className="px-4 py-2.5 text-right text-emerald-700">
                        {formatCount(t.offersAccepted)}
                      </td>
                      <td className="px-4 py-2.5 text-right font-semibold text-teal-700">
                        {formatCount(t.studentsPlaced)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </div>
      </AnalyticsSectionCard>
    </div>
  );
}
