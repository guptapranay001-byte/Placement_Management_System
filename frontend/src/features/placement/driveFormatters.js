import { FOUNDATION_BRANCH_CODES } from '../admin/branchAdminUtils.js';

export const WORK_MODE_OPTIONS = [
  { value: 'ONSITE', label: 'On-site' },
  { value: 'HYBRID', label: 'Hybrid' },
  { value: 'REMOTE', label: 'Remote' },
];

export const EMPLOYMENT_TYPE_OPTIONS = [
  { value: 'FULL_TIME', label: 'Full Time' },
  { value: 'INTERNSHIP', label: 'Internship' },
  { value: 'PPO', label: 'PPO' },
  { value: 'INTERNSHIP_PLUS_PPO', label: 'Internship + PPO' },
  { value: 'CONTRACT', label: 'Contract' },
];

export function formatEnumLabel(value) {
  if (!value) return 'N/A';
  return String(value)
    .toLowerCase()
    .split('_')
    .map((word) => word.charAt(0).toUpperCase() + word.slice(1))
    .join(' ');
}

export function formatCompensation(drive) {
  if (!drive) return 'Not specified';
  const parts = [];
  if (drive.ctcLpa !== null && drive.ctcLpa !== undefined) {
    parts.push(`${Number(drive.ctcLpa)} LPA`);
  }
  if (drive.stipendMonthly !== null && drive.stipendMonthly !== undefined) {
    parts.push(`INR ${Number(drive.stipendMonthly).toLocaleString('en-IN')}/mo`);
  }
  return parts.length > 0 ? parts.join(' | ') : 'Not specified';
}

export function formatDateTime(value) {
  if (!value) return 'N/A';
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return String(value);
  return new Intl.DateTimeFormat('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(parsed);
}

export function formatDate(value) {
  if (!value) return 'N/A';
  const parsed = new Date(value);
  if (Number.isNaN(parsed.getTime())) return String(value);
  return new Intl.DateTimeFormat('en-IN', { dateStyle: 'medium' }).format(parsed);
}

export const STATUS_BADGE_MAP = {
  VERIFIED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  PENDING: 'bg-amber-50 text-amber-700 border-amber-200',
  REJECTED: 'bg-red-50 text-red-700 border-red-200',
  PLACED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  UNPLACED: 'bg-blue-50 text-blue-700 border-blue-200',
  OPTED_OUT: 'bg-slate-100 text-slate-700 border-slate-300',
  OPEN: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  CLOSED: 'bg-slate-100 text-slate-700 border-slate-300',
  APPLIED: 'bg-blue-50 text-blue-700 border-blue-200',
  UNDER_REVIEW: 'bg-indigo-50 text-indigo-700 border-indigo-200',
  SHORTLISTED: 'bg-purple-50 text-purple-700 border-purple-200',
  SELECTED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  WITHDRAWN: 'bg-slate-100 text-slate-600 border-slate-300',
  ACCEPTED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  EXPIRED: 'bg-slate-100 text-slate-600 border-slate-300',
  SCHEDULED: 'bg-blue-50 text-blue-700 border-blue-200',
  RESCHEDULED: 'bg-amber-50 text-amber-700 border-amber-200',
  COMPLETED: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  CANCELLED: 'bg-red-50 text-red-700 border-red-200',
  NO_SHOW: 'bg-orange-50 text-orange-700 border-orange-200',
  DRAFT: 'bg-slate-100 text-slate-700 border-slate-300',
  STRONG_HIRE: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  HIRE: 'bg-blue-50 text-blue-700 border-blue-200',
  HOLD: 'bg-amber-50 text-amber-700 border-amber-200',
  NO_HIRE: 'bg-red-50 text-red-700 border-red-200',
  PRESENT: 'bg-emerald-50 text-emerald-700 border-emerald-200',
  ABSENT: 'bg-red-50 text-red-700 border-red-200',
};

const OFFICIAL_BRANCH_SET = new Set(FOUNDATION_BRANCH_CODES);

export function formatOfficialEligibleBranches(branches) {
  if (!Array.isArray(branches) || branches.length === 0) {
    return [];
  }
  const matched = new Set();
  for (const item of branches) {
    if (typeof item !== 'string') continue;
    const normalized = item.trim().toUpperCase();
    if (OFFICIAL_BRANCH_SET.has(normalized)) {
      matched.add(normalized);
    }
  }
  return FOUNDATION_BRANCH_CODES.filter((code) => matched.has(code));
}

/**
 * Parses selection process text into ordered, readable round names while preserving round sequence.
 */
export function parseSelectionProcessSteps(selectionProcess) {
  if (!selectionProcess || typeof selectionProcess !== 'string') {
    return [];
  }
  const trimmed = selectionProcess.trim();
  if (!trimmed) {
    return [];
  }

  let rawSteps;
  if (/\r?\n|->|→|\||>/.test(trimmed)) {
    rawSteps = trimmed.split(/\r?\n|->|→|\||>/);
  } else if (trimmed.includes(',')) {
    rawSteps = trimmed.split(',');
  } else {
    rawSteps = [trimmed];
  }

  return rawSteps
    .map((step) => step.trim().replace(/^\d+\s*[.)]\s*/, '').trim())
    .filter(Boolean);
}

