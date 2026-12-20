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
