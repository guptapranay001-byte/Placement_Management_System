import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import {
  ArrowLeft,
  Building2,
  MapPin,
  IndianRupee,
  CalendarClock,
  Users,
  CheckCircle2,
  XCircle,
  AlertTriangle,
  RefreshCw,
  Send,
  Loader2,
  RotateCcw,
} from 'lucide-react';
import { placementService } from '../../services/placementService';
import { applicationService } from '../../services/applicationService';
import { studentService } from '../../services/studentService';
import {
  STATUS_BADGE_MAP,
  buildEligibilityRequirementItems,
  canStudentApplyToDrive,
  formatCompensation,
  formatDateTime,
  formatEnumLabel,
  formatOfficialEligibleBranches,
  parseSelectionProcessSteps,
  resolveApplicationWindowState,
  resolveStudentDriveError,
  sanitizeStudentActionError,
} from '../../features/placement/driveFormatters';

export default function DriveDetails() {
  const { driveId } = useParams();
  const activeRequestIdRef = useRef(0);
  const applyingRef = useRef(false);

  const [drive, setDrive] = useState(null);
  const [eligibility, setEligibility] = useState(null);
  const [studentProfile, setStudentProfile] = useState(null);
  const [existingApplication, setExistingApplication] = useState(null);

  const [loading, setLoading] = useState(true);
  const [checkingEligibility, setCheckingEligibility] = useState(false);
  const [applying, setApplying] = useState(false);

  const [driveError, setDriveError] = useState(null);
  const [eligibilityError, setEligibilityError] = useState('');
  const [applyError, setApplyError] = useState('');
  const [applySuccess, setApplySuccess] = useState('');

  const loadDriveDetails = useCallback(async () => {
    const requestId = ++activeRequestIdRef.current;

    // Clear previous drive state synchronously so navigating between drive IDs never flashes stale data.
    setLoading(true);
    setDrive(null);
    setEligibility(null);
    setStudentProfile(null);
    setExistingApplication(null);
    setDriveError(null);
    setEligibilityError('');
    setApplyError('');
    setApplySuccess('');

    const [driveRes, eligRes, appsRes, profileRes] = await Promise.allSettled([
      placementService.getOpenDriveById(driveId),
      placementService.checkEligibility(driveId),
      applicationService.getMyApplications({ driveId: Number(driveId), page: 0, size: 5 }),
      studentService.getProfile(),
    ]);

    if (requestId !== activeRequestIdRef.current) {
      return;
    }

    if (driveRes.status === 'fulfilled' && driveRes.value) {
      setDrive(driveRes.value);
    } else {
      setDrive(null);
      setDriveError(
        resolveStudentDriveError(
          driveRes.status === 'rejected' ? driveRes.reason : null
        )
      );
      setLoading(false);
      return;
    }

    if (eligRes.status === 'fulfilled') {
      setEligibility(eligRes.value);
    } else {
      setEligibility(null);
      setEligibilityError(
        sanitizeStudentActionError(
          eligRes.reason,
          'Unable to evaluate eligibility for this drive. Please try again.'
        )
      );
    }

    if (appsRes.status === 'fulfilled') {
      const matches = appsRes.value?.content || [];
      setExistingApplication(
        matches.find((app) => String(app.driveId) === String(driveId)) || null
      );
    } else {
      setExistingApplication(null);
    }

    if (profileRes.status === 'fulfilled') {
      setStudentProfile(profileRes.value || null);
    } else {
      setStudentProfile(null);
    }

    setLoading(false);
  }, [driveId]);

  useEffect(() => {
    loadDriveDetails();
    const eligibilityItems = buildEligibilityRequirementItems({
    drive,
    eligibility,
    studentProfile,
  });
  const metRequirements = eligibilityItems.filter((item) => item.passed);

  return () => {
      activeRequestIdRef.current += 1;
    };
  }, [loadDriveDetails]);

  const handleRecheckEligibility = async () => {
    const requestId = activeRequestIdRef.current;
    setCheckingEligibility(true);
    setEligibilityError('');
    try {
      const fresh = await placementService.checkEligibility(driveId);
      if (requestId !== activeRequestIdRef.current) return;
      setEligibility(fresh);
    } catch (err) {
      if (requestId !== activeRequestIdRef.current) return;
      setEligibilityError(
        sanitizeStudentActionError(err, 'Failed to check drive eligibility. Please try again.')
      );
    } finally {
      if (requestId === activeRequestIdRef.current) {
        setCheckingEligibility(false);
      }
    }
  };

  const windowStatus = resolveApplicationWindowState(drive, eligibility);
  const canApply = canStudentApplyToDrive({
    drive,
    eligibility,
    existingApplication,
    applying,
  });
  const showApplyButton =
    !existingApplication &&
    canStudentApplyToDrive({
      drive,
      eligibility,
      existingApplication: null,
      applying: false,
    });

  const handleApply = async () => {
    if (!canApply || applyingRef.current) return;
    applyingRef.current = true;
    const requestId = activeRequestIdRef.current;
    setApplying(true);
    setApplyError('');
    setApplySuccess('');

    try {
      const created = await applicationService.applyToDrive(Number(driveId));
      if (requestId !== activeRequestIdRef.current) return;
      setExistingApplication(created);
      setApplySuccess(
        `Application submitted for ${created.jobTitle || eligibility?.jobTitle || 'this drive'} at ${
          created.companyName || eligibility?.companyName || 'the company'
        }.`
      );
      try {
        const refreshedApps = await applicationService.getMyApplications({
          driveId: Number(driveId),
          page: 0,
          size: 5,
        });
        if (requestId === activeRequestIdRef.current) {
          const latest = (refreshedApps?.content || []).find(
            (app) => String(app.driveId) === String(driveId)
          );
          if (latest) {
            setExistingApplication(latest);
          }
        }
      } catch {
        // Keep created response when background refresh fails transiently.
      }
    } catch (err) {
      if (requestId !== activeRequestIdRef.current) return;
      setApplyError(
        sanitizeStudentActionError(err, 'Unable to submit application. Please try again.')
      );
    } finally {
      applyingRef.current = false;
      if (requestId === activeRequestIdRef.current) {
        setApplying(false);
      }
    }
  };

  if (loading) {
    const eligibilityItems = buildEligibilityRequirementItems({
    drive,
    eligibility,
    studentProfile,
  });
  const metRequirements = eligibilityItems.filter((item) => item.passed);

  return (
      <div
        role="status"
        aria-live="polite"
        aria-label="Loading placement drive details"
        className="mx-auto max-w-5xl animate-pulse space-y-6"
      >
        <div className="h-44 rounded-xl border border-slate-200 bg-white" />
        <div className="h-64 rounded-xl border border-slate-200 bg-white" />
      </div>
    );
  }

  if (driveError || !drive) {
    const errorInfo = driveError || {
      title: 'Drive Unavailable',
      message: 'This placement drive is currently unavailable.',
      retryable: true,
    };

    const eligibilityItems = buildEligibilityRequirementItems({
    drive,
    eligibility,
    studentProfile,
  });
  const metRequirements = eligibilityItems.filter((item) => item.passed);

  return (
      <div className="mx-auto max-w-3xl space-y-4">
        <Link
          to="/student/drives"
          className="inline-flex items-center gap-1.5 text-sm font-medium text-slate-600 hover:text-slate-900"
        >
          <ArrowLeft className="h-4 w-4" />
          Back to Placement Drives
        </Link>
        <div role="alert" className="rounded-xl border border-red-200 bg-red-50 p-6">
          <div className="flex items-start gap-3">
            <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" />
            <div className="flex-1">
              <h1 className="text-base font-semibold text-red-900">{errorInfo.title}</h1>
              <p className="mt-1 text-sm text-red-700">{errorInfo.message}</p>
              <div className="mt-4 flex flex-wrap items-center gap-2.5">
                {errorInfo.retryable && (
                  <button
                    type="button"
                    onClick={loadDriveDetails}
                    className="inline-flex items-center gap-1.5 rounded-lg bg-red-700 px-3.5 py-2 text-xs font-semibold text-white hover:bg-red-800"
                  >
                    <RotateCcw className="h-3.5 w-3.5" />
                    Retry
                  </button>
                )}
                <Link
                  to="/student/drives"
                  className="inline-flex items-center gap-1.5 rounded-lg border border-red-200 bg-white px-3.5 py-2 text-xs font-semibold text-red-800 hover:bg-red-100/60"
                >
                  Browse Open Drives
                </Link>
              </div>
            </div>
          </div>
        </div>
      </div>
    );
  }

  const companyName = drive.companyName || eligibility?.companyName || 'Recruiting Company';
  const jobTitle = drive.jobTitle || eligibility?.jobTitle || `Placement Drive #${driveId}`;
  const eligibilitySkillBadges = [
    ...(eligibility?.matchedSkills || []).map((skill) => ({ skill, matched: true })),
    ...(eligibility?.missingSkills || []).map((skill) => ({ skill, matched: false })),
  ];
  const fallbackSkills = (drive.requiredSkills || []).map((skill) => ({
    skill,
    matched: null,
  }));
  const selectionSteps = parseSelectionProcessSteps(drive.selectionProcess);
  const officialBranches = formatOfficialEligibleBranches(drive.eligibleBranches);
  const skillTags =
    eligibilitySkillBadges.length > 0 ? eligibilitySkillBadges : fallbackSkills;

  const eligibilityItems = buildEligibilityRequirementItems({
    drive,
    eligibility,
    studentProfile,
  });
  const metRequirements = eligibilityItems.filter((item) => item.passed);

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
                {drive.companyIndustry ? ` · ${drive.companyIndustry}` : ''}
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
                <span
                  role="status"
                  className={`rounded-full border px-2.5 py-0.5 text-xs font-semibold ${windowStatus.badgeClass}`}
                >
                  {windowStatus.label}
                </span>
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
              <div className="space-y-1.5 rounded-lg border border-blue-200 bg-blue-50 px-4 py-2.5 text-xs text-blue-900">
                <p className="font-semibold">
                  Application Status: {formatEnumLabel(existingApplication.status)}
                </p>
                {existingApplication.appliedAt && (
                  <p>Submitted on {formatDateTime(existingApplication.appliedAt)}</p>
                )}
                <Link
                  to="/student/applications"
                  className="inline-block font-semibold text-blue-800 underline"
                >
                  View in My Applications
                </Link>
              </div>
            ) : showApplyButton ? (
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
            ) : (
              <div className="rounded-lg border border-slate-200 bg-slate-50 px-3.5 py-2 text-xs font-medium text-slate-700">
                {windowStatus.state !== 'OPEN'
                  ? windowStatus.state === 'UPCOMING'
                    ? `Applications open on ${formatDateTime(drive.applicationOpeningDate)}`
                    : 'Applications are currently closed for this drive.'
                  : 'Apply is unavailable until all eligibility requirements are met.'}
              </div>
            )}
          </div>
        </div>

        {/* A. Drive Overview Key Facts */}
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
            label="Application Window"
            value={`${formatDateTime(drive.applicationOpeningDate)} – ${formatDateTime(
              drive.applicationClosingDate
            )}`}
          />
        </div>
      </section>

      {/* Main Content Sections & Live Eligibility */}
      <div className="grid grid-cols-1 gap-6 lg:grid-cols-3">
        <div className="space-y-6 lg:col-span-2">
          {/* B. Job Description */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-base font-semibold text-slate-900">Job Description</h2>
            {drive.jobDescription ? (
              <p className="mt-3 whitespace-pre-line text-sm leading-relaxed text-slate-700">
                {drive.jobDescription}
              </p>
            ) : (
              <p className="mt-2 text-sm text-slate-500">
                No detailed job description provided.
              </p>
            )}
          </section>

          {/* C. Compensation */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-base font-semibold text-slate-900">Compensation</h2>
            <dl className="mt-3 grid grid-cols-1 gap-4 sm:grid-cols-2">
              <div className="rounded-lg border border-slate-100 bg-slate-50/70 p-3.5">
                <dt className="text-xs font-medium text-slate-500">Package / Stipend</dt>
                <dd className="mt-1 text-sm font-semibold text-slate-900">
                  {formatCompensation(drive)}
                </dd>
              </div>
              {drive.salaryDetails && (
                <div className="rounded-lg border border-slate-100 bg-slate-50/70 p-3.5">
                  <dt className="text-xs font-medium text-slate-500">
                    Additional Salary Details
                  </dt>
                  <dd className="mt-1 whitespace-pre-line text-sm text-slate-800">
                    {drive.salaryDetails}
                  </dd>
                </div>
              )}
            </dl>
          </section>

          {/* D. Required Skills */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-base font-semibold text-slate-900">Required Skills</h2>
            {skillTags.length === 0 ? (
              <p className="mt-2 text-sm text-slate-500">
                No specific required skills listed for this drive.
              </p>
            ) : (
              <div className="mt-3 flex flex-wrap gap-2">
                {skillTags.map(({ skill, matched }) => (
                  <span
                    key={skill}
                    className={`inline-flex items-center gap-1 rounded-full border px-3 py-1 text-xs font-medium ${
                      matched === true
                        ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                        : matched === false
                          ? 'border-red-200 bg-red-50 text-red-700'
                          : 'border-slate-200 bg-slate-50 text-slate-700'
                    }`}
                  >
                    {matched === true && <CheckCircle2 className="h-3.5 w-3.5" />}
                    {matched === false && <XCircle className="h-3.5 w-3.5" />}
                    {skill}
                  </span>
                ))}
              </div>
            )}
          </section>

          {/* E. Selection Process */}
          {selectionSteps.length > 0 && (
            <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
              <h2 className="text-base font-semibold text-slate-900">Selection Process</h2>
              <ol className="mt-3 grid grid-cols-1 gap-2.5 sm:grid-cols-2">
                {selectionSteps.map((step, index) => (
                  <li
                    key={`${index}-${step}`}
                    className="flex items-start gap-3 rounded-lg border border-slate-100 bg-slate-50/70 p-3"
                  >
                    <span className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full bg-blue-700 text-xs font-bold text-white">
                      {index + 1}
                    </span>
                    <span className="pt-0.5 text-sm font-medium text-slate-800">{step}</span>
                  </li>
                ))}
              </ol>
            </section>
          )}

          {/* F. Eligibility Information */}
          <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
            <h2 className="text-base font-semibold text-slate-900">
              Eligibility Information
            </h2>
            <div className="mt-3 grid grid-cols-1 gap-4 rounded-lg border border-slate-100 bg-slate-50/70 p-4 sm:grid-cols-2">
              <div>
                <p className="text-xs font-medium text-slate-500">Minimum CGPA</p>
                <p className="mt-0.5 text-sm font-semibold text-slate-900">
                  {drive.minCgpa ?? 'N/A'}
                </p>
              </div>
              <div>
                <p className="text-xs font-medium text-slate-500">Max Active Backlogs</p>
                <p className="mt-0.5 text-sm font-semibold text-slate-900">
                  {drive.maxActiveBacklogs ?? 'N/A'}
                </p>
              </div>
              <div>
                <p className="text-xs font-medium text-slate-500">Eligible Branches</p>
                <div className="mt-1.5 flex flex-wrap gap-1.5">
                  {officialBranches.length > 0 ? (
                    officialBranches.map((b) => (
                      <span
                        key={b}
                        className="rounded-md bg-white px-2 py-0.5 text-xs font-medium text-slate-700 shadow-xs"
                      >
                        {b}
                      </span>
                    ))
                  ) : (
                    <span className="text-xs text-slate-500">None specified</span>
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
          </section>
        </div>

        {/* Live Eligibility Breakdown */}
        <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
          <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
            <h2 className="text-base font-semibold text-slate-900">Eligibility Check</h2>
            {eligibility && (
              <span
                role="status"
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
            <div role="alert" className="space-y-3 rounded-lg bg-amber-50 p-3 text-xs text-amber-900">
              <p>{eligibilityError}</p>
              <div className="flex flex-wrap items-center gap-3">
                <button
                  type="button"
                  onClick={handleRecheckEligibility}
                  disabled={checkingEligibility}
                  className="inline-flex items-center gap-1 rounded-md bg-amber-800 px-2.5 py-1 text-xs font-semibold text-white hover:bg-amber-900 disabled:opacity-60"
                >
                  <RotateCcw className="h-3 w-3" />
                  Retry Check
                </button>
                <Link
                  to="/student/profile"
                  className="inline-block font-semibold text-blue-700 hover:underline"
                >
                  Go to Student Profile
                </Link>
              </div>
            </div>
          ) : eligibility ? (
            <div className="space-y-4">
              {studentProfile && (
                <div className="flex flex-wrap gap-2 text-[11px]">
                  <span className="rounded-md border border-slate-200 bg-slate-50 px-2 py-1 font-medium text-slate-700">
                    Verification: {formatEnumLabel(studentProfile.verificationStatus)}
                  </span>
                  <span className="rounded-md border border-slate-200 bg-slate-50 px-2 py-1 font-medium text-slate-700">
                    Placement: {formatEnumLabel(studentProfile.placementStatus)}
                  </span>
                </div>
              )}

              <ul className="space-y-2 text-xs">
                {eligibilityItems.map((item) => (
                  <EligibilityRow
                    key={item.key}
                    label={item.label}
                    requiredValue={item.requiredValue}
                    studentValue={item.studentValue}
                    passed={item.passed}
                  />
                ))}
              </ul>

              {metRequirements.length > 0 && (
                <div className="rounded-lg border border-emerald-200 bg-emerald-50/70 p-3">
                  <p className="text-xs font-semibold text-emerald-900">
                    Eligible Requirements ({metRequirements.length} of {eligibilityItems.length})
                  </p>
                </div>
              )}

              {eligibility.reasons?.length > 0 && (
                <div className="rounded-lg border border-red-200 bg-red-50 p-3">
                  <p className="text-xs font-semibold text-red-900">Missing Requirements:</p>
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
  const eligibilityItems = buildEligibilityRequirementItems({
    drive,
    eligibility,
    studentProfile,
  });
  const metRequirements = eligibilityItems.filter((item) => item.passed);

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

function EligibilityRow({ label, requiredValue, studentValue, passed }) {
  const eligibilityItems = buildEligibilityRequirementItems({
    drive,
    eligibility,
    studentProfile,
  });
  const metRequirements = eligibilityItems.filter((item) => item.passed);

  return (
    <li className="rounded-lg bg-slate-50 px-3 py-2">
      <div className="flex items-center justify-between gap-2">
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
      </div>
      <p className="mt-0.5 text-[11px] text-slate-500">
        Required: {requiredValue} · You: {studentValue}
      </p>
    </li>
  );
}
