import { isAdminRole } from '../../utils/roleRoutes.js';

export const NOTIFICATION_TYPE_OPTIONS = [
  { value: '', label: 'All Types' },
  { value: 'APPLICATION_SUBMITTED', label: 'Application Submitted' },
  { value: 'APPLICATION_UNDER_REVIEW', label: 'Application Under Review' },
  { value: 'APPLICATION_SHORTLISTED', label: 'Application Shortlisted' },
  { value: 'APPLICATION_REJECTED', label: 'Application Rejected' },
  { value: 'APPLICATION_SELECTED', label: 'Application Selected' },
  { value: 'APPLICATION_WITHDRAWN', label: 'Application Withdrawn' },
  { value: 'INTERVIEW_SCHEDULED', label: 'Interview Scheduled' },
  { value: 'INTERVIEW_RESCHEDULED', label: 'Interview Rescheduled' },
  { value: 'INTERVIEW_CANCELLED', label: 'Interview Cancelled' },
  { value: 'INTERVIEW_COMPLETED', label: 'Interview Completed' },
  { value: 'OFFER_RELEASED', label: 'Offer Released' },
  { value: 'OFFER_ACCEPTED', label: 'Offer Accepted' },
  { value: 'OFFER_REJECTED', label: 'Offer Rejected' },
  { value: 'OFFER_WITHDRAWN', label: 'Offer Withdrawn' },
  { value: 'OFFER_EXPIRED', label: 'Offer Expired' },
  { value: 'PLACEMENT_ANNOUNCEMENT', label: 'Placement Announcement' },
  { value: 'GENERAL_ANNOUNCEMENT', label: 'General Announcement' },
  { value: 'SYSTEM_NOTIFICATION', label: 'System Notification' },
];

export const ANNOUNCEMENT_TYPE_OPTIONS = [
  { value: 'GENERAL_ANNOUNCEMENT', label: 'General Announcement' },
  { value: 'PLACEMENT_ANNOUNCEMENT', label: 'Placement Announcement' },
  { value: 'SYSTEM_NOTIFICATION', label: 'System Notification' },
];

export const RECIPIENT_ROLE_OPTIONS = [
  { value: 'STUDENT', label: 'All Students' },
  { value: 'COMPANY', label: 'All Companies' },
  { value: 'BRANCH_ADMIN', label: 'All Branch Admins' },
  { value: 'SUPER_ADMIN', label: 'All Super Admins' },
];

export function formatRelativeTime(isoValue) {
  if (!isoValue) return 'N/A';
  const parsed = new Date(isoValue);
  if (Number.isNaN(parsed.getTime())) return String(isoValue);

  const diffSeconds = Math.floor((Date.now() - parsed.getTime()) / 1000);
  if (diffSeconds < 60) return 'Just now';
  const diffMinutes = Math.floor(diffSeconds / 60);
  if (diffMinutes < 60) return `${diffMinutes}m ago`;
  const diffHours = Math.floor(diffMinutes / 60);
  if (diffHours < 24) return `${diffHours}h ago`;
  const diffDays = Math.floor(diffHours / 24);
  if (diffDays < 7) return `${diffDays}d ago`;

  return new Intl.DateTimeFormat('en-IN', {
    dateStyle: 'medium',
    timeStyle: 'short',
  }).format(parsed);
}

export function getNotificationCenterPath(role) {
  if (isAdminRole(role)) return '/admin/notifications';
  if (role === 'COMPANY') return '/company/notifications';
  return '/student/notifications';
}

export function getNotificationCategory(type) {
  if (!type) return 'SYSTEM';
  if (type.startsWith('APPLICATION_')) return 'APPLICATION';
  if (type.startsWith('INTERVIEW_')) return 'INTERVIEW';
  if (type.startsWith('OFFER_')) return 'OFFER';
  if (type === 'PLACEMENT_ANNOUNCEMENT' || type === 'GENERAL_ANNOUNCEMENT') {
    return 'ANNOUNCEMENT';
  }
  return 'SYSTEM';
}

export function parseRecipientUserIds(rawText) {
  if (!rawText || !String(rawText).trim()) {
    return { ids: [], error: '' };
  }
  const tokens = String(rawText)
    .split(',')
    .map((t) => t.trim())
    .filter(Boolean);

  const ids = [];
  const seen = new Set();
  for (const token of tokens) {
    const num = Number.parseInt(token, 10);
    if (Number.isNaN(num) || num <= 0 || String(num) !== token) {
      return {
        ids: [],
        error: `Invalid recipient user ID "${token}". Use comma-separated positive integers.`,
      };
    }
    if (!seen.has(num)) {
      seen.add(num);
      ids.push(num);
    }
  }
  return { ids, error: '' };
}

export function validateAnnouncementForm(form) {
  const errors = {};
  const title = (form.title || '').trim();
  const message = (form.message || '').trim();
  const actionUrl = (form.actionUrl || '').trim();

  if (!title) {
    errors.title = 'Title is required';
  } else if (title.length > 200) {
    errors.title = 'Title must not exceed 200 characters';
  }

  if (!message) {
    errors.message = 'Message is required';
  } else if (message.length > 4000) {
    errors.message = 'Message must not exceed 4000 characters';
  }

  const roles = Array.isArray(form.recipientRoles) ? form.recipientRoles : [];
  const { ids, error: idsErr } = parseRecipientUserIds(form.recipientUserIdsText);
  if (idsErr) {
    errors.recipientUserIds = idsErr;
  } else if (roles.length === 0 && ids.length === 0) {
    errors.recipients =
      'Select at least one recipient role or enter specific recipient user IDs';
  }

  if (actionUrl) {
    if (actionUrl.length > 500) {
      errors.actionUrl = 'Action URL must not exceed 500 characters';
    } else {
      const validRel = actionUrl.startsWith('/') && !actionUrl.startsWith('//');
      const validAbs =
        actionUrl.startsWith('http://') || actionUrl.startsWith('https://');
      if (!validRel && !validAbs) {
        errors.actionUrl =
          "Action URL must start with '/' (app path) or 'http://' / 'https://'";
      }
    }
  }

  return { errors, parsedUserIds: ids };
}
