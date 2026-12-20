import {
  fromDateTimeLocalInput,
  toDateTimeLocalInput,
} from '../company/recruitmentUtils.js';
import {
  FOUNDATION_BRANCH_CODES,
  FOUNDATION_BRANCH_OPTIONS,
} from './branchAdminUtils.js';
import { formatOfficialEligibleBranches } from '../placement/driveFormatters.js';

export const DRIVE_BRANCH_OPTIONS = FOUNDATION_BRANCH_OPTIONS;
export const DRIVE_BRANCH_CODES = FOUNDATION_BRANCH_CODES;

const DRIVE_BRANCH_CODE_SET = new Set(DRIVE_BRANCH_CODES);

export const DRIVE_STATUS_OPTIONS = [
  { value: '', label: 'All Statuses' },
  { value: 'DRAFT', label: 'Draft' },
  { value: 'OPEN', label: 'Open' },
  { value: 'CLOSED', label: 'Closed' },
  { value: 'COMPLETED', label: 'Completed' },
  { value: 'CANCELLED', label: 'Cancelled' },
];

export const CREATE_DRIVE_STATUS_OPTIONS = [
  { value: 'DRAFT', label: 'Draft' },
  { value: 'OPEN', label: 'Open' },
];

export function isDriveEditable(status) {
  return status !== 'COMPLETED' && status !== 'CANCELLED';
}

export function buildAdminDriveListParams({
  page = 0,
  size = 10,
  sort = 'updatedAt,desc',
  filters = {},
  isBranchAdmin = false,
} = {}) {
  const params = { page, size, sort };

  if (filters.search?.trim()) params.search = filters.search.trim();
  if (!isBranchAdmin && filters.companyId) {
    params.companyId = Number(filters.companyId);
  }
  if (filters.status) params.status = filters.status;
  if (filters.workMode) params.workMode = filters.workMode;
  if (filters.employmentType) params.employmentType = filters.employmentType;

  // Never trust or send a client-supplied branch filter for BRANCH_ADMIN; backend derives scope from principal.
  if (!isBranchAdmin && filters.branch?.trim()) {
    params.branch = filters.branch.trim();
  }

  if (filters.graduationYear !== undefined && String(filters.graduationYear).trim()) {
    const yr = Number.parseInt(String(filters.graduationYear).trim(), 10);
    if (!Number.isNaN(yr)) params.graduationYear = yr;
  }
  if (filters.minCtcLpa !== undefined && String(filters.minCtcLpa).trim()) {
    const ctc = Number(String(filters.minCtcLpa).trim());
    if (!Number.isNaN(ctc)) params.minCtcLpa = ctc;
  }

  return params;
}

export function resolveAdminDriveError(error, fallbackMessage = 'Unable to load placement drives') {
  const status = error?.response?.status ?? null;
  const rawMessage = error?.response?.data?.message || error?.response?.data?.error || '';
  if (status === 403) {
    return rawMessage || 'Access denied: this placement drive is outside your assigned department branch.';
  }
  return rawMessage || error?.message || fallbackMessage;
}

/**
 * Normalizes an array of branch codes to unique canonical JECRC Foundation branch codes
 * in official order, rejecting unknown/legacy codes such as AI and keeping CSE separate from CSAI.
 */
export function normalizeEligibleBranches(branches) {
  return formatOfficialEligibleBranches(branches);
}

export function toggleEligibleBranch(selectedBranches, branchCode) {
  const normalizedSelected = new Set(normalizeEligibleBranches(selectedBranches));
  const normalizedCode = typeof branchCode === 'string' ? branchCode.trim().toUpperCase() : '';
  if (!DRIVE_BRANCH_CODE_SET.has(normalizedCode)) {
    return DRIVE_BRANCH_CODES.filter((code) => normalizedSelected.has(code));
  }
  if (normalizedSelected.has(normalizedCode)) {
    normalizedSelected.delete(normalizedCode);
  } else {
    normalizedSelected.add(normalizedCode);
  }
  return DRIVE_BRANCH_CODES.filter((code) => normalizedSelected.has(code));
}

export function selectAllEligibleBranches() {
  return [...DRIVE_BRANCH_CODES];
}

export function clearEligibleBranches() {
  return [];
}

