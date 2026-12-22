import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Building2,
  Briefcase,
  Users,
  Calendar,
  Award,
  Bell,
  CheckCircle2,
  Clock,
  ShieldAlert,
  AlertTriangle,
  ArrowRight,
  Globe,
  MapPin,
  Mail,
  UserCheck,
  TrendingUp,
  ListChecks,
  Circle,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { dashboardService } from '../../services/dashboardService';
import { applicationService } from '../../services/applicationService';
import { notificationService } from '../../services/notificationService';
import { parseApiError } from '../../utils/apiError';
import { getSafeExternalUrl } from '../../utils/urlUtils';
import { StatusBadge } from '../../components/common/StatusBadge';
import { formatDateTime } from '../../features/placement/driveFormatters';
import {
  formatCompanySize,
  getCompanyProfileChecklist,
} from '../../features/company/companyFormUtils';

const VERIFICATION_ICON = {
  VERIFIED: CheckCircle2,
  PENDING: Clock,
  REJECTED: ShieldAlert,
};

export default function Dashboard() {
  const { user } = useAuth();

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [profileMissing, setProfileMissing] = useState(false);

  const [dashboard, setDashboard] = useState(null);
  const [profile, setProfile] = useState(null);
  const [recentApplications, setRecentApplications] = useState([]);
  const [applicationsUnavailable, setApplicationsUnavailable] = useState(false);
  const [notifications, setNotifications] = useState([]);
  const [notificationsUnavailable, setNotificationsUnavailable] = useState(false);
  const [logoError, setLogoError] = useState(false);

  const loadCompanyDashboard = useCallback(async () => {
    setLoading(true);
    setError('');
    setProfileMissing(false);
    setApplicationsUnavailable(false);
    setNotificationsUnavailable(false);
    setLogoError(false);

    const [dashRes, appsRes, notifRes] = await Promise.allSettled([
      dashboardService.getCompanyDashboard(),
      applicationService.getCompanyApplications({ page: 0, size: 5 }),
      notificationService.getMyNotifications({ page: 0, size: 5 }),
    ]);

    if (dashRes.status === 'fulfilled') {
      const dashData = dashRes.value;
      const info = dashData?.companyInfo;
      setDashboard(dashData);
      setProfile(
        info
          ? {
              companyName: info.companyName,
              verificationStatus: info.verificationStatus,
              industry: info.industry,
              location: info.location,
              companySize: info.companySize,
              website: info.website,
              description: info.description,
              contactEmail: info.contactEmail,
              contactNumber: info.contactNumber,
              logoUrl: info.logoUrl,
              verificationRemarks: info.verificationRemarks,
              recruiterInfo: {
                name: info.recruiterName,
                designation: info.recruiterDesignation,
                email: info.recruiterEmail,
                phone: info.recruiterPhone,
              },
            }
          : null
      );
    } else if (dashRes.reason?.response?.status === 404) {
      setProfileMissing(true);
      setDashboard(null);
      setProfile(null);
    } else {
      const parsed = parseApiError(dashRes.reason, 'Unable to load recruiter dashboard');
      setError(parsed.message);
      setDashboard(null);
      setProfile(null);
    }

    if (appsRes.status === 'fulfilled') {
      setRecentApplications(appsRes.value?.content || []);
    } else {
      setRecentApplications([]);
      if (appsRes.reason?.response?.status !== 404) {
        setApplicationsUnavailable(true);
      }
    }

    if (notifRes.status === 'fulfilled') {
      setNotifications(notifRes.value?.content || []);
    } else {
      setNotifications([]);
      setNotificationsUnavailable(true);
    }

    setLoading(false);
  }, []);

  useEffect(() => {
    loadCompanyDashboard();
  }, [loadCompanyDashboard]);

  if (loading) {
    return <CompanyDashboardSkeleton />;
  }

  if (error && !dashboard && !profileMissing) {
    return (
      <div className="mx-auto max-w-4xl rounded-xl border border-red-200 bg-red-50 p-6">
        <div className="flex items-start gap-3">
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" />
          <div>
            <h2 className="text-sm font-semibold text-red-900">
              Unable to Load Recruiter Dashboard
            </h2>
            <p className="mt-1 text-sm text-red-700">{error}</p>
            <button
              type="button"
              onClick={loadCompanyDashboard}
              className="mt-3 rounded-lg bg-red-700 px-4 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
            >
              Retry
            </button>
          </div>
        </div>
      </div>
    );
  }

  if (profileMissing) {
    return (
      <div className="mx-auto max-w-4xl space-y-6">
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
            Recruiter Workspace
          </p>
          <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
            Welcome, {user?.fullName || 'Recruiter'}
          </h1>
          <div className="mt-4 flex flex-col gap-4 rounded-xl border border-amber-200 bg-amber-50 p-5 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3">
              <Building2 className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" />
              <div>
                <h2 className="text-sm font-semibold text-amber-950">
                  Company Profile Required
                </h2>
                <p className="mt-1 text-xs leading-relaxed text-amber-900">
                  Create your company and primary recruiter profile so the Placement Cell can verify your organization and coordinate placement drives.
                </p>
              </div>
            </div>
            <Link
              to="/company/profile"
              className="inline-flex w-fit shrink-0 items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              Create Company Profile
              <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
        </section>

        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center gap-2 border-b border-slate-100 pb-3">
            <Bell className="h-5 w-5 text-blue-700" />
            <h2 className="text-base font-semibold text-slate-900">Recent Notifications</h2>
          </div>
          <NotificationsList
            notifications={notifications}
            unavailable={notificationsUnavailable}
          />
        </section>
      </div>
    );
  }

  const companyInfo = dashboard?.companyInfo;
  const drives = dashboard?.placementDrives;
  const applications = dashboard?.applications;
  const interviews = dashboard?.interviews;
  const offers = dashboard?.offers;
  const hiringMetrics = dashboard?.hiringMetrics;

  const verificationStatus =
    profile?.verificationStatus || companyInfo?.verificationStatus || 'PENDING';
  const VerificationIcon = VERIFICATION_ICON[verificationStatus] || Clock;
  const companyName = profile?.companyName || companyInfo?.companyName || 'Company';
  const logoUrl = profile?.logoUrl || companyInfo?.logoUrl;
  const checklist = getCompanyProfileChecklist(profile);
  const completedCount = checklist.filter((item) => item.complete).length;

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      {/* Welcome & Verification Header */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-5 lg:flex-row lg:items-center lg:justify-between">
          <div className="flex items-start gap-4">
            {logoUrl && !logoError ? (
              <img
                src={logoUrl}
                alt={`${companyName} logo`}
                onError={() => setLogoError(true)}
                className="h-14 w-14 shrink-0 rounded-xl border border-slate-200 bg-white object-contain p-1.5"
              />
            ) : (
              <div className="flex h-14 w-14 shrink-0 items-center justify-center rounded-xl border border-blue-200 bg-blue-50 text-blue-700">
                <Building2 className="h-7 w-7" />
              </div>
            )}

            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
                Recruiter Workspace
              </p>
              <div className="mt-1 flex flex-wrap items-center gap-2.5">
                <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                  Welcome back, {user?.fullName || companyName}
                </h1>
                <StatusBadge
                  status={verificationStatus}
                  icon={VerificationIcon}
                  label={`Verification: ${
                    verificationStatus === 'VERIFIED'
                      ? 'Verified'
                      : verificationStatus === 'REJECTED'
                      ? 'Rejected'
                      : 'Pending Verification'
                  }`}
                />
              </div>

              <div className="mt-2 flex flex-wrap items-center gap-x-4 gap-y-1 text-xs text-slate-600">
                <span className="font-semibold text-slate-800">{companyName}</span>
                <span>{profile?.industry || companyInfo?.industry}</span>
                <span className="inline-flex items-center gap-1">
                  <MapPin className="h-3.5 w-3.5 text-slate-400" />
                  {profile?.location || companyInfo?.location}
                </span>
                <span>
                  {formatCompanySize(profile?.companySize || companyInfo?.companySize)}
                </span>
                {(() => {
                  const safeWebsiteUrl = getSafeExternalUrl(profile?.website || companyInfo?.website);
                  if (!safeWebsiteUrl) return null;
                  return (
                    <a
                      href={safeWebsiteUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="inline-flex items-center gap-1 font-medium text-blue-700 hover:underline"
                    >
                      <Globe className="h-3.5 w-3.5" />
                      Website
                    </a>
                  );
                })()}
              </div>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <Link
              to="/company/profile"
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Manage Profile
            </Link>
            <Link
              to="/company/applicants"
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              Review Applicants
              <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
        </div>

        {profile?.verificationRemarks && (
          <div
            className={`mt-4 rounded-lg border px-4 py-3 text-xs ${
              verificationStatus === 'REJECTED'
                ? 'border-red-200 bg-red-50 text-red-800'
                : verificationStatus === 'VERIFIED'
                ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                : 'border-amber-200 bg-amber-50 text-amber-900'
            }`}
          >
            <strong className="font-semibold">Placement Cell Note: </strong>
            {profile.verificationRemarks}
          </div>
        )}
      </section>

      {/* Top 4 KPI Cards */}
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <MetricCard
          title="Placement Drives"
          value={drives?.totalDrivesCreated ?? 0}
          subtitle={`${drives?.openDrives ?? 0} open · ${drives?.completedDrives ?? 0} completed`}
          icon={Briefcase}
          accent="text-blue-700 bg-blue-50 border-blue-200"
        />
        <MetricCard
          title="Applications Received"
          value={applications?.totalApplicationsReceived ?? 0}
          subtitle={`${applications?.shortlisted ?? 0} shortlisted · ${applications?.selected ?? 0} selected`}
          icon={Users}
          accent="text-indigo-700 bg-indigo-50 border-indigo-200"
        />
        <MetricCard
          title="Interviews"
          value={interviews?.totalInterviews ?? 0}
          subtitle={`${interviews?.upcomingInterviews ?? 0} upcoming · ${
            interviews?.completedInterviews ?? 0
          } completed${
            (interviews?.overdueInterviews ?? 0) > 0
              ? ` · ${interviews.overdueInterviews} overdue`
              : ''
          }${
            (interviews?.noShowInterviews ?? 0) > 0
              ? ` · ${interviews.noShowInterviews} no-show`
              : ''
          }`}
          icon={Calendar}
          accent="text-purple-700 bg-purple-50 border-purple-200"
        />
        <MetricCard
          title="Offers Issued"
          value={offers?.totalOffersIssued ?? 0}
          subtitle={`${offers?.accepted ?? 0} accepted · ${offers?.draft ?? 0} draft · ${
            offers?.withdrawn ?? 0
          } withdrawn · ${hiringMetrics?.offerAcceptanceRate ?? 0}% acceptance`}
          icon={Award}
          accent="text-emerald-700 bg-emerald-50 border-emerald-200"
        />
      </section>

      {/* Drives Breakdown + Hiring Funnel */}
      <section className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Briefcase className="h-5 w-5 text-blue-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Placement Drive Statistics
              </h2>
            </div>
            <span className="text-xs font-semibold text-slate-500">
              {drives?.totalDrivesCreated ?? 0} total
            </span>
          </div>

          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <StatPill label="Open Drives" value={drives?.openDrives ?? 0} tone="emerald" />
            <StatPill label="Draft" value={drives?.draftDrives ?? 0} tone="slate" />
            <StatPill label="Closed" value={drives?.closedDrives ?? 0} tone="amber" />
            <StatPill label="Completed" value={drives?.completedDrives ?? 0} tone="blue" />
            <StatPill label="Cancelled" value={drives?.cancelledDrives ?? 0} tone="red" />
            <StatPill label="Total Drives" value={drives?.totalDrivesCreated ?? 0} tone="slate" />
          </div>

          <p className="mt-4 rounded-lg bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
            Placement drives are created and published by the Placement Cell (SUPER_ADMIN) for verified partner companies.
          </p>
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <TrendingUp className="h-5 w-5 text-emerald-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Applicant Funnel & Hiring Metrics
              </h2>
            </div>
          </div>

          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3">
            <StatPill label="Applied" value={applications?.applied ?? 0} tone="blue" />
            <StatPill label="Under Review" value={applications?.underReview ?? 0} tone="indigo" />
            <StatPill label="Shortlisted" value={applications?.shortlisted ?? 0} tone="purple" />
            <StatPill label="Selected" value={applications?.selected ?? 0} tone="emerald" />
            <StatPill label="Rejected" value={applications?.rejected ?? 0} tone="red" />
            <StatPill label="Withdrawn" value={applications?.withdrawn ?? 0} tone="slate" />
            <StatPill label="Cancelled" value={applications?.cancelled ?? 0} tone="red" />
          </div>

          <div className="mt-4 grid grid-cols-2 gap-3 border-t border-slate-100 pt-4">
            <div className="rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5">
              <p className="text-xs text-slate-500">Offer Acceptance Rate</p>
              <p className="mt-0.5 text-lg font-bold text-slate-900">
                {hiringMetrics?.offerAcceptanceRate ?? 0}%
              </p>
            </div>
            <div className="rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5">
              <p className="text-xs text-slate-500">Hiring Conversion Rate</p>
              <p className="mt-0.5 text-lg font-bold text-slate-900">
                {hiringMetrics?.hiringConversionRate ?? 0}%
              </p>
            </div>
          </div>

          <div className="mt-4 grid grid-cols-1 gap-3 border-t border-slate-100 pt-4 sm:grid-cols-2">
            <div className="rounded-lg border border-slate-100 bg-slate-50/70 p-3 text-xs">
              <p className="font-semibold text-slate-900">
                Offer Breakdown ({offers?.totalOffersIssued ?? 0} issued · {offers?.draft ?? 0} draft)
              </p>
              <p className="mt-1 text-slate-600">
                {offers?.pending ?? 0} pending · {offers?.accepted ?? 0} accepted ·{' '}
                {offers?.rejected ?? 0} rejected · {offers?.expired ?? 0} expired ·{' '}
                {offers?.withdrawn ?? 0} withdrawn
              </p>
            </div>
            <div className="rounded-lg border border-slate-100 bg-slate-50/70 p-3 text-xs">
              <p className="font-semibold text-slate-900">
                Interview Breakdown ({interviews?.totalInterviews ?? 0} total)
              </p>
              <p className="mt-1 text-slate-600">
                {interviews?.upcomingInterviews ?? 0} upcoming ·{' '}
                {interviews?.overdueInterviews ?? 0} overdue ·{' '}
                {interviews?.completedInterviews ?? 0} completed ·{' '}
                {interviews?.cancelledInterviews ?? 0} cancelled ·{' '}
                {interviews?.noShowInterviews ?? 0} no-show
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* Profile Readiness + Recruiter Contact */}
      <section className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <ListChecks className="h-5 w-5 text-blue-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Company Profile Readiness
              </h2>
            </div>
            {profile ? (
              <span className="text-xs font-semibold text-blue-700">
                {completedCount}/{checklist.length} completed
              </span>
            ) : (
              <span className="text-xs text-slate-500">Unavailable</span>
            )}
          </div>

          {profile ? (
            <ul className="space-y-2">
              {checklist.map((item) => (
                <li
                  key={item.label}
                  className="flex items-center justify-between rounded-lg border border-slate-100 bg-slate-50/70 px-3.5 py-2 text-xs"
                >
                  <span className="font-medium text-slate-800">{item.label}</span>
                  {item.complete ? (
                    <span className="inline-flex items-center gap-1 font-semibold text-emerald-700">
                      <CheckCircle2 className="h-3.5 w-3.5" />
                      Done
                    </span>
                  ) : (
                    <span className="inline-flex items-center gap-1 text-slate-500">
                      <Circle className="h-3.5 w-3.5" />
                      Pending
                    </span>
                  )}
                </li>
              ))}
            </ul>
          ) : (
            <EmptyNote message="Detailed company profile metadata is currently unavailable." />
          )}
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <UserCheck className="h-5 w-5 text-blue-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Primary Recruiter & Contact
              </h2>
            </div>
            <Link
              to="/company/profile"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              Edit Contact
            </Link>
          </div>

          <dl className="grid grid-cols-1 gap-3 text-sm sm:grid-cols-2">
            <div className="rounded-lg bg-slate-50 p-3">
              <dt className="text-xs text-slate-500">Recruiter Name</dt>
              <dd className="mt-0.5 font-semibold text-slate-900">
                {profile?.recruiterInfo?.name || companyInfo?.recruiterName || 'N/A'}
              </dd>
              {profile?.recruiterInfo?.designation && (
                <dd className="mt-0.5 text-xs text-slate-600">
                  {profile.recruiterInfo.designation}
                </dd>
              )}
            </div>

            <div className="rounded-lg bg-slate-50 p-3">
              <dt className="text-xs text-slate-500">Recruiter Email</dt>
              <dd className="mt-0.5 break-all font-medium text-slate-900">
                {profile?.recruiterInfo?.email || companyInfo?.recruiterEmail || 'N/A'}
              </dd>
              {profile?.recruiterInfo?.phone && (
                <dd className="mt-0.5 text-xs text-slate-600">
                  {profile.recruiterInfo.phone}
                </dd>
              )}
            </div>

            <div className="rounded-lg bg-slate-50 p-3">
              <dt className="text-xs text-slate-500">Company Contact Email</dt>
              <dd className="mt-0.5 flex items-center gap-1.5 break-all font-medium text-slate-900">
                <Mail className="h-3.5 w-3.5 shrink-0 text-slate-400" />
                {profile?.contactEmail || companyInfo?.contactEmail || 'N/A'}
              </dd>
            </div>

            <div className="rounded-lg bg-slate-50 p-3">
              <dt className="text-xs text-slate-500">Company Contact Phone</dt>
              <dd className="mt-0.5 font-medium text-slate-900">
                {profile?.contactNumber || companyInfo?.contactNumber || 'Not provided'}
              </dd>
            </div>
          </dl>
        </div>
      </section>

      {/* Recent Applications & Recent Notifications */}
      <section className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Users className="h-5 w-5 text-blue-700" />
              <h2 className="text-base font-semibold text-slate-900">
                Recent Applicants Received
              </h2>
            </div>
            <Link
              to="/company/applicants"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              View All
            </Link>
          </div>

          {applicationsUnavailable ? (
            <EmptyNote message="Recent applicant activity is temporarily unavailable." />
          ) : recentApplications.length === 0 ? (
            <EmptyNote message="No applications have been received on your drives yet." />
          ) : (
            <ul className="space-y-3">
              {recentApplications.map((app) => (
                <li
                  key={app.id}
                  className="flex items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50/70 p-3.5"
                >
                  <div className="min-w-0">
                    <p className="truncate text-sm font-semibold text-slate-900">
                      {app.studentName}
                    </p>
                    <p className="truncate text-xs text-slate-600">
                      {app.jobTitle} · {app.branch || 'N/A'}
                      {app.cgpa !== null && app.cgpa !== undefined
                        ? ` · CGPA ${app.cgpa}`
                        : ''}
                    </p>
                    <p className="mt-0.5 text-[11px] text-slate-500">
                      Applied {formatDateTime(app.appliedAt)}
                    </p>
                  </div>
                  <StatusBadge status={app.status} className="shrink-0" />
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center gap-2 border-b border-slate-100 pb-3">
            <Bell className="h-5 w-5 text-blue-700" />
            <h2 className="text-base font-semibold text-slate-900">Recent Notifications</h2>
          </div>

          <NotificationsList
            notifications={notifications}
            unavailable={notificationsUnavailable}
          />
        </div>
      </section>
    </div>
  );
}

function MetricCard({ title, value, subtitle, icon: Icon, accent }) {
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

function StatPill({ label, value, tone }) {
  const toneClass = {
    emerald: 'border-emerald-200 bg-emerald-50 text-emerald-800',
    blue: 'border-blue-200 bg-blue-50 text-blue-800',
    indigo: 'border-indigo-200 bg-indigo-50 text-indigo-800',
    purple: 'border-purple-200 bg-purple-50 text-purple-800',
    amber: 'border-amber-200 bg-amber-50 text-amber-800',
    red: 'border-red-200 bg-red-50 text-red-800',
    slate: 'border-slate-200 bg-slate-50 text-slate-800',
  }[tone];

  return (
    <div className={`rounded-lg border px-3 py-2.5 ${toneClass}`}>
      <p className="text-[11px] font-medium opacity-85">{label}</p>
      <p className="mt-0.5 text-lg font-bold">{value}</p>
    </div>
  );
}

function NotificationsList({ notifications, unavailable }) {
  if (unavailable) {
    return <EmptyNote message="Notifications are currently unavailable." />;
  }
  if (!notifications || notifications.length === 0) {
    return <EmptyNote message="No recent notifications found." />;
  }

  return (
    <ul className="space-y-3">
      {notifications.map((note) => (
        <li
          key={note.id}
          className="rounded-lg border border-slate-100 bg-slate-50/70 p-3.5"
        >
          <div className="flex items-start justify-between gap-2">
            <p className="text-sm font-semibold text-slate-900">{note.title}</p>
            {!note.isRead && (
              <span className="mt-1 h-2 w-2 shrink-0 rounded-full bg-blue-600" />
            )}
          </div>
          <p className="mt-1 text-xs leading-relaxed text-slate-600">{note.message}</p>
          <p className="mt-1 text-[11px] text-slate-500">
            {formatDateTime(note.createdAt)}
          </p>
        </li>
      ))}
    </ul>
  );
}

function EmptyNote({ message }) {
  return (
    <div className="rounded-lg border border-dashed border-slate-200 bg-slate-50 px-4 py-7 text-center text-sm text-slate-500">
      {message}
    </div>
  );
}

function CompanyDashboardSkeleton() {
  return (
    <div className="mx-auto max-w-7xl animate-pulse space-y-6">
      <div className="h-36 rounded-xl border border-slate-200 bg-white" />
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
