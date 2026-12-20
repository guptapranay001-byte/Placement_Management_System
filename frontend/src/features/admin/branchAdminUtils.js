export const FOUNDATION_BRANCH_OPTIONS = Object.freeze([
  { value: 'CSE', label: 'CSE — Computer Science & Engineering' },
  { value: 'IT', label: 'IT — Information Technology' },
  { value: 'CSAI', label: 'CSAI — Computer Science & Artificial Intelligence' },
  { value: 'ME', label: 'ME — Mechanical Engineering' },
  { value: 'CE', label: 'CE — Civil Engineering' },
  { value: 'EE', label: 'EE — Electrical Engineering' },
  { value: 'AIDS', label: 'AIDS — Artificial Intelligence & Data Science' },
  { value: 'ECE', label: 'ECE — Electronics & Communication Engineering' },
]);

export const FOUNDATION_BRANCH_CODES = Object.freeze(
  FOUNDATION_BRANCH_OPTIONS.map((opt) => opt.value)
);

export const ADMIN_ROLE_FILTER_OPTIONS = Object.freeze([
  { value: '', label: 'All Admin Roles' },
  { value: 'BRANCH_ADMIN', label: 'Branch Admin' },
  { value: 'SUPER_ADMIN', label: 'Super Admin' },
]);

export const ADMIN_ENABLED_FILTER_OPTIONS = Object.freeze([
  { value: '', label: 'All Account Statuses' },
  { value: 'true', label: 'Active' },
  { value: 'false', label: 'Disabled' },
]);

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function getBranchLabel(code) {
  if (!code) return 'All Branches (Global)';
  const found = FOUNDATION_BRANCH_OPTIONS.find((item) => item.value === code);
  return found ? found.label : code;
}

export function validateBranchAdminForm(form, mode = 'create') {
  const errors = {};
  const isCreate = mode === 'create';

  const fullNameTrimmed = (form?.fullName || '').trim();
  if (!fullNameTrimmed) {
    errors.fullName = 'Full name is required';
  } else if (fullNameTrimmed.length < 2 || fullNameTrimmed.length > 120) {
    errors.fullName = 'Full name must be between 2 and 120 characters';
  }

  const emailTrimmed = (form?.email || '').trim();
  if (!emailTrimmed) {
    errors.email = 'Email is required';
  } else if (emailTrimmed.length > 255) {
    errors.email = 'Email must not exceed 255 characters';
  } else if (!EMAIL_PATTERN.test(emailTrimmed)) {
    errors.email = 'Email must be a valid email address';
  }

  if (!form?.branch || !FOUNDATION_BRANCH_CODES.includes(form.branch)) {
    errors.branch = 'Select one of the 8 approved JECRC Foundation branches';
  }

  const password = form?.password ?? '';
  if (isCreate) {
    if (!password || !password.trim()) {
      errors.password = 'Password is required';
    } else if (password.length < 8 || password.length > 72) {
      errors.password = 'Password must be between 8 and 72 characters';
    }
  } else if (password.length > 0) {
    if (!password.trim() || password.length < 8 || password.length > 72) {
      errors.password = 'Password must be between 8 and 72 characters when provided';
    }
  }

  return errors;
}