export function createEmptyDriveForm() {
  return {
    companyId: '',
    jobTitle: '',
    jobDescription: '',
    jobLocation: '',
    workMode: 'ONSITE',
    employmentType: 'FULL_TIME',
    ctcLpa: '',
    stipendMonthly: '',
    salaryDetails: '',
    minCgpa: '6.0',
    maxActiveBacklogs: '0',
    eligibleBranches: [],
    eligibleGraduationYearsText: String(new Date().getFullYear()),
    requiredSkillsText: '',
    vacancies: '1',
    applicationOpeningDate: '',
    applicationClosingDate: '',
    selectionProcess: '',
    status: 'DRAFT',
  };
}

function toInputStr(value) {
  return value === null || value === undefined ? '' : String(value);
}

export function mapDriveResponseToForm(drive) {
  return {
    companyId: toInputStr(drive?.companyId),
    jobTitle: toInputStr(drive?.jobTitle),
    jobDescription: toInputStr(drive?.jobDescription),
    jobLocation: toInputStr(drive?.jobLocation),
    workMode: drive?.workMode || 'ONSITE',
    employmentType: drive?.employmentType || 'FULL_TIME',
    ctcLpa: toInputStr(drive?.ctcLpa),
    stipendMonthly: toInputStr(drive?.stipendMonthly),
    salaryDetails: toInputStr(drive?.salaryDetails),
    minCgpa: toInputStr(drive?.minCgpa),
    maxActiveBacklogs:
      drive?.maxActiveBacklogs === undefined || drive?.maxActiveBacklogs === null
        ? '0'
        : String(drive.maxActiveBacklogs),
    eligibleBranches: normalizeEligibleBranches(drive?.eligibleBranches),
    eligibleGraduationYearsText: Array.isArray(drive?.eligibleGraduationYears)
      ? drive.eligibleGraduationYears.join(', ')
      : '',
    requiredSkillsText: Array.isArray(drive?.requiredSkills)
      ? drive.requiredSkills.join(', ')
      : '',
    vacancies: toInputStr(drive?.vacancies || '1'),
    applicationOpeningDate: toDateTimeLocalInput(drive?.applicationOpeningDate),
    applicationClosingDate: toDateTimeLocalInput(drive?.applicationClosingDate),
    selectionProcess: toInputStr(drive?.selectionProcess),
    status: drive?.status || 'DRAFT',
  };
}

function parseCommaStrings(text) {
  return String(text || '')
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean);
}

function parseCommaYears(text) {
  return String(text || '')
    .split(',')
    .map((item) => Number.parseInt(item.trim(), 10))
    .filter((num) => !Number.isNaN(num));
}

function optionalDecimal(val) {
  if (val === null || val === undefined || String(val).trim() === '') return null;
  const num = Number(String(val).trim());
  return Number.isNaN(num) ? null : num;
}

export function buildDrivePayload(form) {
  return {
    companyId: Number(form.companyId),
    jobTitle: (form.jobTitle || '').trim(),
    jobDescription: (form.jobDescription || '').trim(),
    jobLocation: (form.jobLocation || '').trim(),
    workMode: form.workMode,
    employmentType: form.employmentType,
    ctcLpa: optionalDecimal(form.ctcLpa),
    stipendMonthly: optionalDecimal(form.stipendMonthly),
    salaryDetails: (form.salaryDetails || '').trim()
      ? form.salaryDetails.trim()
      : null,
    minCgpa: Number(form.minCgpa),
    maxActiveBacklogs: Number.parseInt(form.maxActiveBacklogs, 10),
    eligibleBranches: normalizeEligibleBranches(form.eligibleBranches),
    eligibleGraduationYears: parseCommaYears(form.eligibleGraduationYearsText),
    requiredSkills: parseCommaStrings(form.requiredSkillsText),
    vacancies: Number.parseInt(form.vacancies, 10),
    applicationOpeningDate: fromDateTimeLocalInput(form.applicationOpeningDate),
    applicationClosingDate: fromDateTimeLocalInput(form.applicationClosingDate),
    selectionProcess: (form.selectionProcess || '').trim()
      ? form.selectionProcess.trim()
      : null,
    status: form.status || 'DRAFT',
  };
}

