import { useCallback, useEffect, useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  Building2,
  MapPin,
  Briefcase,
  IndianRupee,
  CalendarClock,
  GraduationCap,
  Users,
  CheckCircle2,
  XCircle,
  AlertTriangle,
  RefreshCw,
  Send,
  Info,
  Loader2,
} from 'lucide-react';
import { placementService } from '../../services/placementService';
import { applicationService } from '../../services/applicationService';
import { parseApiError } from '../../utils/apiError';
import {
  STATUS_BADGE_MAP,
  formatCompensation,
  formatDateTime,
  formatEnumLabel,
} from '../../features/placement/driveFormatters';

export default function DriveDetails() {
  const { driveId } = useParams();
  const location = useLocation();
  const initialDriveFromState =
    location.state?.drive && String(location.state.drive.id) === String(driveId)
      ? location.state.drive
      : null;

  const [drive, setDrive] = useState(initialDriveFromState);
  const [eligibility, setEligibility] = useState(null);
  const [existingApplication, setExistingApplication] = useState(null);

  const [loading, setLoading] = useState(true);
  const [checkingEligibility, setCheckingEligibility] = useState(false);
  const [applying, setApplying] = useState(false);

  const [error, setError] = useState('');
  const [eligibilityError, setEligibilityError] = useState('');
  const [applyError, setApplyError] = useState('');
  const [applySuccess, setApplySuccess] = useState('');

  const loadDriveDetails = useCallback(async () => {
    setLoading(true);
    setError('');
    setEligibilityError('');

    const [driveRes, eligRes, appsRes] = await Promise.allSettled([
      initialDriveFromState
        ? Promise.resolve(initialDriveFromState)
        : placementService.findOpenDriveByIdForStudent(driveId),
      placementService.checkEligibility(driveId),
      applicationService.getMyApplications({ driveId: Number(driveId), page: 0, size: 5 }),
    ]);

    const resolvedDrive = driveRes.status === 'fulfilled' ? driveRes.value : null;
    setDrive(resolvedDrive);

    if (eligRes.status === 'fulfilled') {
      setEligibility(eligRes.value);
    } else {
      const parsedEligErr = parseApiError(
        eligRes.reason,
        'Unable to evaluate eligibility for this drive'
      );
      setEligibility(null);
      setEligibilityError(parsedEligErr.message);
      if (!resolvedDrive) {
        setError(parsedEligErr.message);
      }
    }

    if (appsRes.status === 'fulfilled') {
      const matches = appsRes.value?.content || [];
      setExistingApplication(
        matches.find((app) => String(app.driveId) === String(driveId)) || null
      );
    } else {
      setExistingApplication(null);
    }

    setLoading(false);
  }, [driveId, initialDriveFromState]);

  useEffect(() => {
    loadDriveDetails();
  }, [loadDriveDetails]);

  const handleRecheckEligibility = async () => {
    setCheckingEligibility(true);
    setEligibilityError('');
    try {
      const fresh = await placementService.checkEligibility(driveId);
      setEligibility(fresh);
    } catch (err) {
      const parsed = parseApiError(err, 'Failed to check drive eligibility');
      setEligibilityError(parsed.message);
    } finally {
      setCheckingEligibility(false);
    }
  };

  const isDriveOpen = drive
    ? drive.status === 'OPEN' && drive.applicationWindowOpen
    : Boolean(eligibility?.applicationWindowOpen);

  const canApply =
    !existingApplication &&
    Boolean(eligibility?.eligible) &&
    isDriveOpen &&
    !applying;

  const handleApply = async () => {
    if (!canApply) return;
    setApplying(true);
    setApplyError('');
    setApplySuccess('');

    try {
      const created = await applicationService.applyToDrive(Number(driveId));
      setExistingApplication(created);
      setApplySuccess(
        `Application submitted for ${created.jobTitle || eligibility?.jobTitle || 'this drive'} at ${
          created.companyName || eligibility?.companyName || 'the company'
        }.`
      );
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to submit application');
      setApplyError(parsed.message);
    } finally {
      setApplying(false);
    }
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-5xl animate-pulse space-y-6">
        <div className="h-44 rounded-xl border border-slate-200 bg-white" />
        <div className="h-64 rounded-xl border border-slate-200 bg-white" />
      </div>
    );
  }

  if (error && !drive && !eligibility) {
    return (
      <div className="mx-auto max-w-3xl space-y-4">
        <Link
          to="/student/drives"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Placement Drives
        </Link>
        <div className="rounded-xl border border-red-200 bg-red-50 p-6">
          <div className="flex items-start gap-3">
            <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" />
            <div>
              <h1 className="text-base font-semibold text-red-900">Drive Unavailable</h1>
              <p className="mt-1 text-sm text-red-700">{error}</p>
            </div>
          </div>
        </div>
      </div>
    );
  }

  const companyName = drive?.companyName || eligibility?.companyName || 'Recruiting Company';
  const jobTitle = drive?.jobTitle || eligibility?.jobTitle || `Placement Drive #${driveId}`;
  const allSkillsFromEligibility = [
    ...(eligibility?.matchedSkills || []).map((skill) => ({ skill, matched: true })),
    ...(eligibility?.missingSkills || []).map((skill) => ({ skill, matched: false })),
  ];

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      <div className="flex items-center justify-between gap-4">
        <Link
          to="/student/drives"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Placement Drives
        </Link>
        <button
          type="button"
          onClick={handleRecheckEligibility}
          disabled={checkingEligibility}
          className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-60"
        >
          <RefreshCw className={`h-3.5 w-3.5 ${checkingEligibility ? 'animate-spin' : ''}`} />
          Re-check Eligibility
        </button>
      </div>

      {/* Feedback Alerts */}
      {applySuccess && (
        <div className="flex flex-col justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-900 sm:flex-row sm:items-center">
          <div className="flex items-center gap-2">
            <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
            <span>{applySuccess}</span>
          </div>
          <Link
            to="/student/applications"
            className="text-xs font-semibold text-emerald-800 underline"
          >
            View My Applications
          </Link>
        </div>
      )}

      {applyError && (
        <div className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
          <span>{applyError}</span>
        </div>
      )}

      {/* Header & Apply CTA Card */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-5 lg:flex-row lg:items-start lg:justify-between">
          <div className="flex items-start gap-4">
            {drive?.companyLogoUrl ? (
              <img
                src={drive.companyLogoUrl}
                alt={companyName}
                className="h-14 w-14 rounded-xl border border-slate-200 object-cover"
              />
            ) : (
              <div className="flex h-14 w-14 shrink-0 items-center justify-center rounded-xl bg-blue-50 text-blue-700">
                <Building2 className="h-7 w-7" />
              </div>
            )}
            <div>
              <p className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                {companyName}
              </p>
              <h1 className="mt-0.5 text-2xl font-bold text-slate-900">{jobTitle}</h1>
              <div className="mt-2 flex flex-wrap items-center gap-2">
                {drive?.status && (
                  <span
                    className={`rounded-full border px-2.5 py-0.5 text-xs font-semibold ${
                      STATUS_BADGE_MAP[drive.status] || STATUS_BADGE_MAP.OPEN
                    }`}
                  >
                    {formatEnumLabel(drive.status)}
                  </span>
                )}
                {drive?.employmentType && (
                  <span className="rounded-full border border-slate-200 bg-slate-50 px-2.5 py-0.5 text-xs font-medium text-slate-700">
                    {formatEnumLabel(drive.employmentType)}
                  </span>
                )}
                {drive?.workMode && (
                  <span className="rounded-full border border-slate-200 bg-slate-50 px-2.5 py-0.5 text-xs font-medium text-slate-700">
                    {formatEnumLabel(drive.workMode)}
                  </span>
                )}
                {existingApplication && (
                  <span
                    className={`rounded-full border px-2.5 py-0.5 text-xs font-semibold ${
                      STATUS_BADGE_MAP[existingApplication.status] || STATUS_BADGE_MAP.APPLIED
                    }`}
                  >
                    Application: {formatEnumLabel(existingApplication.status)}
                  </span>
                )}
              </div>
            </div>
          </div>

          <div className="flex flex-col items-stretch gap-2 lg:items-end">
            {existingApplication ? (
              <div className="rounded-lg border border-blue-200 bg-blue-50 px-4 py-2.5 text-xs text-blue-900">
                Already submitted ({formatEnumLabel(existingApplication.status)})
                {existingApplication.appliedAt && ` on ${formatDateTime(existingApplication.appliedAt)}`}
              </div>
            ) : (
              <button
                type="button"
                disabled={!canApply}
                onClick={handleApply}
                className="inline-flex items-center justify-center gap-2 rounded-lg bg-blue-700 px-5 py-2.5 text-sm font-semibold text-white hover:bg-blue-800 disabled:cursor-not-allowed disabled:bg-slate-300"
              >
                {applying ? (
                  <Loader2 className="h-4 w-4 animate-spin" />
                ) : (
                  <Send className="h-4 w-4" />
                )}
                {applying ? 'Submitting Application...' : 'Apply Now'}
              </button>
            )}

            {!existingApplication && !isDriveOpen && (
              <span className="text-xs text-red-600">
                Applications are not currently open for this drive.
              </span>
            )}
          </div>
        </div>

        {/* Key Metrics */}
        {drive ? (
          <div className="mt-6 grid grid-cols-1 gap-4 border-t border-slate-100 pt-5 sm:grid-cols-2 lg:grid-cols-4">
            <DetailStat
              icon={IndianRupee}
              label="Compensation"
              value={formatCompensation(drive)}
            />
            <DetailStat
              icon={MapPin}
              label="Location"
              value={`${drive.jobLocation} (${formatEnumLabel(drive.workMode)})`}
            />
            <DetailStat
              icon={Users}
              label="Vacancies"
              value={`${drive.vacancies ?? 'N/A'}`}
            />
            <DetailStat
              icon={CalendarClock}
              label="Application Closes"
              value={formatDateTime(drive.applicationClosingDate)}
            />
          </div>
        ) : (
          <div className="mt-5 flex items-start gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3.5 py-2.5 text-xs text-amber-800">
            <Info className="mt-0.5 h-4 w-4 shrink-0 text-amber-600" />
            <span>
              Detailed open-drive metadata is only available while the drive is currently open (`GET /drives/open`).
            </span>
          </div>
        )}
      </section>

      {/* Drive Overview & Criteria */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <section className="space-y-5 rounded-xl border border-slate-200 bg-white p-6 shadow-sm lg:col-span-2">
          <div>
            <h2 className="text-base font-semibold text-slate-900">
              Drive Criteria & Role Overview
            </h2>
            <p className="mt-1 text-xs text-slate-500">
              Student-accessible summary attributes and academic requirements.
            </p>
          </div>

          {drive && (
            <div className="grid grid-cols-1 gap-4 rounded-lg border border-slate-100 bg-slate-50/70 p-4 sm:grid-cols-2">
              <div>
                <p className="text-xs font-medium text-slate-500">Minimum CGPA</p>
                <p className="mt-0.5 text-sm font-semibold text-slate-900">{drive.minCgpa}</p>
              </div>
              <div>
                <p className="text-xs font-medium text-slate-500">Max Active Backlogs</p>
                <p className="mt-0.5 text-sm font-semibold text-slate-900">
                  {drive.maxActiveBacklogs}
                </p>
              </div>
              <div>
                <p className="text-xs font-medium text-slate-500">Opening Date</p>
                <p className="mt-0.5 text-sm font-medium text-slate-800">
                  {formatDateTime(drive.applicationOpeningDate)}
                </p>
              </div>
              <div>
                <p className="text-xs font-medium text-slate-500">Closing Date</p>
                <p className="mt-0.5 text-sm font-medium text-slate-800">
                  {formatDateTime(drive.applicationClosingDate)}
                </p>
              </div>
              <div>
                <p className="text-xs font-medium text-slate-500">Eligible Branches</p>
                <div className="mt-1.5 flex flex-wrap gap-1.5">
                  {drive.eligibleBranches?.length > 0 ? (
                    drive.eligibleBranches.map((b) => (
                      <span
                        key={b}
                        className="rounded-md bg-white px-2 py-0.5 text-xs font-medium text-slate-700 shadow-xs"
                      >
                        {b}
                      </span>
                    ))
                  ) : (
                    <span className="text-xs text-slate-500">All branches</span>
                  )}
                </div>
              </div>
              <div>
                <p className="text-xs font-medium text-slate-500">Eligible Graduation Years</p>
                <div className="mt-1.5 flex flex-wrap gap-1.5">
                  {drive.eligibleGraduationYears?.length > 0 ? (
                    drive.eligibleGraduationYears.map((yr) => (
                      <span
                        key={yr}
                        className="rounded-md bg-blue-50 px-2 py-0.5 text-xs font-medium text-blue-800"
                      >
                        {yr}
                      </span>
                    ))
                  ) : (
                    <span className="text-xs text-slate-500">All batches</span>
                  )}
                </div>
              </div>
            </div>
          )}

          {/* Required Skills (from DriveEligibilityResponse) */}
          <div>
            <h3 className="text-sm font-semibold text-slate-900">Required Skills Match</h3>
            {allSkillsFromEligibility.length === 0 ? (
              <p className="mt-1 text-xs text-slate-500">
                No specific required skills listed or eligibility check pending.
              </p>
            ) : (
              <div className="mt-2 flex flex-wrap gap-2">
                {allSkillsFromEligibility.map(({ skill, matched }) => (
                  <span
                    key={skill}
                    className={`inline-flex items-center gap-1 rounded-full border px-3 py-1 text-xs font-medium ${
                      matched
                        ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                        : 'border-red-200 bg-red-50 text-red-700'
                    }`}
                  >
                    {matched ? (
                      <CheckCircle2 className="h-3.5 w-3.5" />
                    ) : (
                      <XCircle className="h-3.5 w-3.5" />
                    )}
                    {skill}
                  </span>
                ))}
              </div>
            )}
          </div>

          <div className="flex items-start gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2.5 text-xs text-slate-600">
            <Info className="mt-0.5 h-4 w-4 shrink-0 text-slate-500" />
            <span>
              Extended role description, selection rounds, and salary breakdown from the admin-only `/drives/{driveId}` endpoint are not exposed directly on the student `/drives/open` endpoint.
            </span>
          </div>
        </section>

        {/* Live Eligibility Breakdown */}
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <h2 className="text-base font-semibold text-slate-900">Eligibility Check</h2>
            {eligibility && (
              <span
                className={`inline-flex items-center gap-1 rounded-full border px-2.5 py-0.5 text-xs font-semibold ${
                  eligibility.eligible
                    ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
                    : 'border-red-200 bg-red-50 text-red-700'
                }`}
              >
                {eligibility.eligible ? (
                  <>
                    <CheckCircle2 className="h-3.5 w-3.5" />
                    Eligible
                  </>
                ) : (
                  <>
                    <XCircle className="h-3.5 w-3.5" />
                    Not Eligible
                  </>
                )}
              </span>
            )}
          </div>

          {eligibilityError ? (
            <div className="space-y-3 rounded-lg bg-amber-50 p-3 text-xs text-amber-900">
              <p>{eligibilityError}</p>
              <Link
                to="/student/profile"
                className="inline-block font-semibold text-blue-700 hover:underline"
              >
                Go to Student Profile
              </Link>
            </div>
          ) : eligibility ? (
            <div className="space-y-3">
              <ul className="space-y-2 text-xs">
                <EligibilityRow label="Application Window" passed={eligibility.applicationWindowOpen} />
                <EligibilityRow label="Profile Verified" passed={eligibility.verificationPassed} />
                <EligibilityRow label="Unplaced Status" passed={eligibility.placementStatusPassed} />
                <EligibilityRow label="Minimum CGPA" passed={eligibility.cgpaPassed} />
                <EligibilityRow label="Active Backlogs" passed={eligibility.backlogsPassed} />
                <EligibilityRow label="Branch Match" passed={eligibility.branchPassed} />
                <EligibilityRow label="Graduation Year" passed={eligibility.graduationYearPassed} />
                <EligibilityRow label="Required Skills" passed={eligibility.skillsPassed} />
              </ul>

              {eligibility.reasons?.length > 0 && (
                <div className="mt-4 rounded-lg border border-red-200 bg-red-50 p-3">
                  <p className="text-xs font-semibold text-red-900">Eligibility Requirements Not Met:</p>
                  <ul className="mt-1.5 list-disc space-y-1 pl-4 text-xs text-red-700">
                    {eligibility.reasons.map((reason, idx) => (
                      <li key={idx}>{reason}</li>
                    ))}
                  </ul>
                  <Link
                    to="/student/profile"
                    className="mt-2 inline-block text-xs font-semibold text-blue-700 hover:underline"
                  >
                    Update Student Profile
                  </Link>
                </div>
              )}
            </div>
          ) : null}
        </section>
      </div>
    </div>
  );
}

function DetailStat({ icon: Icon, label, value }) {
  return (
    <div className="flex items-start gap-2.5">
      <div className="rounded-lg bg-slate-100 p-2 text-slate-600">
        <Icon className="h-4 w-4" />
      </div>
      <div>
        <p className="text-xs font-medium text-slate-500">{label}</p>
        <p className="mt-0.5 text-sm font-semibold text-slate-900">{value}</p>
      </div>
    </div>
  );
}

function EligibilityRow({ label, passed }) {
  return (
    <li className="flex items-center justify-between rounded-lg bg-slate-50 px-3 py-2">
      <span className="font-medium text-slate-700">{label}</span>
      {passed ? (
        <span className="inline-flex items-center gap-1 font-semibold text-emerald-700">
          <CheckCircle2 className="h-3.5 w-3.5" />
          Pass
        </span>
      ) : (
        <span className="inline-flex items-center gap-1 font-semibold text-red-600">
          <XCircle className="h-3.5 w-3.5" />
          Fail
        </span>
      )}
    </li>
  );
}