/**
 * Builds query parameters for student GET /drives/open without ever sending a client-supplied branch override.
 */
export function buildStudentOpenDriveListParams({
  page = 0,
  size = 8,
  sort = '',
  filters = {},
} = {}) {
  const params = { page, size };
  if (sort) {
    params.sort = sort;
  }

  const effectiveSearch = (filters.search || '').trim() || (filters.location || '').trim();
  if (effectiveSearch) {
    params.search = effectiveSearch;
  }
  if (filters.workMode) {
    params.workMode = filters.workMode;
  }
  if (filters.employmentType) {
    params.employmentType = filters.employmentType;
  }
  if (filters.graduationYear !== undefined && String(filters.graduationYear).trim()) {
    const yr = Number.parseInt(String(filters.graduationYear).trim(), 10);
    if (!Number.isNaN(yr)) {
      params.graduationYear = yr;
    }
  }

  return params;
}

const INTERNAL_ERROR_PATTERN =
  /exception|stack\s*trace|\bat\s+[a-z0-9_.]+\(|hibernate|jdbc|sqlstate|org\.springframework|java\.lang\./i;

export function resolveStudentDriveError(error) {
  const status = error?.response?.status ?? null;
  const rawMessage = error?.response?.data?.message || error?.response?.data?.error || '';

  if (status === 403) {
    return {
      status: 403,
      title: 'Drive Unavailable',
      message: 'This placement drive is not available to your branch or is currently closed.',
      retryable: false,
    };
  }

  if (status === 404) {
    return {
      status: 404,
      title: 'Placement Drive Not Found',
      message: 'The requested placement drive could not be found or may have been removed.',
      retryable: false,
    };
  }

  const safeMessage =
    rawMessage &&
    status !== null &&
    status < 500 &&
    !INTERNAL_ERROR_PATTERN.test(rawMessage)
      ? rawMessage
      : 'Unable to load placement drive details right now. Please try again.';

  return {
    status,
    title: 'Unable to Load Placement Drive',
    message: safeMessage,
    retryable: true,
  };
}

export function sanitizeStudentActionError(
  error,
  fallbackMessage = 'Unable to complete this request right now. Please try again.'
) {
  const status = error?.response?.status ?? null;
  const rawMessage = error?.response?.data?.message || error?.response?.data?.error || '';
  if (
    rawMessage &&
    status !== null &&
    status < 500 &&
    !INTERNAL_ERROR_PATTERN.test(rawMessage)
  ) {
    return rawMessage;
  }
  return fallbackMessage;
}

/**
 * Classifies application window state using backend applicationWindowOpen and timestamps.
 */
export function resolveApplicationWindowState(drive, eligibility, nowMs = Date.now()) {
  const backendOpen = Boolean(
    drive?.applicationWindowOpen &&
      drive?.status === 'OPEN' &&
      eligibility?.applicationWindowOpen !== false
  );
  if (backendOpen) {
    return {
      state: 'OPEN',
      label: 'Applications Open',
      badgeClass: 'border-emerald-200 bg-emerald-50 text-emerald-700',
    };
  }

  const openingMs = drive?.applicationOpeningDate
    ? new Date(drive.applicationOpeningDate).getTime()
    : Number.NaN;
  if (
    !Number.isNaN(openingMs) &&
    openingMs > nowMs &&
    (drive?.status === 'OPEN' || drive?.status === 'DRAFT')
  ) {
    return {
      state: 'UPCOMING',
      label: 'Upcoming Window',
      badgeClass: 'border-amber-200 bg-amber-50 text-amber-800',
    };
  }

  return {
    state: 'CLOSED',
    label: 'Applications Closed',
    badgeClass: 'border-slate-200 bg-slate-100 text-slate-700',
  };
}

/**
 * Determines whether Apply should be enabled/shown strictly from backend eligibility and window flags.
 */
export function canStudentApplyToDrive({
  drive,
  eligibility,
  existingApplication,
  applying = false,
} = {}) {
  if (applying || existingApplication) {
    return false;
  }
  if (!eligibility?.eligible) {
    return false;
  }
  return Boolean(
    drive?.applicationWindowOpen &&
      drive?.status === 'OPEN' &&
      eligibility?.applicationWindowOpen !== false
  );
}

/**
 * Builds structured eligibility comparison items strictly from backend API responses.
 */
export function buildEligibilityRequirementItems({
  drive,
  eligibility,
  studentProfile,
} = {}) {
  if (!eligibility) {
    return [];
  }

  const academic = studentProfile?.academicDetails;
  const matchedCount = (eligibility.matchedSkills || []).length;
  const missingCount = (eligibility.missingSkills || []).length;
  const windowState = resolveApplicationWindowState(drive, eligibility);

  return [
    {
      key: 'applicationWindow',
      label: 'Application Window',
      passed: Boolean(eligibility.applicationWindowOpen),
      requiredValue: 'Open',
      studentValue: windowState.label,
    },
    {
      key: 'verification',
      label: 'Profile Verification',
      passed: Boolean(eligibility.verificationPassed),
      requiredValue: 'Verified',
      studentValue: studentProfile?.verificationStatus
        ? formatEnumLabel(studentProfile.verificationStatus)
        : 'N/A',
    },
    {
      key: 'placementStatus',
      label: 'Placement Status',
      passed: Boolean(eligibility.placementStatusPassed),
      requiredValue: 'Unplaced',
      studentValue: studentProfile?.placementStatus
        ? formatEnumLabel(studentProfile.placementStatus)
        : 'N/A',
    },
    {
      key: 'cgpa',
      label: 'Minimum CGPA',
      passed: Boolean(eligibility.cgpaPassed),
      requiredValue: drive?.minCgpa !== undefined && drive?.minCgpa !== null ? `${drive.minCgpa}` : 'N/A',
      studentValue: academic?.cgpa !== undefined && academic?.cgpa !== null ? `${academic.cgpa}` : 'N/A',
    },
    {
      key: 'backlogs',
      label: 'Active Backlogs',
      passed: Boolean(eligibility.backlogsPassed),
      requiredValue:
        drive?.maxActiveBacklogs !== undefined && drive?.maxActiveBacklogs !== null
          ? `≤ ${drive.maxActiveBacklogs}`
          : 'N/A',
      studentValue:
        academic?.activeBacklogs !== undefined && academic?.activeBacklogs !== null
          ? `${academic.activeBacklogs}`
          : 'N/A',
    },
    {
      key: 'branch',
      label: 'Eligible Branch',
      passed: Boolean(eligibility.branchPassed),
      requiredValue:
        formatOfficialEligibleBranches(drive?.eligibleBranches).join(', ') || 'N/A',
      studentValue: academic?.branch || 'N/A',
    },
    {
      key: 'graduationYear',
      label: 'Graduation Year',
      passed: Boolean(eligibility.graduationYearPassed),
      requiredValue:
        drive?.eligibleGraduationYears?.length > 0
          ? drive.eligibleGraduationYears.join(', ')
          : 'All batches',
      studentValue:
        academic?.graduationYear !== undefined && academic?.graduationYear !== null
          ? `${academic.graduationYear}`
          : 'N/A',
    },
    {
      key: 'skills',
      label: 'Required Skills',
      passed: Boolean(eligibility.skillsPassed),
      requiredValue:
        drive?.requiredSkills?.length > 0
          ? `${drive.requiredSkills.length} required`
          : 'None specified',
      studentValue:
        matchedCount > 0 || missingCount > 0
          ? `${matchedCount} matched · ${missingCount} missing`
          : 'No gaps',
    },
  ];
}
