import {
  fromDateTimeLocalInput,
  toDateTimeLocalInput,
} from './recruitmentUtils.js';

export const INTERVIEW_TYPE_OPTIONS = [
  { value: 'TECHNICAL', label: 'Technical' },
  { value: 'HR', label: 'HR' },
  { value: 'MANAGERIAL', label: 'Managerial' },
  { value: 'APTITUDE', label: 'Aptitude' },
  { value: 'GROUP_DISCUSSION', label: 'Group Discussion' },
  { value: 'CODING', label: 'Coding' },
  { value: 'OTHER', label: 'Other' },
];

export const INTERVIEW_MODE_OPTIONS = [
  { value: 'ONLINE', label: 'Online' },
  { value: 'OFFLINE', label: 'Offline' },
];

export const INTERVIEW_STATUS_OPTIONS = [
  { value: '', label: 'All Statuses' },
  { value: 'SCHEDULED', label: 'Scheduled' },
  { value: 'RESCHEDULED', label: 'Rescheduled' },
  { value: 'COMPLETED', label: 'Completed' },
  { value: 'CANCELLED', label: 'Cancelled' },
  { value: 'NO_SHOW', label: 'No Show' },
];

export const INTERVIEW_RECOMMENDATION_OPTIONS = [
  { value: 'STRONG_HIRE', label: 'Strong Hire' },
  { value: 'HIRE', label: 'Hire' },
  { value: 'HOLD', label: 'Hold' },
  { value: 'NO_HIRE', label: 'No Hire' },
];

export const INTERVIEW_STATUS_TRANSITIONS = {
  SCHEDULED: ['RESCHEDULED', 'COMPLETED', 'CANCELLED', 'NO_SHOW'],
  RESCHEDULED: ['RESCHEDULED', 'COMPLETED', 'CANCELLED', 'NO_SHOW'],
  COMPLETED: [],
  CANCELLED: [],
  NO_SHOW: [],
};

export function getAllowedInterviewStatusTransitions(status) {
  return INTERVIEW_STATUS_TRANSITIONS[status] || [];
}

export function isInterviewScheduleEditable(status) {
  return status === 'SCHEDULED' || status === 'RESCHEDULED';
}

export function canInterviewAcceptFeedback(status) {
  return status === 'SCHEDULED' || status === 'RESCHEDULED' || status === 'COMPLETED';
}

export function createEmptyInterviewForm(defaultApplicationId = '') {
  return {
    applicationId: defaultApplicationId ? String(defaultApplicationId) : '',
    roundName: '',
    roundNumber: '1',
    interviewType: 'TECHNICAL',
    interviewMode: 'ONLINE',
    scheduledAt: '',
    durationMinutes: '60',
    meetingLink: '',
    interviewLocation: '',
    interviewerName: '',
    interviewerEmail: '',
    internalRemarks: '',
  };
}

export function mapInterviewToForm(interview) {
  return {
    applicationId: interview?.applicationId ? String(interview.applicationId) : '',
    roundName: interview?.roundName || '',
    roundNumber:
      interview?.roundNumber !== null && interview?.roundNumber !== undefined
        ? String(interview.roundNumber)
        : '1',
    interviewType: interview?.interviewType || 'TECHNICAL',
    interviewMode: interview?.interviewMode || 'ONLINE',
    scheduledAt: toDateTimeLocalInput(interview?.scheduledAt),
    durationMinutes:
      interview?.durationMinutes !== null && interview?.durationMinutes !== undefined
        ? String(interview.durationMinutes)
        : '60',
    meetingLink: interview?.meetingLink || '',
    interviewLocation: interview?.interviewLocation || '',
    interviewerName: interview?.interviewerName || '',
    interviewerEmail: interview?.interviewerEmail || '',
    internalRemarks: interview?.internalRemarks || '',
  };
}

export function buildInterviewPayload(form, isEdit = false) {
  const payload = {
    roundName: (form.roundName || '').trim(),
    roundNumber: Number.parseInt(form.roundNumber, 10),
    interviewType: form.interviewType,
    interviewMode: form.interviewMode,
    scheduledAt: fromDateTimeLocalInput(form.scheduledAt),
    durationMinutes: Number.parseInt(form.durationMinutes, 10),
    meetingLink:
      form.interviewMode === 'ONLINE' && (form.meetingLink || '').trim()
        ? form.meetingLink.trim()
        : null,
    interviewLocation:
      form.interviewMode === 'OFFLINE' && (form.interviewLocation || '').trim()
        ? form.interviewLocation.trim()
        : null,
    interviewerName: (form.interviewerName || '').trim(),
    interviewerEmail: (form.interviewerEmail || '').trim(),
    internalRemarks: (form.internalRemarks || '').trim()
      ? form.internalRemarks.trim()
      : null,
  };

  if (!isEdit) {
    payload.applicationId = Number(form.applicationId);
  }
  return payload;
}

const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

