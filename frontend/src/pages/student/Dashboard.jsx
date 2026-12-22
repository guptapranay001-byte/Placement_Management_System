import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Briefcase,
  Calendar,
  Award,
  Bell,
  FileText,
  Compass,
  AlertTriangle,
  ArrowRight,
  UserCheck,
  MapPin,
  Video,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { dashboardService } from '../../services/dashboardService';
import { placementService } from '../../services/placementService';
import { applicationService } from '../../services/applicationService';
import { parseApiError } from '../../utils/apiError';
import { getSafeExternalUrl } from '../../utils/urlUtils';
import { DriveCard } from '../../features/placement/DriveCard';
import {
  STATUS_BADGE_MAP,
  formatDateTime,
  formatEnumLabel,
} from '../../features/placement/driveFormatters';

export default function Dashboard() {
  const { user } = useAuth();

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [profileMissing, setProfileMissing] = useState(false);
  const [dashboard, setDashboard] = useState(null);
  const [openDrives, setOpenDrives] = useState([]);
  const [appliedDriveMap, setAppliedDriveMap] = useState({});

  const loadDashboardData = useCallback(async () => {
    setLoading(true);
    setError('');
    setProfileMissing(false);

    const [dashRes, drivesRes, appsRes] = await Promise.allSettled([
      dashboardService.getStudentDashboard(),
      placementService.getOpenDrives({ page: 0, size: 4 }),
      applicationService.getMyApplications({ page: 0, size: 50 }),
    ]);

    if (dashRes.status === 'fulfilled') {
      setDashboard(dashRes.value);
    } else if (dashRes.reason?.response?.status === 404) {
      setProfileMissing(true);
      setDashboard(null);
    } else {
      const parsed = parseApiError(dashRes.reason, 'Unable to load student dashboard');
      setError(parsed.message);
    }

    if (drivesRes.status === 'fulfilled') {
      setOpenDrives(drivesRes.value?.content || []);
    } else {
      setOpenDrives([]);
    }

    if (appsRes.status === 'fulfilled') {
      const map = {};
      for (const app of appsRes.value?.content || []) {
        map[app.driveId] = app.status;
      }
      setAppliedDriveMap(map);
    } else {
      setAppliedDriveMap({});
    }

    setLoading(false);
  }, []);

  useEffect(() => {
    loadDashboardData();
  }, [loadDashboardData]);

  if (loading) {
    return <DashboardSkeleton />;
  }

  if (error && !dashboard && !profileMissing) {
    return (
      <div className="rounded-xl border border-red-200 bg-red-50 p-6">
        <div className="flex items-start gap-3">
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" />
          <div>
            <h2 className="text-sm font-semibold text-red-900">Unable to Load Dashboard</h2>
            <p className="mt-1 text-sm text-red-700">{error}</p>
            <button
              type="button"
              onClick={loadDashboardData}
              className="mt-3 rounded-lg bg-red-700 px-4 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
            >
              Retry
            </button>
          </div>
        </div>
      </div>
    );
  }

  const profile = dashboard?.profile;
  const applications = dashboard?.applications;
  const interviews = dashboard?.interviews;
  const offers = dashboard?.offers;
  const drivesSummary = dashboard?.placementDrives;

  const recentApplications = dashboard?.recentApplications || [];
  const upcomingInterviews = dashboard?.upcomingInterviews || [];
  const recentOffers = dashboard?.recentOffers || [];
  const recentNotifications = dashboard?.recentNotifications || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      {/* Welcome & Profile Progress */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-5 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <p className="text-xs font-semibold uppercase tracking-wide text-blue-700">
              Student Workspace
            </p>
            <h1 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">
              Welcome back, {user?.fullName || 'Student'}
            </h1>
            <p className="mt-1 text-sm text-slate-600">
              Track your eligibility, active applications, interviews, and offers in one place.
            </p>

            {profileMissing ? (
              <div className="mt-4 flex flex-wrap items-center gap-3 rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900">
                <span>
                  Your student profile has not been created yet. Complete your profile to check eligibility and apply for drives.
                </span>
                <Link
                  to="/student/profile"
                  className="inline-flex items-center gap-1 rounded-lg bg-blue-700 px-3.5 py-1.5 text-xs font-semibold text-white hover:bg-blue-800"
                >
                  Create Profile
                  <ArrowRight className="h-3.5 w-3.5" />
                </Link>
              </div>
            ) : (
              <div className="mt-3 flex flex-wrap items-center gap-2">
                <span
                  className={`inline-flex items-center gap-1 rounded-full border px-3 py-1 text-xs font-semibold ${
                    STATUS_BADGE_MAP[profile?.verificationStatus] || STATUS_BADGE_MAP.PENDING
                  }`}
                >
                  <UserCheck className="h-3.5 w-3.5" />
                  Verification: {formatEnumLabel(profile?.verificationStatus)}
                </span>
                <span
                  className={`inline-flex items-center gap-1 rounded-full border px-3 py-1 text-xs font-semibold ${
                    STATUS_BADGE_MAP[profile?.placementStatus] || STATUS_BADGE_MAP.UNPLACED
                  }`}
                >
                  <Briefcase className="h-3.5 w-3.5" />
                  Placement: {formatEnumLabel(profile?.placementStatus)}
                </span>
              </div>
            )}
          </div>

          <div className="w-full rounded-xl border border-slate-100 bg-slate-50 p-4 lg:w-80">
            <div className="flex items-center justify-between text-sm">
              <span className="font-medium text-slate-700">Profile Completion</span>
              <span className="font-bold text-blue-700">
                {profileMissing ? '0%' : `${profile?.profileCompletionPercentage ?? 0}%`}
              </span>
            </div>
            <div className="mt-2 h-2.5 w-full overflow-hidden rounded-full bg-slate-200">
              <div
                className="h-full rounded-full bg-blue-700 transition-all duration-300"
                style={{
                  width: `${
                    profileMissing
                      ? 0
                      : Math.min(100, Math.max(0, profile?.profileCompletionPercentage ?? 0))
                  }%`,
                }}
              />
            </div>
            <div className="mt-2.5 flex items-center justify-between text-xs text-slate-500">
              <span>
                {profileMissing
                  ? 'Not created yet'
                  : `${drivesSummary?.totalEligibleDrives ?? 0} eligible open drives`}
              </span>
              <Link to="/student/profile" className="font-semibold text-blue-700 hover:underline">
                {profileMissing ? 'Set up profile' : 'Update profile'}
              </Link>
            </div>
          </div>
        </div>
      </section>

      {/* KPI Cards */}
      <section className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <KpiCard
          title="Total Applications"
          value={profileMissing ? '—' : applications?.totalApplications ?? 0}
          subtitle={
            profileMissing
              ? 'Create profile first'
              : `${applications?.shortlisted ?? 0} shortlisted · ${applications?.selected ?? 0} selected${
                  (applications?.cancelled ?? 0) > 0
                    ? ` · ${applications.cancelled} cancelled`
                    : ''
                }`
          }
          icon={FileText}
          accent="blue"
        />
        <KpiCard
          title="Upcoming Interviews"
          value={profileMissing ? '—' : interviews?.upcomingInterviews ?? 0}
          subtitle={
            profileMissing
              ? 'No interviews yet'
              : `${interviews?.totalInterviews ?? 0} total · ${
                  interviews?.completedInterviews ?? 0
                } completed${
                  (interviews?.overdueInterviews ?? 0) > 0
                    ? ` · ${interviews.overdueInterviews} overdue`
                    : ''
                }${
                  (interviews?.noShowInterviews ?? 0) > 0
                    ? ` · ${interviews.noShowInterviews} no-show`
                    : ''
                }`
          }
          icon={Calendar}
          accent="purple"
        />
        <KpiCard
          title="Pending Offers"
          value={profileMissing ? '—' : offers?.pendingOffers ?? 0}
          subtitle={
            profileMissing
              ? 'No offers yet'
              : `${offers?.acceptedOffers ?? 0} accepted · ${
                  offers?.rejectedOffers ?? 0
                } rejected · ${offers?.expiredOffers ?? 0} expired · ${
                  offers?.withdrawnOffers ?? 0
                } withdrawn (${offers?.totalReceivedOffers ?? 0} total)`
          }
          icon={Award}
          accent="emerald"
        />
        <KpiCard
          title="Open Drives"
          value={profileMissing ? openDrives.length : drivesSummary?.totalCurrentlyOpenDrives ?? 0}
          subtitle={
            profileMissing
              ? 'Complete profile to evaluate eligibility'
              : `${drivesSummary?.totalEligibleDrives ?? 0} eligible for your profile`
          }
          icon={Compass}
          accent="amber"
        />
      </section>

      {/* Recommended / Open Placement Drives */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="mb-4 flex items-center justify-between gap-4 border-b border-slate-100 pb-3">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Open Placement Drives</h2>
            <p className="text-xs text-slate-500">
              Currently active campus opportunities open for applications.
            </p>
          </div>
          <Link
            to="/student/drives"
            className="inline-flex items-center gap-1 text-xs font-semibold text-blue-700 hover:underline"
          >
            Browse All Drives
            <ArrowRight className="h-3.5 w-3.5" />
          </Link>
        </div>

        {openDrives.length === 0 ? (
          <EmptyState message="No open placement drives are currently available." />
        ) : (
          <div className="grid grid-cols-1 gap-4 md:grid-cols-2">
            {openDrives.map((drive) => (
              <DriveCard
                key={drive.id}
                drive={drive}
                appliedStatus={appliedDriveMap[drive.id]}
              />
            ))}
          </div>
        )}
      </section>

      {/* Activity Grid: Interviews, Offers, Applications, Notifications */}
      <section className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        {/* Upcoming Interviews */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Calendar className="h-5 w-5 text-purple-700" />
              <h2 className="text-base font-semibold text-slate-900">Upcoming Interviews</h2>
            </div>
            <Link
              to="/student/interviews"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              View All
            </Link>
          </div>

          {upcomingInterviews.length === 0 ? (
            <EmptyState message="No upcoming interviews scheduled." />
          ) : (
            <ul className="space-y-3">
              {upcomingInterviews.map((item) => (
                <li
                  key={item.interviewId}
                  className="rounded-lg border border-slate-100 bg-slate-50/70 p-3.5"
                >
                  <div className="flex items-start justify-between gap-2">
                    <div>
                      <p className="text-sm font-semibold text-slate-900">
                        {item.companyName} — {item.jobTitle}
                      </p>
                      <p className="text-xs text-slate-600">
                        Round {item.roundNumber}: {item.roundName} ({formatEnumLabel(item.interviewType)})
                      </p>
                    </div>
                    <span
                      className={`rounded-full border px-2 py-0.5 text-[11px] font-medium ${
                        STATUS_BADGE_MAP[item.status] || STATUS_BADGE_MAP.SCHEDULED
                      }`}
                    >
                      {formatEnumLabel(item.status)}
                    </span>
                  </div>
                  <div className="mt-2 flex flex-wrap items-center gap-3 text-xs text-slate-600">
                    <span>{formatDateTime(item.scheduledAt)} ({item.durationMinutes} min)</span>
                    {item.interviewMode === 'ONLINE' ? (
                      (() => {
                        const safeMeetingUrl = getSafeExternalUrl(item.meetingLink);
                        if (!safeMeetingUrl) {
                          return <span>Online</span>;
                        }
                        return (
                          <a
                            href={safeMeetingUrl}
                            target="_blank"
                            rel="noopener noreferrer"
                            className="inline-flex items-center gap-1 font-medium text-blue-700 hover:underline"
                          >
                            <Video className="h-3.5 w-3.5" />
                            Join link
                          </a>
                        );
                      })()
                    ) : (
                      <span className="inline-flex items-center gap-1">
                        <MapPin className="h-3.5 w-3.5" />
                        {item.interviewLocation || 'Offline Venue'}
                      </span>
                    )}
                  </div>
                </li>
              ))}
            </ul>
          )}
        </div>

        {/* Recent Applications */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <FileText className="h-5 w-5 text-blue-700" />
              <h2 className="text-base font-semibold text-slate-900">Recent Applications</h2>
            </div>
            <Link
              to="/student/applications"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              View All
            </Link>
          </div>

          {recentApplications.length === 0 ? (
            <EmptyState message="You have not applied to any placement drives yet." />
          ) : (
            <ul className="space-y-3">
              {recentApplications.map((app) => (
                <li
                  key={app.applicationId}
                  className="flex items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50/70 p-3.5"
                >
                  <div>
                    <p className="text-sm font-semibold text-slate-900">{app.jobTitle}</p>
                    <p className="text-xs text-slate-600">
                      {app.companyName} · Applied {formatDateTime(app.appliedAt)}
                    </p>
                  </div>
                  <span
                    className={`shrink-0 rounded-full border px-2.5 py-0.5 text-xs font-medium ${
                      STATUS_BADGE_MAP[app.status] || STATUS_BADGE_MAP.APPLIED
                    }`}
                  >
                    {formatEnumLabel(app.status)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </div>

        {/* Recent Offers */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Award className="h-5 w-5 text-emerald-700" />
              <h2 className="text-base font-semibold text-slate-900">Recent Offers</h2>
            </div>
            <Link
              to="/student/offers"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              View All
            </Link>
          </div>

          {recentOffers.length === 0 ? (
            <EmptyState message="No placement offers received yet." />
          ) : (
            <ul className="space-y-3">
              {recentOffers.map((offer) => (
                <li
                  key={offer.offerId}
                  className="flex items-center justify-between gap-3 rounded-lg border border-slate-100 bg-slate-50/70 p-3.5"
                >
                  <div>
                    <p className="text-sm font-semibold text-slate-900">
                      {offer.companyName} — {offer.jobTitle}
                    </p>
                    <p className="text-xs text-slate-600">
                      CTC: {offer.ctcLpa} LPA · Expires {formatDateTime(offer.offerExpiryDate)}
                    </p>
                  </div>
                  <span
                    className={`shrink-0 rounded-full border px-2.5 py-0.5 text-xs font-medium ${
                      STATUS_BADGE_MAP[offer.status] || STATUS_BADGE_MAP.PENDING
                    }`}
                  >
                    {formatEnumLabel(offer.status)}
                  </span>
                </li>
              ))}
            </ul>
          )}
        </div>

        {/* Recent Notifications */}
        <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <div className="flex items-center gap-2">
              <Bell className="h-5 w-5 text-amber-600" />
              <h2 className="text-base font-semibold text-slate-900">Recent Notifications</h2>
            </div>
            <Link
              to="/student/notifications"
              className="text-xs font-semibold text-blue-700 hover:underline"
            >
              View All
            </Link>
          </div>

          {recentNotifications.length === 0 ? (
            <EmptyState message="No notifications yet." />
          ) : (
            <ul className="space-y-3">
              {recentNotifications.map((notif) => (
                <li
                  key={notif.notificationId}
                  className="rounded-lg border border-slate-100 bg-slate-50/70 p-3.5"
                >
                  <div className="flex items-start justify-between gap-2">
                    <p className="text-sm font-semibold text-slate-900">{notif.title}</p>
                    {!notif.isRead && (
                      <span className="mt-1 h-2 w-2 shrink-0 rounded-full bg-blue-600" />
                    )}
                  </div>
                  <p className="mt-1 text-xs text-slate-600">{notif.message}</p>
                  <p className="mt-1.5 text-[11px] text-slate-400">
                    {formatDateTime(notif.createdAt)}
                  </p>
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
  const accentStyles = {
    blue: 'bg-blue-50 text-blue-700',
    purple: 'bg-purple-50 text-purple-700',
    emerald: 'bg-emerald-50 text-emerald-700',
    amber: 'bg-amber-50 text-amber-700',
  };

  return (
    <div className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
      <div className="flex items-center justify-between">
        <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
          {title}
        </span>
        <div className={`rounded-lg p-2 ${accentStyles[accent] || accentStyles.blue}`}>
          <Icon className="h-4 w-4" />
        </div>
      </div>
      <p className="mt-3 text-2xl font-bold text-slate-900">{value}</p>
      <p className="mt-1 text-xs text-slate-500">{subtitle}</p>
    </div>
  );
}

function EmptyState({ message }) {
  return (
    <div className="rounded-lg border border-dashed border-slate-200 bg-slate-50/50 px-4 py-6 text-center text-xs text-slate-500">
      {message}
    </div>
  );
}

function DashboardSkeleton() {
  return (
    <div className="mx-auto max-w-7xl animate-pulse space-y-6">
      <div className="h-36 rounded-xl border border-slate-200 bg-white" />
      <div className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {[1, 2, 3, 4].map((i) => (
          <div key={i} className="h-28 rounded-xl border border-slate-200 bg-white" />
        ))}
      </div>
      <div className="h-64 rounded-xl border border-slate-200 bg-white" />
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-2">
        {[1, 2, 3, 4].map((i) => (
          <div key={i} className="h-48 rounded-xl border border-slate-200 bg-white" />
        ))}
      </div>
    </div>
  );
}
