import { useCallback, useEffect, useState } from 'react';
import { Loader2, Save, CheckCircle2, AlertTriangle, PlusCircle } from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { studentService } from '../../services/studentService';
import { parseApiError } from '../../utils/apiError';
import { ProfileStatusHeader } from '../../features/student/ProfileStatusHeader';
import { PersonalContactSection } from '../../features/student/PersonalContactSection';
import { AcademicDetailsSection } from '../../features/student/AcademicDetailsSection';
import { EducationDetailsSection } from '../../features/student/EducationDetailsSection';
import { SkillsSection } from '../../features/student/SkillsSection';
import { CertificationsSection } from '../../features/student/CertificationsSection';
import {
  buildProfilePayload,
  createEmptyProfileForm,
  mapProfileResponseToState,
  serializeCertification,
} from '../../features/student/profileFormUtils';
import { getInstitutionDisplayName } from '../../features/auth/institutionalEmailUtils';

export default function Profile() {
  const { user } = useAuth();
  const lockedInstitutionName = getInstitutionDisplayName(user?.institution);
  const lockedBranch = user?.branch || '';

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [isNewProfile, setIsNewProfile] = useState(false);

  const [profileMeta, setProfileMeta] = useState(null);
  const [completion, setCompletion] = useState(null);

  const [form, setForm] = useState(() => createEmptyProfileForm());
  const [skills, setSkills] = useState([]);
  const [savedSkills, setSavedSkills] = useState([]);
  const [certifications, setCertifications] = useState([]);
  const [savedCertifications, setSavedCertifications] = useState([]);

  const [savingProfile, setSavingProfile] = useState(false);
  const [profileError, setProfileError] = useState('');
  const [profileFieldErrors, setProfileFieldErrors] = useState({});
  const [profileSuccess, setProfileSuccess] = useState('');

  const [savingSkills, setSavingSkills] = useState(false);
  const [skillsError, setSkillsError] = useState('');
  const [skillsFieldErrors, setSkillsFieldErrors] = useState({});
  const [skillsSuccess, setSkillsSuccess] = useState('');

  const [savingCertifications, setSavingCertifications] = useState(false);
  const [certError, setCertError] = useState('');
  const [certFieldErrors, setCertFieldErrors] = useState({});
  const [certSuccess, setCertSuccess] = useState('');

  const applyProfileState = useCallback((profileData, completionData = null) => {
    const mapped = mapProfileResponseToState(profileData);
    setIsNewProfile(false);
    setProfileMeta({
      id: profileData.id,
      userId: profileData.userId,
      fullName: profileData.fullName,
      email: profileData.email,
      verificationStatus: profileData.verificationStatus,
      placementStatus: profileData.placementStatus,
      verificationRemarks: profileData.verificationRemarks,
    });
    setCompletion(completionData || profileData.profileCompletion || null);
    setForm({
      ...mapped.form,
      academicDetails: {
        ...mapped.form.academicDetails,
        ...(lockedInstitutionName ? { collegeName: lockedInstitutionName } : {}),
        ...(lockedBranch ? { branch: lockedBranch } : {}),
      },
    });
    setSkills(mapped.skills);
    setSavedSkills(mapped.skills);
    setCertifications(mapped.certifications);
    setSavedCertifications(mapped.certifications);
  }, [lockedInstitutionName, lockedBranch]);

  const refreshCompletion = useCallback(async (fallbackCompletion) => {
    try {
      const latestCompletion = await studentService.getCompletion();
      setCompletion(latestCompletion);
    } catch {
      if (fallbackCompletion) {
        setCompletion(fallbackCompletion);
      }
    }
  }, []);

  const loadStudentProfile = useCallback(async () => {
    setLoading(true);
    setLoadError('');
    try {
      const profile = await studentService.getProfile();
      let latestCompletion = profile.profileCompletion || null;
      try {
        latestCompletion = await studentService.getCompletion();
      } catch {
        // Keep embedded profileCompletion if standalone fetch fails transiently
      }
      applyProfileState(profile, latestCompletion);
    } catch (err) {
      if (err.response?.status === 404) {
        setIsNewProfile(true);
        setProfileMeta(null);
        setCompletion(null);
        const empty = createEmptyProfileForm();
        setForm({
          ...empty,
          academicDetails: {
            ...empty.academicDetails,
            ...(lockedInstitutionName ? { collegeName: lockedInstitutionName } : {}),
            ...(lockedBranch ? { branch: lockedBranch } : {}),
          },
        });
        setSkills([]);
        setSavedSkills([]);
        setCertifications([]);
        setSavedCertifications([]);
      } else {
        const parsed = parseApiError(err, 'Unable to load your student profile');
        setLoadError(parsed.message);
      }
    } finally {
      setLoading(false);
    }
  }, [applyProfileState, lockedInstitutionName, lockedBranch]);

  useEffect(() => {
    loadStudentProfile();
  }, [loadStudentProfile]);

  const clearFieldError = (setter, prefix, field) => {
    const key = `${prefix}.${field}`;
    setter((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const handleSectionChange = (section) => (field, value) => {
    setForm((prev) => ({
      ...prev,
      [section]: {
        ...prev[section],
        [field]: value,
      },
    }));
    clearFieldError(setProfileFieldErrors, section, field);
  };

  const handleProfileSubmit = async (e) => {
    e.preventDefault();
    setProfileError('');
    setProfileFieldErrors({});
    setProfileSuccess('');
    setSavingProfile(true);

    try {
      const activeSkills = isNewProfile ? skills : savedSkills;
      const activeCerts = isNewProfile ? certifications : savedCertifications;
      const effectiveForm = {
        ...form,
        academicDetails: {
          ...form.academicDetails,
          ...(lockedInstitutionName ? { collegeName: lockedInstitutionName } : {}),
          ...(lockedBranch ? { branch: lockedBranch } : {}),
        },
      };
      const payload = buildProfilePayload(effectiveForm, activeSkills, activeCerts);

      const savedProfile = isNewProfile
        ? await studentService.createProfile(payload)
        : await studentService.updateProfile(payload);

      applyProfileState(savedProfile, savedProfile.profileCompletion);
      await refreshCompletion(savedProfile.profileCompletion);
      setProfileSuccess(
        isNewProfile
          ? 'Student profile created successfully.'
          : 'Student profile updated successfully.'
      );
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to save student profile');
      setProfileError(parsed.message);
      setProfileFieldErrors(parsed.validationErrors);
    } finally {
      setSavingProfile(false);
    }
  };

  const handleSaveSkills = async () => {
    setSkillsError('');
    setSkillsFieldErrors({});
    setSkillsSuccess('');
    setSavingSkills(true);

    try {
      const cleaned = skills.map((s) => s.trim()).filter(Boolean);
      const updated = await studentService.updateSkills(cleaned);
      setSkills(Array.isArray(updated.skills) ? updated.skills : []);
      setSavedSkills(Array.isArray(updated.skills) ? updated.skills : []);
      await refreshCompletion(updated.profileCompletion);
      setSkillsSuccess('Skills updated successfully.');
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update skills');
      setSkillsError(parsed.message);
      setSkillsFieldErrors(parsed.validationErrors);
    } finally {
      setSavingSkills(false);
    }
  };

  const handleSaveCertifications = async () => {
    setCertError('');
    setCertFieldErrors({});
    setCertSuccess('');
    setSavingCertifications(true);

    try {
      const payload = certifications.map(serializeCertification);
      const updated = await studentService.updateCertifications(payload);
      const mapped = mapProfileResponseToState(updated);
      setCertifications(mapped.certifications);
      setSavedCertifications(mapped.certifications);
      await refreshCompletion(updated.profileCompletion);
      setCertSuccess('Certifications updated successfully.');
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update certifications');
      setCertError(parsed.message);
      setCertFieldErrors(parsed.validationErrors);
    } finally {
      setSavingCertifications(false);
    }
  };

  if (loading) {
    return (
      <div className="flex min-h-[320px] items-center justify-center rounded-xl border border-slate-200 bg-white p-8">
        <div className="flex items-center gap-2 text-sm text-slate-600">
          <Loader2 className="h-5 w-5 animate-spin text-blue-700" />
          Loading student profile...
        </div>
      </div>
    );
  }

  if (loadError) {
    return (
      <div className="rounded-xl border border-red-200 bg-red-50 p-6">
        <div className="flex items-start gap-3">
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" />
          <div>
            <h2 className="text-sm font-semibold text-red-900">Unable to Load Profile</h2>
            <p className="mt-1 text-sm text-red-700">{loadError}</p>
            <button
              type="button"
              onClick={loadStudentProfile}
              className="mt-3 rounded-lg bg-red-700 px-4 py-1.5 text-xs font-semibold text-white hover:bg-red-800"
            >
              Retry
            </button>
          </div>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-6xl space-y-6">
      <ProfileStatusHeader
        fullName={profileMeta?.fullName || user?.fullName}
        email={profileMeta?.email || user?.email}
        isNewProfile={isNewProfile}
        verificationStatus={profileMeta?.verificationStatus}
        placementStatus={profileMeta?.placementStatus}
        verificationRemarks={profileMeta?.verificationRemarks}
        completion={completion}
      />

      {isNewProfile && (
        <div className="flex items-start gap-3 rounded-xl border border-blue-200 bg-blue-50 px-4 py-3 text-sm text-blue-900">
          <PlusCircle className="mt-0.5 h-5 w-5 shrink-0 text-blue-700" />
          <div>
            <p className="font-semibold">Complete your initial student profile</p>
            <p className="mt-0.5 text-xs text-blue-800">
              Fill out your academic details below and optionally include personal details, 10th/12th scores, skills, and certifications before creating your profile.
            </p>
          </div>
        </div>
      )}

      {profileSuccess && (
        <div className="flex items-center gap-2 rounded-xl border border-emerald-200 bg-emerald-50 px-4 py-3 text-sm text-emerald-800">
          <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-600" />
          {profileSuccess}
        </div>
      )}

      {profileError && (
        <div className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-800">
          <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
          <div>
            <p className="font-medium">{profileError}</p>
            {Object.keys(profileFieldErrors).length > 0 && (
              <p className="mt-0.5 text-xs text-red-700">
                Please review the highlighted fields below.
              </p>
            )}
          </div>
        </div>
      )}

      <form onSubmit={handleProfileSubmit} className="space-y-6">
        <PersonalContactSection
          data={form.personalInfo}
          onChange={handleSectionChange('personalInfo')}
          fieldErrors={profileFieldErrors}
        />

        <AcademicDetailsSection
          data={form.academicDetails}
          onChange={handleSectionChange('academicDetails')}
          fieldErrors={profileFieldErrors}
          isVerified={profileMeta?.verificationStatus === 'VERIFIED'}
          lockedInstitutionName={lockedInstitutionName}
          lockedBranch={lockedBranch}
        />

        <EducationDetailsSection
          data={form.educationDetails}
          onChange={handleSectionChange('educationDetails')}
          fieldErrors={profileFieldErrors}
        />

        <div className="flex items-center justify-end gap-3 rounded-xl border border-slate-200 bg-white px-6 py-4 shadow-sm">
          {!isNewProfile && (
            <span className="mr-auto text-xs text-slate-500">
              Skills and certifications below can be saved independently.
            </span>
          )}
          <button
            type="submit"
            disabled={savingProfile}
            className="inline-flex items-center gap-2 rounded-lg bg-blue-700 px-5 py-2.5 text-sm font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
          >
            {savingProfile ? (
              <Loader2 className="h-4 w-4 animate-spin" />
            ) : (
              <Save className="h-4 w-4" />
            )}
            {savingProfile
              ? isNewProfile
                ? 'Creating Profile...'
                : 'Saving Changes...'
              : isNewProfile
              ? 'Create Profile'
              : 'Save Profile Changes'}
          </button>
        </div>
      </form>

      <SkillsSection
        skills={skills}
        onChangeSkills={setSkills}
        isNewProfile={isNewProfile}
        saving={savingSkills}
        error={skillsError}
        fieldErrors={skillsFieldErrors}
        successMessage={skillsSuccess}
        onSaveSkills={handleSaveSkills}
      />

      <CertificationsSection
        certifications={certifications}
        onChangeCertifications={(next) => {
          setCertifications(next);
          setCertFieldErrors({});
        }}
        isNewProfile={isNewProfile}
        saving={savingCertifications}
        error={certError}
        fieldErrors={certFieldErrors}
        successMessage={certSuccess}
        onSaveCertifications={handleSaveCertifications}
      />
    </div>
  );
}
