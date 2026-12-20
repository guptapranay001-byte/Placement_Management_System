export const VERIFICATION_STATUS_OPTIONS = [
  { value: '', label: 'All Verification' },
  { value: 'PENDING', label: 'Pending' },
  { value: 'VERIFIED', label: 'Verified' },
  { value: 'REJECTED', label: 'Rejected' },
];

export const PLACEMENT_STATUS_OPTIONS = [
  { value: '', label: 'All Placement' },
  { value: 'UNPLACED', label: 'Unplaced' },
  { value: 'PLACED', label: 'Placed' },
  { value: 'OPTED_OUT', label: 'Opted Out' },
];

export function formatPackageLpa(value) {
  if (value === null || value === undefined || value === '') {
    return 'N/A';
  }
  const num = Number(value);
  if (Number.isNaN(num)) return String(value);
  return `${num} LPA`;
}

export function validateAdminUserId(rawUserId) {
  if (rawUserId === null || rawUserId === undefined || String(rawUserId).trim() === '') {
    return 'User ID is required';
  }
  const parsed = Number.parseInt(String(rawUserId).trim(), 10);
  if (Number.isNaN(parsed) || parsed <= 0 || String(parsed) !== String(rawUserId).trim()) {
    return 'User ID must be a positive integer';
  }
  return '';
}

export function validateVerificationForm(verificationStatus, verificationRemarks) {
  if (!verificationStatus) {
    return 'Verification status is required';
  }
  const trimmed = (verificationRemarks || '').trim();
  if (verificationStatus === 'REJECTED' && !trimmed) {
    return 'Verification remarks are required when rejecting a profile';
  }
  if (trimmed.length > 500) {
    return 'Verification remarks must not exceed 500 characters';
  }
  return '';
}

export function buildStudentListParams({
  page = 0,
  size = 10,
  sort = 'updatedAt,desc',
  filters = {},
  isBranchAdmin = false,
}) {
  const params = { page, size, sort };

  if (filters.search?.trim()) params.search = filters.search.trim();

  // Never trust or allow arbitrary branch selection for BRANCH_ADMIN; backend enforces DB scope.
  if (!isBranchAdmin && filters.branch?.trim()) {
    params.branch = filters.branch.trim();
  }

  if (filters.graduationYear !== undefined && String(filters.graduationYear).trim()) {
    const yr = Number.parseInt(String(filters.graduationYear).trim(), 10);
    if (!Number.isNaN(yr)) params.graduationYear = yr;
  }

  if (filters.minCgpa !== undefined && String(filters.minCgpa).trim()) {
    const cgpa = Number(String(filters.minCgpa).trim());
    if (!Number.isNaN(cgpa)) params.minCgpa = cgpa;
  }

  if (filters.maxBacklogs !== undefined && String(filters.maxBacklogs).trim()) {
    const bl = Number.parseInt(String(filters.maxBacklogs).trim(), 10);
    if (!Number.isNaN(bl)) params.maxBacklogs = bl;
  }

  if (filters.verificationStatus) {
    params.verificationStatus = filters.verificationStatus;
  }

  if (filters.placementStatus) {
    params.placementStatus = filters.placementStatus;
  }

  return params;
}

export function resolveStudentAcademicLocks({
  isBranchAdmin = false,
  branch = '',
  mode = 'create',
  initialStudent = null,
}) {
  if (!isBranchAdmin) {
    return {
      isLocked: false,
      lockedInstitutionName: '',
      lockedBranch: '',
    };
  }

  const assignedBranch = (
    branch ||
    (mode === 'edit' ? initialStudent?.academicDetails?.branch : '') ||
    ''
  ).trim();

  return {
    isLocked: true,
    lockedInstitutionName: 'JECRC Foundation',
    lockedBranch: assignedBranch,
  };
}

export function applyLockedAcademicValues(academicDetails = {}, locks = {}) {
  if (!locks?.isLocked) {
    return academicDetails;
  }
  return {
    ...academicDetails,
    collegeName: locks.lockedInstitutionName || academicDetails.collegeName,
    branch: locks.lockedBranch || academicDetails.branch,
  };
}

export function buildUnprofiledStudentParams({
  page = 0,
  size = 20,
  sort = 'createdAt,desc',
  search = '',
  branch = '',
  isBranchAdmin = false,
} = {}) {
  const params = { page, size, sort };
  if (search?.trim()) {
    params.search = search.trim();
  }
  if (!isBranchAdmin && branch?.trim()) {
    params.branch = branch.trim();
  }
  return params;
}

export function buildUnprofiledCompanyParams({
  page = 0,
  size = 10,
  sort = 'createdAt,desc',
  search = '',
} = {}) {
  const params = { page, size, sort };
  if (search?.trim()) {
    params.search = search.trim();
  }
  return params;
}
