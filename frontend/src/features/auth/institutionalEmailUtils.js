export const ALLOWED_FOUNDATION_BRANCHES = Object.freeze([
  'CSE',
  'IT',
  'CSAI',
  'ME',
  'CE',
  'EE',
  'AIDS',
  'ECE',
]);

export const INSTITUTION_DISPLAY_NAMES = Object.freeze({
  JECRC_FOUNDATION: 'JECRC Foundation',
  JECRC_UNIVERSITY: 'JECRC University',
});

export const UNIVERSITY_REGISTRATION_ENABLED =
  import.meta.env?.VITE_ENABLE_UNIVERSITY_EMAIL === 'true';

export const UNSUPPORTED_STUDENT_DOMAIN_MESSAGE = UNIVERSITY_REGISTRATION_ENABLED
  ? 'Student registration requires a valid @jecrc.ac.in (JECRC Foundation) or @jecrcu.edu.in (JECRC University) email address'
  : 'Student registration currently supports JECRC Foundation (@jecrc.ac.in) institutional email addresses only';

export const UNIVERSITY_REGISTRATION_DISABLED_MESSAGE =
  'JECRC University (@jecrcu.edu.in) registration is currently disabled. Please use your JECRC Foundation (@jecrc.ac.in) email address';

export const INVALID_FOUNDATION_FORMAT_MESSAGE =
  `JECRC Foundation emails must follow name.branchYY@jecrc.ac.in with an allowed branch code (${ALLOWED_FOUNDATION_BRANCHES.join(', ')}) and 2 digits`;

export const INVALID_UNIVERSITY_FORMAT_MESSAGE =
  'JECRC University emails must be a valid email address ending with @jecrcu.edu.in';

const FOUNDATION_LOCAL_PART_PATTERN =
  /^[a-z0-9_-]+(?:\.[a-z0-9_-]+)*\.(csai|aids|cse|ece|it|me|ce|ee)\d{2}$/;

const UNIVERSITY_LOCAL_PART_PATTERN =
  /^[a-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*$/;

export function getInstitutionDisplayName(institution) {
  if (!institution) return '';
  return INSTITUTION_DISPLAY_NAMES[institution] || '';
}

export function evaluateStudentInstitutionalEmail(rawEmail) {
  const normalized = (rawEmail || '').trim().toLowerCase();

  if (!normalized) {
    return {
      valid: false,
      institution: null,
      branch: null,
      displayName: '',
      error: '',
    };
  }

  const atIndex = normalized.indexOf('@');
  if (
    atIndex <= 0 ||
    atIndex !== normalized.lastIndexOf('@') ||
    atIndex >= normalized.length - 1
  ) {
    return {
      valid: false,
      institution: null,
      branch: null,
      displayName: '',
      error: UNSUPPORTED_STUDENT_DOMAIN_MESSAGE,
    };
  }

  const localPart = normalized.slice(0, atIndex);
  const domain = normalized.slice(atIndex + 1);

  if (localPart.length > 64 || normalized.length > 255) {
    return {
      valid: false,
      institution: null,
      branch: null,
      displayName: '',
      error:
        domain === 'jecrc.ac.in'
          ? INVALID_FOUNDATION_FORMAT_MESSAGE
          : domain === 'jecrcu.edu.in'
            ? UNIVERSITY_REGISTRATION_ENABLED
              ? INVALID_UNIVERSITY_FORMAT_MESSAGE
              : UNIVERSITY_REGISTRATION_DISABLED_MESSAGE
            : UNSUPPORTED_STUDENT_DOMAIN_MESSAGE,
    };
  }

  if (domain === 'jecrc.ac.in') {
    const match = FOUNDATION_LOCAL_PART_PATTERN.exec(localPart);
    if (!match) {
      return {
        valid: false,
        institution: null,
        branch: null,
        displayName: '',
        error: INVALID_FOUNDATION_FORMAT_MESSAGE,
      };
    }
    return {
      valid: true,
      institution: 'JECRC_FOUNDATION',
      branch: match[1].toUpperCase(),
      displayName: INSTITUTION_DISPLAY_NAMES.JECRC_FOUNDATION,
      error: '',
    };
  }

  if (domain === 'jecrcu.edu.in') {
    if (!UNIVERSITY_REGISTRATION_ENABLED) {
      return {
        valid: false,
        institution: null,
        branch: null,
        displayName: '',
        error: UNIVERSITY_REGISTRATION_DISABLED_MESSAGE,
      };
    }
    if (!UNIVERSITY_LOCAL_PART_PATTERN.test(localPart)) {
      return {
        valid: false,
        institution: null,
        branch: null,
        displayName: '',
        error: INVALID_UNIVERSITY_FORMAT_MESSAGE,
      };
    }
    return {
      valid: true,
      institution: 'JECRC_UNIVERSITY',
      branch: null,
      displayName: INSTITUTION_DISPLAY_NAMES.JECRC_UNIVERSITY,
      error: '',
    };
  }

  return {
    valid: false,
    institution: null,
    branch: null,
    displayName: '',
    error: UNSUPPORTED_STUDENT_DOMAIN_MESSAGE,
  };
}
