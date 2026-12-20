import { useCallback, useEffect, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Loader2,
  PlusCircle,
  Save,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { companyService } from '../../services/companyService';
import { parseApiError } from '../../utils/apiError';
import { CompanyStatusBanner } from '../../features/company/CompanyStatusBanner';
import { CompanyDetailsSection } from '../../features/company/CompanyDetailsSection';
import { RecruiterDetailsSection } from '../../features/company/RecruiterDetailsSection';
import {
  buildCompanyProfilePayload,
  buildRecruiterPayload,
  createEmptyCompanyForm,
  mapCompanyProfileToForm,
  validateCompanyProfileForm,
  validateRecruiterFields,
} from '../../features/company/companyFormUtils';

export default function CompanyProfile() {
  const { user } = useAuth();

  const [loading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState('');
  const [isNewProfile, setIsNewProfile] = useState(false);

  const [profileMeta, setProfileMeta] = useState(null);
  const [form, setForm] = useState(() => createEmptyCompanyForm());

  const [savingProfile, setSavingProfile] = useState(false);
  const [profileError, setProfileError] = useState('');
  const [profileSuccess, setProfileSuccess] = useState('');
  const [fieldErrors, setFieldErrors] = useState({});

  const [savingRecruiter, setSavingRecruiter] = useState(false);
  const [recruiterError, setRecruiterError] = useState('');
  const [recruiterSuccess, setRecruiterSuccess] = useState('');

  const applyProfileResponse = useCallback((profileData) => {
    setIsNewProfile(false);
    setProfileMeta({
      id: profileData.id,
      userId: profileData.userId,
      accountFullName: profileData.accountFullName,
      accountEmail: profileData.accountEmail,
      verificationStatus: profileData.verificationStatus,
      verificationRemarks: profileData.verificationRemarks,
      verifiedAt: profileData.verifiedAt,
      createdAt: profileData.createdAt,
      updatedAt: profileData.updatedAt,
    });
    setForm(mapCompanyProfileToForm(profileData));
  }, []);

  const loadCompanyProfile = useCallback(async () => {
    setLoading(true);
    setLoadError('');
    try {
      const profile = await companyService.getOwnProfile();
      applyProfileResponse(profile);
    } catch (err) {
      if (err.response?.status === 404) {
        setIsNewProfile(true);
        setProfileMeta(null);
        setForm(createEmptyCompanyForm());
      } else {
        const parsed = parseApiError(err, 'Unable to load company profile');
        setLoadError(parsed.message);
      }
    } finally {
      setLoading(false);
    }
  }, [applyProfileResponse]);

  useEffect(() => {
    loadCompanyProfile();
  }, [loadCompanyProfile]);

  const clearFieldError = (key) => {
    setFieldErrors((prev) => {
      if (!prev[key]) return prev;
      const next = { ...prev };
      delete next[key];
      return next;
    });
  };

  const handleCompanyFieldChange = (field, value) => {
    setForm((prev) => ({
      ...prev,
      [field]: value,
    }));
    clearFieldError(field);
  };

  const handleRecruiterFieldChange = (field, value) => {
    setForm((prev) => ({
      ...prev,
      recruiterInfo: {
        ...prev.recruiterInfo,
        [field]: value,
      },
    }));
    clearFieldError(`recruiterInfo.${field}`);
    clearFieldError(field);
  };

  const handleProfileSubmit = async (event) => {
    event.preventDefault();
    setProfileError('');
    setProfileSuccess('');
    setRecruiterError('');
    setRecruiterSuccess('');
    setFieldErrors({});

    const clientErrors = validateCompanyProfileForm(form, { includeRecruiter: true });
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      setProfileError('Please review the highlighted fields before saving.');
      return;
    }

    setSavingProfile(true);
    try {
      const payload = buildCompanyProfilePayload(form);
      const saved = isNewProfile
        ? await companyService.createProfile(payload)
        : await companyService.updateOwnProfile(payload);

      const createdNow = isNewProfile;
      applyProfileResponse(saved);
      setProfileSuccess(
        createdNow
          ? 'Company profile created successfully and submitted for Placement Cell verification.'
          : 'Company profile updated successfully.'
      );
    } catch (err) {
      const parsed = parseApiError(
        err,
        isNewProfile
          ? 'Unable to create company profile'
          : 'Unable to update company profile'
      );
      setProfileError(parsed.message);
      setFieldErrors(parsed.validationErrors || {});
    } finally {
      setSavingProfile(false);
    }
  };

  const handleSaveRecruiterOnly = async () => {
    if (isNewProfile) return;
    setRecruiterError('');
    setRecruiterSuccess('');
    setProfileError('');
    setProfileSuccess('');
    setFieldErrors({});

    const clientErrors = validateRecruiterFields(form.recruiterInfo);
    if (Object.keys(clientErrors).length > 0) {
      setFieldErrors(clientErrors);
      setRecruiterError('Please correct the highlighted recruiter fields.');
      return;
    }

    setSavingRecruiter(true);
    try {
      const saved = await companyService.updateOwnRecruiterInfo(
        buildRecruiterPayload(form.recruiterInfo)
      );
      applyProfileResponse(saved);
      setRecruiterSuccess('Primary recruiter information updated successfully.');
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update recruiter information');
      setRecruiterError(parsed.message);
      setFieldErrors(parsed.validationErrors || {});
    } finally {
      setSavingRecruiter(false);
    }
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-6xl animate-pulse space-y-6">
        <div className="h-32 rounded-xl border border-slate-200 bg-white" />
        <div className="h-80 rounded-xl border border-slate-200 bg-white" />
        <div className="h-56 rounded-xl border border-slate-200 bg-white" />
      </div>
    );
  }

  if (loadError) {
    return (
      <div className="mx-auto max-w-3xl rounded-xl border border-red-200 bg-red-50 p-6">
        <div className="flex items-start gap-3">
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-red-600" />
          <div>
            <h2 className="text-sm font-semibold text-red-900">
              Unable to Load Company Profile
            </h2>
            <p className="mt-1 text-sm text-red-700">{loadError}</p>
            <button
              type="button"
              onClick={loadCompanyProfile}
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
      <CompanyStatusBanner
        isNewProfile={isNewProfile}
        profileMeta={profileMeta}
        fallbackUser={user}
        logoUrl={form.logoUrl}
        companyName={form.companyName}
      />

      {isNewProfile && (
        <div className="rounded-xl border border-blue-200 bg-blue-50 px-5 py-4 text-sm text-blue-900">
          Complete your organization details and primary recruiter contact below to register your company with the Placement Cell.
        </div>
      )}

      {profileSuccess && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
          <div className="flex items-start gap-2">
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
            <span>{profileSuccess}</span>
          </div>
          <button
            type="button"
            onClick={() => setProfileSuccess('')}
            className="text-xs font-semibold text-emerald-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {profileError && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{profileError}</span>
          </div>
          <button
            type="button"
            onClick={() => setProfileError('')}
            className="text-xs font-semibold text-red-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {recruiterSuccess && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
          <div className="flex items-start gap-2">
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
            <span>{recruiterSuccess}</span>
          </div>
          <button
            type="button"
            onClick={() => setRecruiterSuccess('')}
            className="text-xs font-semibold text-emerald-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {recruiterError && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{recruiterError}</span>
          </div>
          <button
            type="button"
            onClick={() => setRecruiterError('')}
            className="text-xs font-semibold text-red-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      <form onSubmit={handleProfileSubmit} className="space-y-6" noValidate>
        <CompanyDetailsSection
          form={form}
          fieldErrors={fieldErrors}
          onChange={handleCompanyFieldChange}
        />

        <RecruiterDetailsSection
          recruiterInfo={form.recruiterInfo}
          fieldErrors={fieldErrors}
          onChange={handleRecruiterFieldChange}
          showIndependentSave={!isNewProfile}
          savingRecruiter={savingRecruiter}
          onSaveRecruiter={handleSaveRecruiterOnly}
        />

        <div className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-slate-200 bg-white px-6 py-4 shadow-sm">
          <p className="text-xs text-slate-500">
            Fields marked with <span className="text-red-500">*</span> are required by backend validation.
          </p>
          <button
            type="submit"
            disabled={savingProfile || savingRecruiter}
            className="inline-flex items-center gap-2 rounded-lg bg-blue-700 px-5 py-2.5 text-sm font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
          >
            {savingProfile ? (
              <Loader2 className="h-4 w-4 animate-spin" />
            ) : isNewProfile ? (
              <PlusCircle className="h-4 w-4" />
            ) : (
              <Save className="h-4 w-4" />
            )}
            {savingProfile
              ? 'Saving...'
              : isNewProfile
              ? 'Create Company Profile'
              : 'Save Full Company Profile'}
          </button>
        </div>
      </form>
    </div>
  );
}
