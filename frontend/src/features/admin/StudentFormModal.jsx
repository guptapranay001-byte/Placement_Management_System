import { useCallback, useEffect, useState } from 'react';
import {
  GraduationCap,
  AlertTriangle,
  Loader2,
  Search,
  UserCheck,
  Lock,
  RefreshCw,
  X,
} from 'lucide-react';
import { studentService } from '../../services/studentService';
import { parseApiError } from '../../utils/apiError';
import { PersonalContactSection } from '../student/PersonalContactSection';
import { AcademicDetailsSection } from '../student/AcademicDetailsSection';
import { EducationDetailsSection } from '../student/EducationDetailsSection';
import {
  buildProfilePayload,
  createEmptyProfileForm,
  mapProfileResponseToState,
} from '../student/profileFormUtils';
import {
  applyLockedAcademicValues,
  buildUnprofiledStudentParams,
  resolveStudentAcademicLocks,
  validateAdminUserId,
} from './adminUtils';
import { FOUNDATION_BRANCH_OPTIONS } from './branchAdminUtils';

export function StudentFormModal({
  open,
  mode = 'create',
  initialStudent = null,
  isBranchAdmin = false,
  assignedBranch = '',
  loadingInitial = false,
  submitting = false,
  apiError = '',
  apiFieldErrors = {},
  onClose,
  onSubmit,
}) {
  const isEdit = mode === 'edit';
  const academicLocks = resolveStudentAcademicLocks({
    isBranchAdmin,
    branch: assignedBranch,
    mode,
    initialStudent,
  });

  const [userId, setUserId] = useState('');
  const [form, setForm] = useState(() => createEmptyProfileForm());
  const [skillsText, setSkillsText] = useState('');
  const [preservedCerts, setPreservedCerts] = useState([]);
  const [clientErrors, setClientErrors] = useState({});
  const [formError, setFormError] = useState('');

  // Unprofiled STUDENT user selector state (create mode only)
  const [unprofiledSearch, setUnprofiledSearch] = useState('');
  const [unprofiledBranchFilter, setUnprofiledBranchFilter] = useState('');
  const [unprofiledUsers, setUnprofiledUsers] = useState([]);
  const [unprofiledLoading, setUnprofiledLoading] = useState(false);
  const [unprofiledError, setUnprofiledError] = useState('');
  const [selectedUnprofiledUser, setSelectedUnprofiledUser] = useState(null);

  useEffect(() => {
    if (!open) return;
    if (isEdit && initialStudent) {
      const mapped = mapProfileResponseToState(initialStudent);
      const nextAcademic = applyLockedAcademicValues(mapped.form.academicDetails, academicLocks);
      setForm({
        ...mapped.form,
        academicDetails: nextAcademic,
      });
      setSkillsText(mapped.skills.join(', '));
      setPreservedCerts(mapped.certifications);
      setUserId(initialStudent.userId ? String(initialStudent.userId) : '');
    } else {
      const emptyForm = createEmptyProfileForm();
      setUserId('');
      setForm({
        ...emptyForm,
        academicDetails: applyLockedAcademicValues(emptyForm.academicDetails, academicLocks),
      });
      setSkillsText('');
      setPreservedCerts([]);
    }
    setUnprofiledSearch('');
    setUnprofiledBranchFilter('');
    setUnprofiledUsers([]);
    setUnprofiledError('');
    setSelectedUnprofiledUser(null);
    setClientErrors({});
    setFormError('');
  }, [open, isEdit, initialStudent, academicLocks.isLocked, academicLocks.lockedInstitutionName, academicLocks.lockedBranch]);

  const fetchUnprofiledUsers = useCallback(async () => {
    if (!open || isEdit) return;
    setUnprofiledLoading(true);
    setUnprofiledError('');
    try {
      const params = buildUnprofiledStudentParams({
        page: 0,
        size: 20,
        sort: 'createdAt,desc',
        search: unprofiledSearch,
        branch: unprofiledBranchFilter,
        isBranchAdmin,
      });
      const response = await studentService.listUnprofiledUsers(params);
      setUnprofiledUsers(response?.content || []);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load unprofiled student accounts');
      setUnprofiledError(parsed.message);
      setUnprofiledUsers([]);
    } finally {
      setUnprofiledLoading(false);
    }
  }, [open, isEdit, unprofiledSearch, unprofiledBranchFilter, isBranchAdmin]);

  useEffect(() => {
    if (!open || isEdit) return undefined;
    const timer = setTimeout(() => {
      fetchUnprofiledUsers();
    }, 200);
    return () => clearTimeout(timer);
  }, [open, isEdit, fetchUnprofiledUsers]);

  useEffect(() => {
    if (!open) return undefined;
    const onKeyDown = (e) => {
      if (e.key === 'Escape' && !submitting) {
        onClose?.();
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, [open, submitting, onClose]);

  if (!open) return null;

  const mergedErrors = { ...clientErrors, ...apiFieldErrors };

  const handleSectionChange = (section) => (field, value) => {
    if (
      academicLocks.isLocked &&
      section === 'academicDetails' &&
      (field === 'collegeName' || field === 'branch')
    ) {
      return;
    }
    setForm((prev) => ({
      ...prev,
      [section]: {
        ...prev[section],
        [field]: value,
      },
    }));
    const errorKey = `${section}.${field}`;
    setClientErrors((prev) => {
      if (!prev[errorKey]) return prev;
      const next = { ...prev };
      delete next[errorKey];
      return next;
    });
  };

  const handleSelectUnprofiledUser = (candidate) => {
    if (!candidate) return;
    setSelectedUnprofiledUser(candidate);
    setUserId(String(candidate.userId));
    setClientErrors((prev) => {
      if (!prev.userId) return prev;
      const next = { ...prev };
      delete next.userId;
      return next;
    });
    if (!academicLocks.isLocked) {
      setForm((prev) => ({
        ...prev,
        academicDetails: {
          ...prev.academicDetails,
          branch: candidate.branch || prev.academicDetails.branch,
          collegeName:
            candidate.institution === 'JECRC_FOUNDATION' && !prev.academicDetails.collegeName
              ? 'JECRC Foundation'
              : prev.academicDetails.collegeName,
        },
      }));
    }
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (submitting) return;
    setFormError('');

    const localErrors = {};
    if (!isEdit) {
      const userIdErr = validateAdminUserId(userId);
      if (userIdErr) localErrors.userId = userIdErr;
    }

    const academic = applyLockedAcademicValues(form.academicDetails, academicLocks);
    if (!academic.collegeName?.trim()) {
      localErrors['academicDetails.collegeName'] = 'College name is required';
    }
    if (!academic.course?.trim()) {
      localErrors['academicDetails.course'] = 'Course is required';
    }
    if (!academic.branch?.trim()) {
      localErrors['academicDetails.branch'] = 'Branch is required';
    }
    if (!academic.enrollmentNumber?.trim()) {
      localErrors['academicDetails.enrollmentNumber'] = 'Enrollment number is required';
    }
    if (!academic.currentSemester) {
      localErrors['academicDetails.currentSemester'] = 'Current semester is required';
    }
    if (!academic.graduationYear) {
      localErrors['academicDetails.graduationYear'] = 'Graduation year is required';
    }
    if (academic.cgpa === '' || academic.cgpa === null || academic.cgpa === undefined) {
      localErrors['academicDetails.cgpa'] = 'CGPA is required';
    }

    if (Object.keys(localErrors).length > 0) {
      setClientErrors(localErrors);
      setFormError('Please fill in the highlighted required fields.');
      return;
    }

    const skillsList = skillsText
      .split(',')
      .map((s) => s.trim())
      .filter(Boolean);

    const payload = buildProfilePayload(
      {
        ...form,
        academicDetails: academic,
      },
      skillsList,
      preservedCerts
    );
    if (!isEdit) {
      payload.userId = Number.parseInt(userId.trim(), 10);
    }

    await onSubmit?.(payload, initialStudent?.id);
  };

  return (
    <div
      className="fixed inset-0 z-40 flex items-center justify-center bg-slate-900/50 p-4 backdrop-blur-[1px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby="admin-student-form-title"
      onClick={() => {
        if (!submitting) onClose?.();
      }}
    >
      <div
        className="flex max-h-[92vh] w-full max-w-5xl flex-col overflow-hidden rounded-xl border border-slate-200 bg-slate-50 shadow-xl"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 border-b border-slate-200 bg-white px-6 py-4">
          <div className="flex items-center gap-2.5">
            <GraduationCap className="h-5 w-5 text-blue-700" />
            <div>
              <h2 id="admin-student-form-title" className="text-base font-bold text-slate-900">
                {isEdit ? 'Edit Student Record' : 'Create Student Record'}
              </h2>
              <p className="text-xs text-slate-500">
                {isEdit && initialStudent
                  ? `${initialStudent.fullName} (${initialStudent.email})`
                  : 'Link an existing registered STUDENT user ID to a student profile and academic record.'}
              </p>
            </div>
          </div>
          <button
            type="button"
            disabled={submitting}
            onClick={onClose}
            aria-label="Close student form"
            className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-600"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        <form onSubmit={handleSubmit} className="flex-1 space-y-5 overflow-y-auto p-6" noValidate>
          {loadingInitial ? (
            <div className="animate-pulse space-y-4">
              <div className="h-44 rounded-xl bg-white" />
              <div className="h-44 rounded-xl bg-white" />
            </div>
          ) : (
            <>
              {(apiError || formError) && (
                <div className="flex items-start gap-2 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-xs text-red-800">
                  <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
                  <span>{apiError || formError}</span>
                </div>
              )}

              {!isEdit && (
                <section className="space-y-4 rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
                  <div className="flex flex-wrap items-center justify-between gap-2">
                    <div>
                      <h3 className="text-sm font-semibold text-slate-900">
                        Select Registered Student Account <span className="text-red-500">*</span>
                      </h3>
                      <p className="text-xs text-slate-500">
                        Search registered STUDENT accounts without an existing profile, or enter a user ID manually.
                      </p>
                    </div>
                    {isBranchAdmin && (
                      <span className="inline-flex items-center gap-1 rounded-full border border-indigo-200 bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-800">
                        <Lock className="h-3 w-3" />
                        Branch Locked: {academicLocks.lockedBranch || 'Assigned'}
                      </span>
                    )}
                  </div>

                  <div className="grid grid-cols-1 gap-3 sm:grid-cols-3">
                    <div className={isBranchAdmin ? 'sm:col-span-3' : 'sm:col-span-2'}>
                      <div className="relative">
                        <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
                        <input
                          type="text"
                          aria-label="Search unprofiled student accounts"
                          placeholder="Search by student name or email..."
                          value={unprofiledSearch}
                          onChange={(e) => setUnprofiledSearch(e.target.value)}
                          className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                        />
                      </div>
                    </div>

                    {!isBranchAdmin && (
                      <div>
                        <select
                          aria-label="Filter unprofiled students by branch"
                          value={unprofiledBranchFilter}
                          onChange={(e) => setUnprofiledBranchFilter(e.target.value)}
                          className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                        >
                          <option value="">All Branches</option>
                          {FOUNDATION_BRANCH_OPTIONS.map((opt) => (
                            <option key={opt.value} value={opt.value}>
                              {opt.value}
                            </option>
                          ))}
                        </select>
                      </div>
                    )}
                  </div>

                  {unprofiledLoading ? (
                    <div className="animate-pulse space-y-2">
                      <div className="h-10 rounded-lg bg-slate-100" />
                      <div className="h-10 rounded-lg bg-slate-100" />
                    </div>
                  ) : unprofiledError ? (
                    <div className="flex items-center justify-between gap-2 rounded-lg border border-red-200 bg-red-50 px-3 py-2.5 text-xs text-red-800">
                      <span>{unprofiledError}</span>
                      <button
                        type="button"
                        onClick={fetchUnprofiledUsers}
                        className="inline-flex items-center gap-1 rounded bg-red-700 px-2.5 py-1 font-semibold text-white hover:bg-red-800"
                      >
                        <RefreshCw className="h-3 w-3" />
                        Retry
                      </button>
                    </div>
                  ) : unprofiledUsers.length === 0 ? (
                    <p className="rounded-lg border border-dashed border-slate-200 bg-slate-50 px-3 py-3 text-xs text-slate-500">
                      No unprofiled STUDENT accounts found for the current filter.
                    </p>
                  ) : (
                    <div className="max-h-48 divide-y divide-slate-100 overflow-y-auto rounded-lg border border-slate-200">
                      {unprofiledUsers.map((candidate) => {
                        const isSelected = String(candidate.userId) === String(userId).trim();
                        return (
                          <button
                            key={candidate.userId}
                            type="button"
                            onClick={() => handleSelectUnprofiledUser(candidate)}
                            className={`flex w-full items-center justify-between gap-3 px-3 py-2.5 text-left text-xs transition ${
                              isSelected
                                ? 'bg-blue-50 text-blue-900'
                                : 'bg-white text-slate-700 hover:bg-slate-50'
                            }`}
                          >
                            <div className="min-w-0">
                              <p className="truncate font-semibold text-slate-900">
                                {candidate.fullName}
                              </p>
                              <p className="truncate text-[11px] text-slate-500">
                                {candidate.email}
                              </p>
                            </div>
                            <div className="flex shrink-0 items-center gap-2">
                              {candidate.branch && (
                                <span className="rounded bg-slate-100 px-2 py-0.5 font-semibold text-slate-700">
                                  {candidate.branch}
                                </span>
                              )}
                              <span className="font-mono text-[11px] text-slate-500">
                                #{candidate.userId}
                              </span>
                            </div>
                          </button>
                        );
                      })}
                    </div>
                  )}

                  {selectedUnprofiledUser && (
                    <div className="flex items-center gap-2 rounded-lg border border-emerald-200 bg-emerald-50 px-3 py-2 text-xs text-emerald-900">
                      <UserCheck className="h-4 w-4 shrink-0 text-emerald-700" />
                      <span>
                        Selected: <strong>{selectedUnprofiledUser.fullName}</strong> (
                        {selectedUnprofiledUser.email}) · User ID #{selectedUnprofiledUser.userId}
                      </span>
                    </div>
                  )}

                  <div className="border-t border-slate-100 pt-3">
                    <label className="block text-xs font-medium text-slate-700">
                      Registered Student User ID (auto-filled or manual) <span className="text-red-500">*</span>
                    </label>
                    <input
                      type="number"
                      min={1}
                      placeholder="Enter existing STUDENT account user ID (e.g. 2)"
                      value={userId}
                      onChange={(e) => {
                        const nextVal = e.target.value;
                        setUserId(nextVal);
                        if (
                          selectedUnprofiledUser &&
                          String(selectedUnprofiledUser.userId) !== String(nextVal).trim()
                        ) {
                          setSelectedUnprofiledUser(null);
                        }
                        setClientErrors((prev) => {
                          if (!prev.userId) return prev;
                          const next = { ...prev };
                          delete next.userId;
                          return next;
                        });
                      }}
                      className="mt-1 w-full max-w-sm rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                    />
                    {mergedErrors.userId && (
                      <p className="mt-1 text-xs text-red-600">{mergedErrors.userId}</p>
                    )}
                  </div>
                </section>
              )}

              <AcademicDetailsSection
                data={form.academicDetails}
                onChange={handleSectionChange('academicDetails')}
                fieldErrors={mergedErrors}
                isVerified={false}
                lockedInstitutionName={academicLocks.lockedInstitutionName}
                lockedBranch={academicLocks.lockedBranch}
                institutionLockNote={
                  academicLocks.isLocked
                    ? 'Branch Admin scope is restricted to JECRC Foundation.'
                    : ''
                }
                branchLockNote={
                  academicLocks.isLocked
                    ? `Locked to your assigned department branch (${academicLocks.lockedBranch}); backend enforces authoritative User branch.`
                    : ''
                }
              />

              <PersonalContactSection
                data={form.personalInfo}
                onChange={handleSectionChange('personalInfo')}
                fieldErrors={mergedErrors}
              />

              <EducationDetailsSection
                data={form.educationDetails}
                onChange={handleSectionChange('educationDetails')}
                fieldErrors={mergedErrors}
              />

              <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
                <label className="block text-sm font-medium text-slate-700">
                  Skills (Comma-separated)
                </label>
                <input
                  type="text"
                  placeholder="Java, Spring Boot, React, SQL"
                  value={skillsText}
                  onChange={(e) => setSkillsText(e.target.value)}
                  className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </section>
            </>
          )}

          <div className="flex items-center justify-end gap-2.5 border-t border-slate-200 bg-white px-6 py-4 -mx-6 -mb-6">
            <button
              type="button"
              disabled={submitting}
              onClick={onClose}
              className="rounded-lg border border-slate-300 bg-white px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              Cancel
            </button>
            <button
              type="submit"
              disabled={submitting || loadingInitial}
              className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
            >
              {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
              {isEdit ? 'Save Student Changes' : 'Create Student Record'}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