export function validateInterviewForm(form, isEdit = false) {
  const errors = {};

  if (!isEdit && !form.applicationId) {
    errors.applicationId = 'Applicant is required';
  }

  const roundName = (form.roundName || '').trim();
  if (!roundName) {
    errors.roundName = 'Round name is required';
  } else if (roundName.length < 2 || roundName.length > 150) {
    errors.roundName = 'Round name must be between 2 and 150 characters';
  }

  const roundNumber = Number.parseInt(form.roundNumber, 10);
  if (Number.isNaN(roundNumber) || roundNumber < 1 || roundNumber > 20) {
    errors.roundNumber = 'Round number must be between 1 and 20';
  }

  if (!form.interviewType) {
    errors.interviewType = 'Interview type is required';
  }

  if (!form.interviewMode) {
    errors.interviewMode = 'Interview mode is required';
  }

  if (!form.scheduledAt) {
    errors.scheduledAt = 'Scheduled date and time is required';
  } else {
    const parsedDate = new Date(form.scheduledAt);
    if (Number.isNaN(parsedDate.getTime())) {
      errors.scheduledAt = 'Please enter a valid date and time';
    } else if (parsedDate.getTime() <= Date.now()) {
      errors.scheduledAt = 'Scheduled interview date and time must be in the future';
    }
  }

  const duration = Number.parseInt(form.durationMinutes, 10);
  if (Number.isNaN(duration) || duration < 1 || duration > 240) {
    errors.durationMinutes = 'Interview duration must be between 1 and 240 minutes';
  }

  if (form.interviewMode === 'ONLINE') {
    const rawLink = (form.meetingLink || '').trim();
    if (!rawLink) {
      errors.meetingLink = 'ONLINE interviews require a valid meeting link';
    } else {
      try {
        const parsed = new URL(rawLink);
        if (parsed.protocol !== 'http:' && parsed.protocol !== 'https:') {
          errors.meetingLink = 'Meeting link must be a valid http:// or https:// URL';
        }
      } catch {
        errors.meetingLink = 'Meeting link must be a valid http:// or https:// URL';
      }
    }
  } else if (form.interviewMode === 'OFFLINE') {
    const rawLoc = (form.interviewLocation || '').trim();
    if (rawLoc.length < 2) {
      errors.interviewLocation = 'OFFLINE interviews require a valid interview location';
    } else if (rawLoc.length > 300) {
      errors.interviewLocation = 'Interview location must not exceed 300 characters';
    }
  }

  const interviewerName = (form.interviewerName || '').trim();
  if (!interviewerName) {
    errors.interviewerName = 'Interviewer name is required';
  } else if (interviewerName.length < 2 || interviewerName.length > 150) {
    errors.interviewerName = 'Interviewer name must be between 2 and 150 characters';
  }

  const interviewerEmail = (form.interviewerEmail || '').trim();
  if (!interviewerEmail) {
    errors.interviewerEmail = 'Interviewer email is required';
  } else if (!EMAIL_REGEX.test(interviewerEmail)) {
    errors.interviewerEmail = 'Interviewer email must be a valid email address';
  }

  if ((form.internalRemarks || '').length > 1000) {
    errors.internalRemarks = 'Internal remarks must not exceed 1000 characters';
  }

  return errors;
}

export function createInitialFeedbackForm(existingFeedback) {
  return {
    technicalRating:
      existingFeedback?.technicalRating !== null &&
      existingFeedback?.technicalRating !== undefined
        ? String(existingFeedback.technicalRating)
        : '7',
    communicationRating:
      existingFeedback?.communicationRating !== null &&
      existingFeedback?.communicationRating !== undefined
        ? String(existingFeedback.communicationRating)
        : '7',
    problemSolvingRating:
      existingFeedback?.problemSolvingRating !== null &&
      existingFeedback?.problemSolvingRating !== undefined
        ? String(existingFeedback.problemSolvingRating)
        : '7',
    overallScore:
      existingFeedback?.overallScore !== null &&
      existingFeedback?.overallScore !== undefined
        ? String(existingFeedback.overallScore)
        : '75',
    recommendation: existingFeedback?.recommendation || 'HIRE',
    strengths: existingFeedback?.strengths || '',
    areasOfImprovement: existingFeedback?.areasOfImprovement || '',
    interviewRemarks: existingFeedback?.interviewRemarks || '',
  };
}

export function validateFeedbackForm(form) {
  const errors = {};
  for (const [field, label] of [
    ['technicalRating', 'Technical knowledge rating'],
    ['communicationRating', 'Communication rating'],
    ['problemSolvingRating', 'Problem-solving rating'],
  ]) {
    const val = Number.parseInt(form[field], 10);
    if (Number.isNaN(val) || val < 1 || val > 10) {
      errors[field] = `${label} must be between 1 and 10`;
    }
  }

  const score = Number(form.overallScore);
  if (
    form.overallScore === '' ||
    Number.isNaN(score) ||
    score < 0 ||
    score > 100
  ) {
    errors.overallScore = 'Overall score must be between 0.00 and 100.00';
  }

  if (!(form.strengths || '').trim()) {
    errors.strengths = 'Strengths summary is required';
  } else if (form.strengths.length > 1000) {
    errors.strengths = 'Strengths must not exceed 1000 characters';
  }

  if ((form.areasOfImprovement || '').length > 1000) {
    errors.areasOfImprovement = 'Areas of improvement must not exceed 1000 characters';
  }

  if ((form.interviewRemarks || '').length > 1000) {
    errors.interviewRemarks = 'Interview remarks must not exceed 1000 characters';
  }

  if (!form.recommendation) {
    errors.recommendation = 'Recommendation is required';
  }

  return errors;
}