export function validateDriveForm(form, isEdit = false) {
  const errors = {};

  if (!form.companyId) {
    errors.companyId = 'Verified company is required';
  }

  const jobTitle = (form.jobTitle || '').trim();
  if (jobTitle.length < 2 || jobTitle.length > 200) {
    errors.jobTitle = 'Job title must be between 2 and 200 characters';
  }

  const jobDescription = (form.jobDescription || '').trim();
  if (jobDescription.length < 10 || jobDescription.length > 4000) {
    errors.jobDescription = 'Job description must be between 10 and 4000 characters';
  }

  const jobLocation = (form.jobLocation || '').trim();
  if (!jobLocation || jobLocation.length > 150) {
    errors.jobLocation = 'Job location is required (max 150 characters)';
  }

  const ctc = optionalDecimal(form.ctcLpa);
  const stipend = optionalDecimal(form.stipendMonthly);
  const hasPosCtc = ctc !== null && ctc > 0;
  const hasPosStipend = stipend !== null && stipend > 0;
  const hasSalaryDetails = Boolean((form.salaryDetails || '').trim());

  if (ctc !== null && (ctc < 0 || ctc > 500)) {
    errors.ctcLpa = 'CTC must be between 0.00 and 500.00 LPA';
  }
  if (stipend !== null && (stipend < 0 || stipend > 1000000)) {
    errors.stipendMonthly = 'Monthly stipend must be between 0 and 1,000,000';
  }

  if (
    (form.employmentType === 'FULL_TIME' || form.employmentType === 'PPO') &&
    !hasPosCtc
  ) {
    errors.ctcLpa = 'CTC greater than 0 LPA is required for FULL_TIME and PPO drives';
  } else if (
    form.employmentType === 'INTERNSHIP' &&
    !hasPosStipend &&
    !hasPosCtc
  ) {
    errors.stipendMonthly =
      'Monthly stipend or CTC greater than 0 is required for INTERNSHIP drives';
  } else if (
    (form.employmentType === 'INTERNSHIP_PLUS_PPO' ||
      form.employmentType === 'CONTRACT') &&
    !hasPosCtc &&
    !hasPosStipend &&
    !hasSalaryDetails
  ) {
    errors.ctcLpa =
      'Compensation details (CTC, stipend, or salary breakdown) are required';
  }

  const minCgpa = Number(form.minCgpa);
  if (form.minCgpa === '' || Number.isNaN(minCgpa) || minCgpa < 0 || minCgpa > 10) {
    errors.minCgpa = 'Minimum CGPA must be between 0.00 and 10.00';
  }

  const backlogs = Number.parseInt(form.maxActiveBacklogs, 10);
  if (Number.isNaN(backlogs) || backlogs < 0 || backlogs > 50) {
    errors.maxActiveBacklogs = 'Max active backlogs must be between 0 and 50';
  }

  if (normalizeEligibleBranches(form.eligibleBranches).length === 0) {
    errors.eligibleBranches = 'At least one eligible branch is required';
  }

  const years = parseCommaYears(form.eligibleGraduationYearsText);
  if (years.length === 0 || years.some((y) => y < 2000 || y > 2100)) {
    errors.eligibleGraduationYears =
      'Provide valid graduation years between 2000 and 2100';
  }

  const vacancies = Number.parseInt(form.vacancies, 10);
  if (Number.isNaN(vacancies) || vacancies < 1 || vacancies > 10000) {
    errors.vacancies = 'Vacancies must be between 1 and 10,000';
  }

  if (!form.applicationOpeningDate) {
    errors.applicationOpeningDate = 'Application opening date is required';
  }
  if (!form.applicationClosingDate) {
    errors.applicationClosingDate = 'Application closing date is required';
  }
  if (form.applicationOpeningDate && form.applicationClosingDate) {
    const open = new Date(form.applicationOpeningDate);
    const close = new Date(form.applicationClosingDate);
    if (close <= open) {
      errors.applicationClosingDate =
        'Application closing date must be after opening date';
    } else if (
      (!isEdit || form.status === 'OPEN' || form.status === 'DRAFT') &&
      close.getTime() <= Date.now()
    ) {
      errors.applicationClosingDate =
        'Application closing date must be in the future';
    }
  }

  return errors;
}
