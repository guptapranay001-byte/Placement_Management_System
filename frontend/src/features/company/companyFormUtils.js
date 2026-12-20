export const COMPANY_SIZE_OPTIONS = [
  { value: 'STARTUP_1_50', label: 'Startup (1 - 50 employees)' },
  { value: 'SMALL_51_200', label: 'Small (51 - 200 employees)' },
  { value: 'MEDIUM_201_1000', label: 'Medium (201 - 1,000 employees)' },
  { value: 'LARGE_1001_5000', label: 'Large (1,001 - 5,000 employees)' },
  { value: 'ENTERPRISE_5000_PLUS', label: 'Enterprise (5,000+ employees)' },
];

export function formatCompanySize(size) {
  const match = COMPANY_SIZE_OPTIONS.find((opt) => opt.value === size);
  return match ? match.label : 'Not specified';
}

export function createEmptyCompanyForm() {
  return {
    companyName: '',
    industry: '',
    website: '',
    description: '',
    location: '',
    companySize: '',
    contactEmail: '',
    contactNumber: '',
    logoUrl: '',
    recruiterInfo: {
      name: '',
      designation: '',
      email: '',
      phone: '',
      linkedinUrl: '',
    },
  };
}

function toInputStr(value) {
  return value === null || value === undefined ? '' : String(value);
}

function blankToNull(value) {
  if (value === null || value === undefined) return null;
  const trimmed = String(value).trim();
  return trimmed === '' ? null : trimmed;
}

export function mapCompanyProfileToForm(profile) {
  const recruiter = profile?.recruiterInfo || {};
  return {
    companyName: toInputStr(profile?.companyName),
    industry: toInputStr(profile?.industry),
    website: toInputStr(profile?.website),
    description: toInputStr(profile?.description),
    location: toInputStr(profile?.location),
    companySize: toInputStr(profile?.companySize),
    contactEmail: toInputStr(profile?.contactEmail),
    contactNumber: toInputStr(profile?.contactNumber),
    logoUrl: toInputStr(profile?.logoUrl),
    recruiterInfo: {
      name: toInputStr(recruiter.name),
      designation: toInputStr(recruiter.designation),
      email: toInputStr(recruiter.email),
      phone: toInputStr(recruiter.phone),
      linkedinUrl: toInputStr(recruiter.linkedinUrl),
    },
  };
}

export function buildRecruiterPayload(recruiter) {
  return {
    name: (recruiter?.name || '').trim(),
    designation: blankToNull(recruiter?.designation),
    email: (recruiter?.email || '').trim(),
    phone: blankToNull(recruiter?.phone),
    linkedinUrl: blankToNull(recruiter?.linkedinUrl),
  };
}

export function buildCompanyProfilePayload(form) {
  return {
    companyName: (form.companyName || '').trim(),
    industry: (form.industry || '').trim(),
    website: blankToNull(form.website),
    description: blankToNull(form.description),
    location: (form.location || '').trim(),
    companySize: form.companySize || null,
    contactEmail: (form.contactEmail || '').trim(),
    contactNumber: blankToNull(form.contactNumber),
    logoUrl: blankToNull(form.logoUrl),
    recruiterInfo: buildRecruiterPayload(form.recruiterInfo),
  };
}

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const HTTP_URL_PATTERN = /^https?:\/\/.+/i;
const PHONE_PATTERN = /^[0-9+\-\s]{7,20}$/;

export function validateRecruiterFields(recruiter = {}) {
  const errors = {};
  const name = (recruiter.name || '').trim();
  const designation = (recruiter.designation || '').trim();
  const email = (recruiter.email || '').trim();
  const phone = (recruiter.phone || '').trim();
  const linkedinUrl = (recruiter.linkedinUrl || '').trim();

  if (!name) {
    errors['recruiterInfo.name'] = 'Recruiter name is required';
  } else if (name.length < 2 || name.length > 150) {
    errors['recruiterInfo.name'] = 'Recruiter name must be between 2 and 150 characters';
  }

  if (designation.length > 120) {
    errors['recruiterInfo.designation'] = 'Recruiter designation must not exceed 120 characters';
  }

  if (!email) {
    errors['recruiterInfo.email'] = 'Recruiter email is required';
  } else if (!EMAIL_PATTERN.test(email)) {
    errors['recruiterInfo.email'] = 'Recruiter email must be a valid email address';
  } else if (email.length > 255) {
    errors['recruiterInfo.email'] = 'Recruiter email must not exceed 255 characters';
  }

  if (phone && !PHONE_PATTERN.test(phone)) {
    errors['recruiterInfo.phone'] = 'Recruiter phone must be 7-20 valid characters';
  }

  if (linkedinUrl) {
    if (!HTTP_URL_PATTERN.test(linkedinUrl)) {
      errors['recruiterInfo.linkedinUrl'] =
        'Recruiter LinkedIn URL must start with http:// or https://';
    } else if (linkedinUrl.length > 300) {
      errors['recruiterInfo.linkedinUrl'] =
        'Recruiter LinkedIn URL must not exceed 300 characters';
    }
  }

  return errors;
}

