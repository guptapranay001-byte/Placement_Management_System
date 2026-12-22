export const REVIEWER_ALLOWED_TRANSITIONS = {
  APPLIED: ['UNDER_REVIEW'],
  UNDER_REVIEW: ['SHORTLISTED', 'REJECTED'],
  SHORTLISTED: ['SELECTED', 'REJECTED'],
  REJECTED: [],
  SELECTED: [],
  WITHDRAWN: [],
  CANCELLED: [],
};

export function getAllowedApplicantTransitions(status) {
  return REVIEWER_ALLOWED_TRANSITIONS[status] || [];
}

export function canScheduleInterviewForApplicationStatus(status) {
  return status === 'APPLIED' || status === 'UNDER_REVIEW' || status === 'SHORTLISTED';
}

export function canCreateOfferForApplicationStatus(status) {
  return status === 'SELECTED';
}

export function dedupeDrivesFromApplications(applications = []) {
  const driveMap = new Map();
  for (const app of applications) {
    if (app?.driveId && !driveMap.has(app.driveId)) {
      driveMap.set(app.driveId, {
        driveId: app.driveId,
        jobTitle: app.jobTitle || `Drive #${app.driveId}`,
      });
    }
  }
  return Array.from(driveMap.values());
}

export function toDateTimeLocalInput(isoValue) {
  if (!isoValue) return '';
  return String(isoValue).slice(0, 16);
}

export function fromDateTimeLocalInput(inputValue) {
  if (!inputValue || !String(inputValue).trim()) return null;
  const trimmed = String(inputValue).trim();
  return trimmed.length === 16 ? `${trimmed}:00` : trimmed;
}

export function toDateInput(value) {
  if (!value) return '';
  return String(value).slice(0, 10);
}
