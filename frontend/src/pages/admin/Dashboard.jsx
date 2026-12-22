import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Users,
  Building2,
  Briefcase,
  FileText,
  Calendar,
  Award,
  TrendingUp,
  Bell,
  Clock,
  CheckCircle2,
  AlertTriangle,
  ArrowRight,
  BarChart3,
  ShieldCheck,
  Lock,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { getBranchLabel } from '../../features/admin/branchAdminUtils';
import { dashboardService } from '../../services/dashboardService';
import { analyticsService } from '../../services/analyticsService';
import { studentService } from '../../services/studentService';
import { companyService } from '../../services/companyService';
import { applicationService } from '../../services/applicationService';
import { notificationService } from '../../services/notificationService';
import { parseApiError } from '../../utils/apiError';
import { StatusBadge } from '../../components/common/StatusBadge';
import { formatDateTime } from '../../features/placement/driveFormatters';
import { formatPackageLpa } from '../../features/admin/adminUtils';

export default function Dashboard() {
  const { user, isSuperAdmin, isBranchAdmin, branch } = useAuth();

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');

  const [dashboard, setDashboard] = useState(null);
  const [branchDashboard, setBranchDashboard] = useState(null);
  const [placementAnalytics, setPlacementAnalytics] = useState(null);
  const [trends, setTrends] = useState([]);
  const [pendingStudents, setPendingStudents] = useState([]);
  const [pendingCompanies, setPendingCompanies] = useState([]);
  const [recentApplications, setRecentApplications] = useState([]);
  const [recentNotifications, setRecentNotifications] = useState([]);

  const loadAdminDashboard = useCallback(async () => {
    if (isBranchAdmin && !isSuperAdmin) {
      setLoading(true);
      setError('');
      try {
        const data = await dashboardService.getBranchAdminDashboard();
        setBranchDashboard(data);
      } catch (err) {
        const parsed = parseApiError(err, 'Unable to load branch coordinator dashboard');
        setError(parsed.message);
        setBranchDashboard(null);
      } finally {
        setLoading(false);
      }
      return;
    }

    if (!isSuperAdmin) {
      setLoading(false);
      return;
    }
    setLoading(true);
    setError('');

    const [
      dashRes,
      analyticsRes,
      trendsRes,
      studentsRes,
      companiesRes,
      appsRes,
      notifRes,
    ] = await Promise.allSettled([
      dashboardService.getAdminDashboard(),
      analyticsService.getPlacementAnalytics(),
      analyticsService.getRecruitmentTrends(),
      studentService.listStudents({ verificationStatus: 'PENDING', page: 0, size: 5 }),
      companyService.listCompanies({ verificationStatus: 'PENDING', page: 0, size: 5 }),
      applicationService.getAdminApplications({ page: 0, size: 5 }),
      notificationService.getAdminNotifications({ page: 0, size: 5 }),
    ]);

    if (dashRes.status === 'fulfilled') {
      setDashboard(dashRes.value);
    } else {
      const parsed = parseApiError(dashRes.reason, 'Unable to load placement officer dashboard');
      setError(parsed.message);
      setDashboard(null);
    }

    setPlacementAnalytics(
      analyticsRes.status === 'fulfilled' ? analyticsRes.value : null
    );
    setTrends(
      trendsRes.status === 'fulfilled' ? trendsRes.value?.monthlyTrends || [] : []
    );
    setPendingStudents(
      studentsRes.status === 'fulfilled' ? studentsRes.value?.content || [] : []
    );
    setPendingCompanies(
      companiesRes.status === 'fulfilled' ? companiesRes.value?.content || [] : []
    );
    setRecentApplications(
      appsRes.status === 'fulfilled' ? appsRes.value?.content || [] : []
    );
    setRecentNotifications(
      notifRes.status === 'fulfilled' ? notifRes.value?.content || [] : []
    );

    setLoading(false);
  }, [isBranchAdmin, isSuperAdmin]);

  useEffect(() => {
    loadAdminDashboard();
  }, [loadAdminDashboard]);

  if (loading) {
    return <AdminDashboardSkeleton />;
  }

  if (isBranchAdmin && !isSuperAdmin) {
    if (error && !branchDashboard) {
      return (
        <div className="mx-auto max-w-4xl rounded-xl border border-red-200 bg-red-50 p-6">
          <div className="flex items-start gap-3">
            <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" />
            <div>
              <h2 className="text-sm font-semibold text-red-900">
                Unable to Load Branch Admin Dashboard
              </h2>
              <p className="mt-1 text-sm text-red-700">{error}</p>
              <button
                type="button"
                onClick={loadAdminDashboard}
                className="mt-3 rounded-lg bg-red-700 px-4 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
              >
                Retry
              </button>
            </div>
          </div>
        </div>
      );
    }
    return (
      <BranchAdminOverview
        user={user}
        assignedBranch={branchDashboard?.assignedBranch || branch || user?.branch}
        dashboard={branchDashboard}
      />
    );
  }

  if (error && !dashboard) {
    return (
      <div className="mx-auto max-w-4xl rounded-xl border border-red-200 bg-red-50 p-6">
        <div className="flex items-start gap-3">
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" />
          <div>
            <h2 className="text-sm font-semibold text-red-900">
              Unable to Load Admin Dashboard
            </h2>
            <p className="mt-1 text-sm text-red-700">{error}</p>
            <button
              type="button"
              onClick={loadAdminDashboard}
              className="mt-3 rounded-lg bg-red-700 px-4 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
            >
              Retry
            </button>
          </div>
        </div>
      </div>
    );
  }

  const students = dashboard?.studentStatistics;
  const companies = dashboard?.companyStatistics;
  const drives = dashboard?.driveStatistics;
  const applications = dashboard?.applicationStatistics;
  const interviews = dashboard?.interviewStatistics;
  const offers = dashboard?.offerStatistics;
  const placement = dashboard?.placementStatistics;

  const branchStats = placementAnalytics?.branchWisePlacement || [];
  const maxTrendValue = Math.max(
    1,
    ...trends.map((t) =>
      Math.max(
        t.applicationsReceived || 0,
        t.interviewsConducted || 0,
        t.offersIssued || 0,
        t.studentsPlaced || 0
      )
    )
  );

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      {/* Header & Quick Actions */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
              Placement Cell Control Center
            </p>
            <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
              Welcome, {user?.fullName || 'Placement Officer'}
            </h1>
            <p className="mt-1 text-sm text-slate-600">
              System-wide overview of student readiness, partner verifications, placement drives, and hiring outcomes.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Link
              to="/admin/branch-admins"
              className="rounded-lg border border-blue-200 bg-blue-50 px-3.5 py-2 text-xs font-semibold text-blue-700 hover:bg-blue-100"
            >
              Branch Admins
            </Link>
            <Link
              to="/admin/students"
              className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Manage Students
            </Link>
            <Link
              to="/admin/companies"
              className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Manage Companies
            </Link>
            <Link
              to="/admin/drives"
              className="rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Manage Drives
            </Link>
            <Link
              to="/admin/reports"
              className="inline-flex items-center gap-1 rounded-lg bg-blue-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              Analytics Reports
              <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
        </div>
      </section>

      {/* Primary KPI Cards */}
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <KpiCard
          title="Registered Students"
          value={students?.totalRegisteredStudents ?? 0}
          subtitle={`${students?.verifiedStudents ?? 0} verified · ${
            students?.pendingVerificationStudents ?? 0
          } pending`}
          icon={Users}
          accent="bg-blue-50 text-blue-700 border-blue-200"
        />
        <KpiCard
          title="Partner Companies"
          value={companies?.totalCompanies ?? 0}
          subtitle={`${companies?.verifiedCompanies ?? 0} verified · ${
            companies?.pendingVerificationCompanies ?? 0
          } pending`}
          icon={Building2}
          accent="bg-indigo-50 text-indigo-700 border-indigo-200"
        />
        <KpiCard
          title="Placement Drives"
          value={drives?.totalDrives ?? 0}
          subtitle={`${drives?.openDrives ?? 0} open · ${drives?.completedDrives ?? 0} completed`}
          icon={Briefcase}
          accent="bg-purple-50 text-purple-700 border-purple-200"
        />
        <KpiCard
          title="Placement Rate"
          value={`${placement?.placementPercentage ?? 0}%`}
          subtitle={`${placement?.totalPlacedStudents ?? 0} placed of ${
            placement?.totalEligibleStudents ?? 0
          } eligible`}
          icon={TrendingUp}
          accent="bg-emerald-50 text-emerald-700 border-emerald-200"
        />
      </section>

      {/* Placement & Compensation Overview + Funnel Summary */}
      <section className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Award className="h-5 w-5 text-emerald-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Placement & Package Statistics
              </h2>
            </div>
            <span className="text-xs font-medium text-slate-500">
              {placement?.acceptedOffersCount ?? 0} accepted offers
            </span>
          </div>

          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <MetricTile label="Highest Package" value={formatPackageLpa(placement?.highestPackage)} />
            <MetricTile label="Average Package" value={formatPackageLpa(placement?.averagePackage)} />
            <MetricTile label="Lowest Package" value={formatPackageLpa(placement?.lowestPackage)} />
            <MetricTile label="Placed Students" value={students?.placedStudents ?? 0} />
            <MetricTile label="Unplaced Students" value={students?.unplacedStudents ?? 0} />
            <MetricTile label="Opted Out" value={students?.optedOutStudents ?? 0} />
          </div>

          <div className="mt-4 grid grid-cols-3 gap-2 border-t border-slate-100 pt-4 text-center text-xs">
            <div className="rounded-lg bg-emerald-50 px-2 py-2 text-emerald-800">
              <p className="font-semibold">{companies?.verifiedCompanies ?? 0}</p>
              <p>Verified Co.</p>
            </div>
            <div className="rounded-lg bg-amber-50 px-2 py-2 text-amber-800">
              <p className="font-semibold">{companies?.pendingVerificationCompanies ?? 0}</p>
              <p>Pending Co.</p>
            </div>
            <div className="rounded-lg bg-red-50 px-2 py-2 text-red-800">
              <p className="font-semibold">{companies?.rejectedCompanies ?? 0}</p>
              <p>Rejected Co.</p>
            </div>
          </div>
        </div>

        {/* Recruitment Pipeline Breakdown */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center gap-2 border-b border-slate-100 pb-3">
            <FileText className="h-5 w-5 text-blue-700" />
            <h2 className="text-base font-semibold text-slate-900">
              Applications, Interviews & Offers
            </h2>
          </div>

          <div className="space-y-4">
            <StageRow
              icon={FileText}
              title="Applications"
              total={applications?.totalApplications ?? 0}
              chips={[
                ['Applied', applications?.applied ?? 0],
                ['Review', applications?.underReview ?? 0],
                ['Shortlisted', applications?.shortlisted ?? 0],
                ['Selected', applications?.selected ?? 0],
                ['Rejected', applications?.rejected ?? 0],
                ['Withdrawn', applications?.withdrawn ?? 0],
                ['Cancelled', applications?.cancelled ?? 0],
              ]}
            />
            <StageRow
              icon={Calendar}
              title="Interviews"
              total={interviews?.totalInterviews ?? 0}
              chips={[
                ['Scheduled', interviews?.scheduled ?? 0],
                ['Rescheduled', interviews?.rescheduled ?? 0],
                ['Completed', interviews?.completed ?? 0],
                ['Cancelled', interviews?.cancelled ?? 0],
                ['No Show', interviews?.noShow ?? 0],
              ]}
            />
            <StageRow
              icon={Award}
              title="Offers"
              total={offers?.totalOffers ?? 0}
              chips={[
                ['Draft', offers?.draft ?? 0],
                ['Pending', offers?.pending ?? 0],
                ['Accepted', offers?.accepted ?? 0],
                ['Rejected', offers?.rejected ?? 0],
                ['Expired', offers?.expired ?? 0],
                ['Withdrawn', offers?.withdrawn ?? 0],
              ]}
            />
          </div>
        </div>
      </section>

      {/* Analytics Charts: Branch-Wise Placement & Monthly Trends */}
      <section className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <BarChart3 className="h-5 w-5 text-blue-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Branch-Wise Placement Rate
              </h2>
            </div>
            <span className="text-xs text-slate-500">
              {branchStats.length} branch{branchStats.length === 1 ? '' : 'es'}
            </span>
          </div>

          {branchStats.length === 0 ? (
            <EmptyBox message="No branch placement analytics available yet." />
          ) : (
            <div className="space-y-3">
              {branchStats.slice(0, 6).map((row) => {
                const pct = Math.min(100, Math.max(0, Number(row.placementPercentage || 0)));
                return (
                  <div key={row.branch} className="space-y-1">
                    <div className="flex items-center justify-between text-xs">
                      <span className="font-semibold text-slate-800">{row.branch}</span>
                      <span className="text-slate-600">
                        {row.placedStudents}/{row.eligibleStudents} placed ({pct}%)
                      </span>
                    </div>
                    <div className="h-2.5 w-full overflow-hidden rounded-full bg-slate-100">
                      <div
                        className="h-full rounded-full bg-blue-600 transition-all"
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                  </div>
                );
              })}
            </div>
          )}
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <TrendingUp className="h-5 w-5 text-indigo-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Monthly Recruitment Activity
              </h2>
            </div>
            <span className="text-xs text-slate-500">Apps / Interviews / Placed</span>
          </div>

          {trends.length === 0 ? (
            <EmptyBox message="No monthly recruitment activity recorded yet." />
          ) : (
            <div className="space-y-3">
              {trends.slice(-6).map((item) => (
                <div
                  key={item.yearMonth}
                  className="rounded-lg border border-slate-100 bg-slate-50/70 p-3 text-xs"
                >
                  <div className="flex items-center justify-between">
                    <span className="font-semibold text-slate-900">{item.yearMonth}</span>
                    <span className="text-slate-600">
                      {item.applicationsReceived} apps · {item.interviewsConducted} interviews ·{' '}
                      {item.offersIssued} offers · {item.studentsPlaced} placed
                    </span>
                  </div>
                  <div className="mt-2 grid grid-cols-3 gap-2">
                    <MiniBar
                      value={item.applicationsReceived}
                      max={maxTrendValue}
                      color="bg-blue-600"
                    />
                    <MiniBar
                      value={item.interviewsConducted}
                      max={maxTrendValue}
                      color="bg-purple-600"
                    />
                    <MiniBar
                      value={item.studentsPlaced}
                      max={maxTrendValue}
                      color="bg-emerald-600"
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </section>

      {/* Moderation Queues & Recent Activity */}
      <section className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Clock className="h-5 w-5 text-amber-600" />
              <h2 className="text-base font-semibold text-slate-900">
                Pending Student Verifications
              </h2>
            </div>
            <Link
              to="/admin/students"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              View All
            </Link>
          </div>

          {pendingStudents.length === 0 ? (
            <EmptyBox message="No student profiles pending verification." />
          ) : (
            <ul className="space-y-2.5">
              {pendingStudents.map((st) => (
                <li
                  key={st.id}
                  className="flex items-center justify-between gap-2 rounded-lg border border-slate-100 bg-slate-50/70 p-3 text-xs"
                >
                  <div className="min-w-0">
                    <p className="truncate font-semibold text-slate-900">{st.fullName}</p>
                    <p className="truncate text-slate-600">
                      {st.branch} · CGPA {st.cgpa} ({st.enrollmentNumber})
                    </p>
                  </div>
                  <StatusBadge status={st.verificationStatus} />
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Building2 className="h-5 w-5 text-amber-600" />
              <h2 className="text-base font-semibold text-slate-900">
                Pending Company Approvals
              </h2>
            </div>
            <Link
              to="/admin/companies"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              View All
            </Link>
          </div>

          {pendingCompanies.length === 0 ? (
            <EmptyBox message="No companies awaiting verification." />
          ) : (
            <ul className="space-y-2.5">
              {pendingCompanies.map((co) => (
                <li
                  key={co.id}
                  className="flex items-center justify-between gap-2 rounded-lg border border-slate-100 bg-slate-50/70 p-3 text-xs"
                >
                  <div className="min-w-0">
                    <p className="truncate font-semibold text-slate-900">{co.companyName}</p>
                    <p className="truncate text-slate-600">
                      {co.industry} · {co.location}
                    </p>
                  </div>
                  <StatusBadge status={co.verificationStatus} />
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center gap-2 border-b border-slate-100 pb-3">
            <Bell className="h-5 w-5 text-blue-700" />
            <h2 className="text-base font-semibold text-slate-900">Recent Activity</h2>
          </div>

          {recentApplications.length === 0 && recentNotifications.length === 0 ? (
            <EmptyBox message="No recent applications or system activity recorded." />
          ) : (
            <ul className="space-y-2.5">
              {recentApplications.slice(0, 3).map((app) => (
                <li
                  key={`app-${app.id}`}
                  className="rounded-lg border border-slate-100 bg-slate-50/70 p-3 text-xs"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate font-semibold text-slate-900">
                      {app.studentName}
                    </span>
                    <StatusBadge status={app.status} />
                  </div>
                  <p className="mt-0.5 truncate text-slate-600">
                    {app.companyName} — {app.jobTitle}
                  </p>
                  <p className="mt-0.5 text-[11px] text-slate-500">
                    {formatDateTime(app.appliedAt)}
                  </p>
                </li>
              ))}
              {recentNotifications.slice(0, 2).map((note) => (
                <li
                  key={`note-${note.id}`}
                  className="rounded-lg border border-slate-100 bg-slate-50/70 p-3 text-xs"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate font-semibold text-slate-900">
                      {note.title}
                    </span>
                    <CheckCircle2 className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                  </div>
                  <p className="mt-0.5 line-clamp-2 text-slate-600">{note.message}</p>
                </li>
              ))}
            </ul>
          )}
        </div>
      </section>
    </div>
  );
}

function KpiCard({ title, value, subtitle, icon: Icon, accent }) {
  return (
    <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-start justify-between">
        <div>
          <p className="text-xs font-medium text-slate-500">{title}</p>
          <p className="mt-2 text-2xl font-bold text-slate-900">{value}</p>
        </div>
        <div className={`rounded-lg border p-2.5 ${accent}`}>
          <Icon className="h-5 w-5" />
        </div>
      </div>
      <p className="mt-2 text-xs text-slate-600">{subtitle}</p>
    </div>
  );
}

function MetricTile({ label, value }) {
  return (
    <div className="rounded-lg border border-slate-100 bg-slate-50 p-3">
      <p className="text-[11px] text-slate-500">{label}</p>
      <p className="mt-0.5 text-sm font-bold text-slate-900">{value}</p>
    </div>
  );
}

function StageRow({ icon: Icon, title, total, chips }) {
  return (
    <div className="rounded-lg border border-slate-100 bg-slate-50/70 p-3">
      <div className="flex items-center justify-between text-xs">
        <span className="inline-flex items-center gap-1.5 font-semibold text-slate-900">
          <Icon className="h-3.5 w-3.5 text-blue-700" />
          {title}
        </span>
        <span className="font-bold text-slate-800">{total} total</span>
      </div>
      <div className="mt-2 flex flex-wrap gap-1.5">
        {chips.map(([label, val]) => (
          <span
            key={label}
            className="rounded-md border border-slate-200 bg-white px-2 py-0.5 text-[11px] text-slate-700"
          >
            {label}: <strong>{val}</strong>
          </span>
        ))}
      </div>
    </div>
  );
}

function MiniBar({ value, max, color }) {
  const widthPct = Math.min(100, Math.round(((value || 0) / max) * 100));
  return (
    <div className="h-1.5 overflow-hidden rounded-full bg-slate-200">
      <div className={`h-full rounded-full ${color}`} style={{ width: `${widthPct}%` }} />
    </div>
  );
}

function EmptyBox({ message }) {
  return (
    <div className="rounded-lg border border-dashed border-slate-200 bg-slate-50 px-4 py-6 text-center text-xs text-slate-500">
      {message}
    </div>
  );
}

function BranchAdminOverview({ user, assignedBranch, dashboard }) {
  const branchText = getBranchLabel(assignedBranch);
  const students = dashboard?.studentStatistics;
  const placement = dashboard?.placementStatistics;
  const drives = dashboard?.driveStatistics;

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <span className="inline-flex items-center gap-1.5 rounded-full border border-emerald-200 bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-800">
                <CheckCircle2 className="h-3.5 w-3.5 text-emerald-600" />
                Branch Admin Account Active
              </span>
              <span className="inline-flex items-center gap-1 rounded-full border border-blue-200 bg-blue-50 px-3 py-1 text-xs font-semibold text-blue-800">
                Branch: {assignedBranch || 'Unassigned'}
              </span>
            </div>
            <h1 className="mt-3 text-2xl font-bold tracking-tight text-slate-900">
              Welcome, {user?.fullName || 'Department Coordinator'}
            </h1>
            <p className="mt-1 text-sm text-slate-600">
              Department-scoped placement cell account for <strong>{branchText}</strong> at JECRC Foundation.
            </p>
          </div>

          <div className="flex flex-wrap items-center gap-2.5">
            <Link
              to="/admin/students"
              className="inline-flex w-fit items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2.5 text-xs font-semibold text-white hover:bg-blue-800"
            >
              <Users className="h-4 w-4" />
              Manage Students
              <ArrowRight className="h-3.5 w-3.5" />
            </Link>
            <Link
              to="/admin/drives"
              className="inline-flex w-fit items-center gap-1.5 rounded-lg border border-blue-200 bg-blue-50 px-4 py-2.5 text-xs font-semibold text-blue-700 hover:bg-blue-100"
            >
              <Briefcase className="h-4 w-4" />
              Manage Drives
            </Link>
            <Link
              to="/admin/notifications"
              className="inline-flex w-fit items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-4 py-2.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              <Bell className="h-4 w-4" />
              View Notifications
            </Link>
          </div>
        </div>
      </section>

      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <KpiCard
          title="Branch Students"
          value={students?.totalRegisteredStudents ?? 0}
          subtitle={`${students?.verifiedStudents ?? 0} verified · ${
            students?.pendingVerificationStudents ?? 0
          } pending`}
          icon={Users}
          accent="bg-blue-50 text-blue-700 border-blue-200"
        />
        <KpiCard
          title="Placement Rate"
          value={`${placement?.placementPercentage ?? 0}%`}
          subtitle={`${placement?.totalPlacedStudents ?? 0} placed of ${
            placement?.totalEligibleStudents ?? 0
          } eligible`}
          icon={TrendingUp}
          accent="bg-emerald-50 text-emerald-700 border-emerald-200"
        />
        <KpiCard
          title="Eligible Drives"
          value={drives?.totalAccessibleDrives ?? 0}
          subtitle={`${drives?.currentlyOpenDrives ?? 0} currently open · ${
            drives?.completedDrives ?? 0
          } completed`}
          icon={Briefcase}
          accent="bg-purple-50 text-purple-700 border-purple-200"
        />
        <KpiCard
          title="Highest Package"
          value={formatPackageLpa(placement?.highestPackage)}
          subtitle={`Avg ${formatPackageLpa(placement?.averagePackage)} · ${
            placement?.acceptedOffersCount ?? 0
          } accepted offers`}
          icon={Award}
          accent="bg-indigo-50 text-indigo-700 border-indigo-200"
        />
      </section>

      <section className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Users className="h-5 w-5 text-blue-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Branch Student Breakdown
              </h2>
            </div>
            <Link
              to="/admin/students"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              Open Roster
            </Link>
          </div>
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <MetricTile label="Verified" value={students?.verifiedStudents ?? 0} />
            <MetricTile label="Pending Review" value={students?.pendingVerificationStudents ?? 0} />
            <MetricTile label="Rejected Profile" value={students?.rejectedStudents ?? 0} />
            <MetricTile label="Placed" value={students?.placedStudents ?? 0} />
            <MetricTile label="Unplaced" value={students?.unplacedStudents ?? 0} />
            <MetricTile label="Opted Out" value={students?.optedOutStudents ?? 0} />
          </div>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Briefcase className="h-5 w-5 text-purple-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Branch Placement Drives
              </h2>
            </div>
            <Link
              to="/admin/drives"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              View Drives
            </Link>
          </div>
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <MetricTile label="Currently Open" value={drives?.currentlyOpenDrives ?? 0} />
            <MetricTile label="Status Open" value={drives?.openDrives ?? 0} />
            <MetricTile label="Draft" value={drives?.draftDrives ?? 0} />
            <MetricTile label="Closed" value={drives?.closedDrives ?? 0} />
            <MetricTile label="Completed" value={drives?.completedDrives ?? 0} />
            <MetricTile label="Cancelled" value={drives?.cancelledDrives ?? 0} />
          </div>
        </div>
      </section>

      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-slate-500">
            <ShieldCheck className="h-4 w-4 text-blue-700" />
            Assigned Department Scope
          </div>
          <p className="mt-2 text-lg font-bold text-slate-900">{branchText}</p>
          <p className="mt-1 text-xs text-slate-600">
            Role: <strong className="text-slate-800">BRANCH_ADMIN</strong> · Institution:{' '}
            <strong className="text-slate-800">JECRC Foundation</strong>
          </p>
          <div className="mt-3 flex flex-wrap gap-4">
            <Link
              to="/admin/students"
              className="inline-flex items-center gap-1 text-xs font-semibold text-blue-700 hover:underline"
            >
              Manage {assignedBranch || 'Department'} Students <ArrowRight className="h-3.5 w-3.5" />
            </Link>
            <Link
              to="/admin/drives"
              className="inline-flex items-center gap-1 text-xs font-semibold text-blue-700 hover:underline"
            >
              View {assignedBranch || 'Department'} Drives <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
        </div>

        <div className="rounded-xl border border-amber-200 bg-amber-50/70 p-5 shadow-sm">
          <div className="flex items-center gap-2 text-xs font-semibold uppercase tracking-wide text-amber-800">
            <Lock className="h-4 w-4 text-amber-700" />
            Cross-Branch Protection Active
          </div>
          <p className="mt-2 text-sm font-semibold text-slate-900">
            Global analytics and other branches remain restricted
          </p>
          <p className="mt-1 text-xs leading-relaxed text-slate-700">
            Student management and read-only placement drive views are scoped exclusively to your
            assigned department branch, while un-scoped Super Admin modules remain protected.
          </p>
        </div>
      </section>
    </div>
  );
}

function AdminDashboardSkeleton() {
  return (
    <div className="mx-auto max-w-7xl animate-pulse space-y-6">
      <div className="h-28 rounded-xl border border-slate-200 bg-white" />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[1, 2, 3, 4].map((i) => (
          <div key={i} className="h-28 rounded-xl border border-slate-200 bg-white" />
        ))}
      </div>
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="h-64 rounded-xl border border-slate-200 bg-white" />
        <div className="h-64 rounded-xl border border-slate-200 bg-white" />
      </div>
    </div>
  );
}
