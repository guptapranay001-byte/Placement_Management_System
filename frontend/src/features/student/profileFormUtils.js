export const GENDER_OPTIONS = [
  { value: 'MALE', label: 'Male' },
  { value: 'FEMALE', label: 'Female' },
  { value: 'OTHER', label: 'Other' },
  { value: 'PREFER_NOT_TO_SAY', label: 'Prefer not to say' },
];

export function createEmptyCertification() {
  return {
    title: '',
    issuingOrganization: '',
    issueDate: '',
    expiryDate: '',
    credentialId: '',
    credentialUrl: '',
  };
}

export function createEmptyProfileForm() {
  return {
    personalInfo: {
      phone: '',
      alternatePhone: '',
      dateOfBirth: '',
      gender: '',
      address: '',
      city: '',
      state: '',
      pincode: '',
      linkedinUrl: '',
      githubUrl: '',
      portfolioUrl: '',
      bio: '',
    },
    academicDetails: {
      collegeName: '',
      course: '',
      branch: '',
      enrollmentNumber: '',
      currentSemester: '',
      graduationYear: '',
      cgpa: '',
      activeBacklogs: '0',
      totalBacklogs: '0',
    },
    educationDetails: {
      tenthSchool: '',
      tenthBoard: '',
      tenthPassingYear: '',
      tenthPercentage: '',
      twelfthSchool: '',
      twelfthBoard: '',
      twelfthPassingYear: '',
      twelfthPercentage: '',
      diplomaInstitution: '',
      diplomaBranch: '',
      diplomaPassingYear: '',
      diplomaPercentage: '',
      totalCredits: '',
      gapYears: '0',
      achievements: '',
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

function toNullableInt(value) {
  if (value === null || value === undefined || String(value).trim() === '') {
    return null;
  }
  const num = Number.parseInt(String(value).trim(), 10);
  return Number.isNaN(num) ? null : num;
}

function toNullableFloat(value) {
  if (value === null || value === undefined || String(value).trim() === '') {
    return null;
  }
  const num = Number(String(value).trim());
  return Number.isNaN(num) ? null : num;
}

export function mapProfileResponseToState(profile) {
  const personal = profile?.personalInfo || {};
  const academic = profile?.academicDetails || {};
  const education = profile?.educationDetails || {};

  return {
    form: {
      personalInfo: {
        phone: toInputStr(personal.phone),
        alternatePhone: toInputStr(personal.alternatePhone),
        dateOfBirth: toInputStr(personal.dateOfBirth),
        gender: toInputStr(personal.gender),
        address: toInputStr(personal.address),
        city: toInputStr(personal.city),
        state: toInputStr(personal.state),
        pincode: toInputStr(personal.pincode),
        linkedinUrl: toInputStr(personal.linkedinUrl),
        githubUrl: toInputStr(personal.githubUrl),
        portfolioUrl: toInputStr(personal.portfolioUrl),
        bio: toInputStr(personal.bio),
      },
      academicDetails: {
        collegeName: toInputStr(academic.collegeName),
        course: toInputStr(academic.course),
        branch: toInputStr(academic.branch),
        enrollmentNumber: toInputStr(academic.enrollmentNumber),
        currentSemester: toInputStr(academic.currentSemester),
        graduationYear: toInputStr(academic.graduationYear),
        cgpa: toInputStr(academic.cgpa),
        activeBacklogs: academic.activeBacklogs === undefined ? '0' : toInputStr(academic.activeBacklogs),
        totalBacklogs: academic.totalBacklogs === undefined ? '0' : toInputStr(academic.totalBacklogs),
      },
      educationDetails: {
        tenthSchool: toInputStr(education.tenthSchool),
        tenthBoard: toInputStr(education.tenthBoard),
        tenthPassingYear: toInputStr(education.tenthPassingYear),
        tenthPercentage: toInputStr(education.tenthPercentage),
        twelfthSchool: toInputStr(education.twelfthSchool),
        twelfthBoard: toInputStr(education.twelfthBoard),
        twelfthPassingYear: toInputStr(education.twelfthPassingYear),
        twelfthPercentage: toInputStr(education.twelfthPercentage),
        diplomaInstitution: toInputStr(education.diplomaInstitution),
        diplomaBranch: toInputStr(education.diplomaBranch),
        diplomaPassingYear: toInputStr(education.diplomaPassingYear),
        diplomaPercentage: toInputStr(education.diplomaPercentage),
        totalCredits: toInputStr(education.totalCredits),
        gapYears: education.gapYears === undefined ? '0' : toInputStr(education.gapYears),
        achievements: toInputStr(education.achievements),
      },
    },
    skills: Array.isArray(profile?.skills) ? [...profile.skills] : [],
    certifications: Array.isArray(profile?.certifications)
      ? profile.certifications.map((c) => ({
          title: toInputStr(c.title),
          issuingOrganization: toInputStr(c.issuingOrganization),
          issueDate: toInputStr(c.issueDate),
          expiryDate: toInputStr(c.expiryDate),
          credentialId: toInputStr(c.credentialId),
          credentialUrl: toInputStr(c.credentialUrl),
        }))
      : [],
  };
}

export function serializeCertification(cert) {
  return {
    title: cert.title.trim(),
    issuingOrganization: cert.issuingOrganization.trim(),
    issueDate: blankToNull(cert.issueDate),
    expiryDate: blankToNull(cert.expiryDate),
    credentialId: blankToNull(cert.credentialId),
    credentialUrl: blankToNull(cert.credentialUrl),
  };
}

export function buildProfilePayload(form, skills = [], certifications = []) {
  const { personalInfo, academicDetails, educationDetails } = form;

  return {
    personalInfo: {
      phone: blankToNull(personalInfo.phone),
      alternatePhone: blankToNull(personalInfo.alternatePhone),
      dateOfBirth: blankToNull(personalInfo.dateOfBirth),
      gender: blankToNull(personalInfo.gender),
      address: blankToNull(personalInfo.address),
      city: blankToNull(personalInfo.city),
      state: blankToNull(personalInfo.state),
      pincode: blankToNull(personalInfo.pincode),
      linkedinUrl: blankToNull(personalInfo.linkedinUrl),
      githubUrl: blankToNull(personalInfo.githubUrl),
      portfolioUrl: blankToNull(personalInfo.portfolioUrl),
      bio: blankToNull(personalInfo.bio),
    },
    academicDetails: {
      collegeName: academicDetails.collegeName.trim(),
      course: academicDetails.course.trim(),
      branch: academicDetails.branch.trim(),
      enrollmentNumber: academicDetails.enrollmentNumber.trim(),
      currentSemester: toNullableInt(academicDetails.currentSemester),
      graduationYear: toNullableInt(academicDetails.graduationYear),
      cgpa: toNullableFloat(academicDetails.cgpa),
      activeBacklogs: toNullableInt(academicDetails.activeBacklogs),
      totalBacklogs: toNullableInt(academicDetails.totalBacklogs) ?? 0,
    },
    educationDetails: {
      tenthSchool: blankToNull(educationDetails.tenthSchool),
      tenthBoard: blankToNull(educationDetails.tenthBoard),
      tenthPassingYear: toNullableInt(educationDetails.tenthPassingYear),
      tenthPercentage: toNullableFloat(educationDetails.tenthPercentage),
      twelfthSchool: blankToNull(educationDetails.twelfthSchool),
      twelfthBoard: blankToNull(educationDetails.twelfthBoard),
      twelfthPassingYear: toNullableInt(educationDetails.twelfthPassingYear),
      twelfthPercentage: toNullableFloat(educationDetails.twelfthPercentage),
      diplomaInstitution: blankToNull(educationDetails.diplomaInstitution),
      diplomaBranch: blankToNull(educationDetails.diplomaBranch),
      diplomaPassingYear: toNullableInt(educationDetails.diplomaPassingYear),
      diplomaPercentage: toNullableFloat(educationDetails.diplomaPercentage),
      totalCredits: toNullableFloat(educationDetails.totalCredits),
      gapYears: toNullableInt(educationDetails.gapYears) ?? 0,
      achievements: blankToNull(educationDetails.achievements),
    },
    skills: Array.isArray(skills) ? skills.map((s) => s.trim()).filter(Boolean) : [],
    certifications: Array.isArray(certifications)
      ? certifications.map(serializeCertification)
      : [],
  };
}

export function inputClassName(hasError) {
  return `mt-1 w-full rounded-lg border px-3 py-2 text-sm text-slate-900 focus:outline-none transition ${
    hasError
      ? 'border-red-400 bg-red-50/30 focus:border-red-600'
      : 'border-slate-300 bg-white focus:border-blue-600'
  }`;
}
