export const SUPPORTED_APPLICATION_STATUSES = Object.freeze([
  'APPLIED',
  'UNDER_REVIEW',
  'SHORTLISTED',
  'SELECTED',
  'REJECTED',
  'WITHDRAWN',
  'CANCELLED',
]);

export const APPLICATION_STATUS_OPTIONS = [
  { value: '', label: 'All Statuses' },
  { value: 'APPLIED', label: 'Applied' },
  { value: 'UNDER_REVIEW', label: 'Under Review' },
  { value: 'SHORTLISTED', label: 'Shortlisted' },
  { value: 'SELECTED', label: 'Selected' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'WITHDRAWN', label: 'Withdrawn' },
  { value: 'CANCELLED', label: 'Cancelled' },
];

const WITHDRAWABLE_STATUSES = new Set(['APPLIED', 'UNDER_REVIEW', 'SHORTLISTED']);

export function canWithdrawApplication(status) {
  return WITHDRAWABLE_STATUSES.has(status);
}

export function getWithdrawRestrictionMessage(status) {
  switch (status) {
    case 'SELECTED':
      return 'Selected applications cannot be withdrawn.';
    case 'REJECTED':
      return 'Rejected applications cannot be withdrawn.';
    case 'WITHDRAWN':
      return 'This application has already been withdrawn.';
    case 'CANCELLED':
      return 'Cancelled applications cannot be withdrawn.';
    default:
      return '';
  }
}

export function getApplicationNextStep(status) {
  switch (status) {
    case 'APPLIED':
      return 'Submitted and awaiting initial review by the recruiting team.';
    case 'UNDER_REVIEW':
      return 'Currently under review. Check back for shortlisting updates.';
    case 'SHORTLISTED':
      return 'Shortlisted! Watch your Interviews and Notifications pages for round schedules.';
    case 'SELECTED':
      return 'Selected! Visit your Offers page for official offer letter details.';
    case 'REJECTED':
      return 'This application was not selected to advance further.';
    case 'WITHDRAWN':
      return 'Withdrawn by you. Withdrawn applications cannot be reopened.';
    case 'CANCELLED':
      return 'Cancelled because the placement drive was cancelled. This application cannot proceed further.';
    default:
      return '';
  }
}