export function validateCompanyProfileForm(form, { includeRecruiter = true } = {}) {
  const errors = {};

  const companyName = (form.companyName || '').trim();
  const industry = (form.industry || '').trim();
  const website = (form.website || '').trim();
  const description = form.description || '';
  const location = (form.location || '').trim();
  const contactEmail = (form.contactEmail || '').trim();
  const contactNumber = (form.contactNumber || '').trim();
  const logoUrl = (form.logoUrl || '').trim();

  if (!companyName) {
    errors.companyName = 'Company name is required';
  } else if (companyName.length < 2 || companyName.length > 200) {
    errors.companyName = 'Company name must be between 2 and 200 characters';
  }

  if (!industry) {
    errors.industry = 'Industry is required';
  } else if (industry.length > 120) {
    errors.industry = 'Industry must not exceed 120 characters';
  }

  if (website) {
    if (!HTTP_URL_PATTERN.test(website)) {
      errors.website = 'Website must start with http:// or https://';
    } else if (website.length > 255) {
      errors.website = 'Website must not exceed 255 characters';
    }
  }

  if (description.length > 2000) {
    errors.description = 'Description must not exceed 2000 characters';
  }

  if (!location) {
    errors.location = 'Location is required';
  } else if (location.length > 150) {
    errors.location = 'Location must not exceed 150 characters';
  }

  if (!form.companySize) {
    errors.companySize = 'Company size is required';
  }

  if (!contactEmail) {
    errors.contactEmail = 'Contact email is required';
  } else if (!EMAIL_PATTERN.test(contactEmail)) {
    errors.contactEmail = 'Contact email must be a valid email address';
  } else if (contactEmail.length > 255) {
    errors.contactEmail = 'Contact email must not exceed 255 characters';
  }

  if (contactNumber && !PHONE_PATTERN.test(contactNumber)) {
    errors.contactNumber = 'Contact number must be 7-20 valid characters';
  }

  if (logoUrl) {
    if (!HTTP_URL_PATTERN.test(logoUrl)) {
      errors.logoUrl = 'Logo URL must start with http:// or https://';
    } else if (logoUrl.length > 500) {
      errors.logoUrl = 'Logo URL must not exceed 500 characters';
    }
  }

  if (includeRecruiter) {
    Object.assign(errors, validateRecruiterFields(form.recruiterInfo));
  }

  return errors;
}

export function companyInputClassName(hasError) {
  return `mt-1 w-full rounded-lg border px-3 py-2 text-sm text-slate-900 placeholder:text-slate-400 focus:outline-none ${
    hasError
      ? 'border-red-400 bg-red-50/40 focus:border-red-600'
      : 'border-slate-300 bg-white focus:border-blue-600'
  }`;
}

export function getCompanyProfileChecklist(profile) {
  if (!profile) return [];
  const recruiter = profile.recruiterInfo || {};
  return [
    { label: 'Core Company Identity', complete: Boolean(profile.companyName && profile.industry && profile.location) },
    { label: 'Company Size & Contact Email', complete: Boolean(profile.companySize && profile.contactEmail) },
    { label: 'Primary Recruiter Contact', complete: Boolean(recruiter.name && recruiter.email) },
    { label: 'Company Website', complete: Boolean(profile.website) },
    { label: 'Company Description', complete: Boolean(profile.description) },
    { label: 'Contact Number / Recruiter Phone', complete: Boolean(profile.contactNumber || recruiter.phone) },
    { label: 'Admin Verification Approved', complete: profile.verificationStatus === 'VERIFIED' },
  ];
}
