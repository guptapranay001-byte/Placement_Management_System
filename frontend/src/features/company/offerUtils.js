import {
  fromDateTimeLocalInput,
  toDateInput,
  toDateTimeLocalInput,
} from './recruitmentUtils.js';

export const OFFER_STATUS_OPTIONS = [
  { value: '', label: 'All Statuses' },
  { value: 'DRAFT', label: 'Draft' },
  { value: 'PENDING', label: 'Pending Response' },
  { value: 'ACCEPTED', label: 'Accepted' },
  { value: 'REJECTED', label: 'Rejected' },
  { value: 'EXPIRED', label: 'Expired' },
  { value: 'WITHDRAWN', label: 'Withdrawn' },
];

export function isOfferEditable(status) {
  return status === 'DRAFT';
}

export function canReleaseOffer(status) {
  return status === 'DRAFT';
}

export function canWithdrawOffer(status) {
  return status === 'DRAFT' || status === 'PENDING';
}

export function canModifyOfferLetter(status) {
  return status === 'DRAFT' || status === 'PENDING';
}

export function formatInrAmount(amount) {
  if (amount === null || amount === undefined || amount === '') {
    return 'Not specified';
  }
  const num = Number(amount);
  if (Number.isNaN(num)) return String(amount);
  return `INR ${num.toLocaleString('en-IN')}`;
}

export function createEmptyOfferForm(defaultApplication = null) {
  return {
    applicationId: defaultApplication?.id ? String(defaultApplication.id) : '',
    jobTitle: defaultApplication?.jobTitle || '',
    employmentType: 'FULL_TIME',
    workLocation: '',
    ctcLpa: '',
    baseSalary: '',
    joiningBonus: '',
    performanceBonus: '',
    otherCompensationDetails: '',
    offerReleaseDate: '',
    offerExpiryDate: '',
    expectedJoiningDate: '',
    recruiterRemarks: '',
  };
}

function toInputStr(val) {
  return val === null || val === undefined ? '' : String(val);
}

export function mapOfferToForm(offer) {
  return {
    applicationId: offer?.applicationId ? String(offer.applicationId) : '',
    jobTitle: toInputStr(offer?.jobTitle),
    employmentType: offer?.employmentType || 'FULL_TIME',
    workLocation: toInputStr(offer?.workLocation),
    ctcLpa: toInputStr(offer?.ctcLpa),
    baseSalary: toInputStr(offer?.baseSalary),
    joiningBonus: toInputStr(offer?.joiningBonus),
    performanceBonus: toInputStr(offer?.performanceBonus),
    otherCompensationDetails: toInputStr(offer?.otherCompensationDetails),
    offerReleaseDate: toDateTimeLocalInput(offer?.offerReleaseDate),
    offerExpiryDate: toDateTimeLocalInput(offer?.offerExpiryDate),
    expectedJoiningDate: toDateInput(offer?.expectedJoiningDate),
    recruiterRemarks: toInputStr(offer?.recruiterRemarks),
  };
}

function optionalNumber(rawValue) {
  if (rawValue === null || rawValue === undefined || String(rawValue).trim() === '') {
    return null;
  }
  const num = Number(String(rawValue).trim());
  return Number.isNaN(num) ? null : num;
}

export function buildOfferPayload(form, isEdit = false) {
  const payload = {
    jobTitle: (form.jobTitle || '').trim(),
    employmentType: form.employmentType,
    workLocation: (form.workLocation || '').trim(),
    ctcLpa: Number(form.ctcLpa),
    baseSalary: optionalNumber(form.baseSalary),
    joiningBonus: optionalNumber(form.joiningBonus),
    performanceBonus: optionalNumber(form.performanceBonus),
    otherCompensationDetails: (form.otherCompensationDetails || '').trim()
      ? form.otherCompensationDetails.trim()
      : null,
    offerReleaseDate: fromDateTimeLocalInput(form.offerReleaseDate),
    offerExpiryDate: fromDateTimeLocalInput(form.offerExpiryDate),
    expectedJoiningDate: (form.expectedJoiningDate || '').trim(),
    recruiterRemarks: (form.recruiterRemarks || '').trim()
      ? form.recruiterRemarks.trim()
      : null,
  };

  if (!isEdit) {
    payload.applicationId = Number(form.applicationId);
  }
  return payload;
}

export function validateOfferForm(form, isEdit = false) {
  const errors = {};

  if (!isEdit && !form.applicationId) {
    errors.applicationId = 'Selected applicant is required';
  }

  const jobTitle = (form.jobTitle || '').trim();
  if (!jobTitle) {
    errors.jobTitle = 'Job title is required';
  } else if (jobTitle.length < 2 || jobTitle.length > 200) {
    errors.jobTitle = 'Job title must be between 2 and 200 characters';
  }

  if (!form.employmentType) {
    errors.employmentType = 'Employment type is required';
  }

  const workLocation = (form.workLocation || '').trim();
  if (!workLocation) {
    errors.workLocation = 'Work location is required';
  } else if (workLocation.length < 2 || workLocation.length > 150) {
    errors.workLocation = 'Work location must be between 2 and 150 characters';
  }

  const ctc = Number(form.ctcLpa);
  if (form.ctcLpa === '' || Number.isNaN(ctc) || ctc <= 0) {
    errors.ctcLpa = 'CTC (LPA) must be positive';
  }

  for (const [field, label] of [
    ['baseSalary', 'Base salary'],
    ['joiningBonus', 'Joining bonus'],
    ['performanceBonus', 'Performance bonus'],
  ]) {
    if (form[field] !== '' && form[field] !== null && form[field] !== undefined) {
      const val = Number(form[field]);
      if (Number.isNaN(val) || val < 0) {
        errors[field] = `${label} must not be negative`;
      }
    }
  }

  if ((form.otherCompensationDetails || '').length > 1000) {
    errors.otherCompensationDetails =
      'Other compensation details must not exceed 1000 characters';
  }

  if (!form.offerExpiryDate) {
    errors.offerExpiryDate = 'Offer expiry date is required';
  } else {
    const expiryDate = new Date(form.offerExpiryDate);
    if (Number.isNaN(expiryDate.getTime()) || expiryDate.getTime() <= Date.now()) {
      errors.offerExpiryDate = 'Offer expiry date must be in the future';
    } else if (form.offerReleaseDate) {
      const releaseDate = new Date(form.offerReleaseDate);
      if (!Number.isNaN(releaseDate.getTime()) && expiryDate <= releaseDate) {
        errors.offerExpiryDate = 'Offer expiry date must be after offer release date';
      }
    }
  }

  if (!form.expectedJoiningDate) {
    errors.expectedJoiningDate = 'Expected joining date is required';
  } else {
    const todayStr = new Date().toISOString().slice(0, 10);
    if (form.expectedJoiningDate < todayStr) {
      errors.expectedJoiningDate = 'Expected joining date cannot be in the past';
    } else if (
      form.offerReleaseDate &&
      form.expectedJoiningDate < form.offerReleaseDate.slice(0, 10)
    ) {
      errors.expectedJoiningDate =
        'Expected joining date must not be before offer release date';
    }
  }

  if ((form.recruiterRemarks || '').length > 1000) {
    errors.recruiterRemarks = 'Recruiter remarks must not exceed 1000 characters';
  }

  return errors;
}
