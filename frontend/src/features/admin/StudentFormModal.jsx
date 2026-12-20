import { useEffect, useState } from 'react';
import { GraduationCap, AlertTriangle, Loader2, X } from 'lucide-react';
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
  resolveStudentAcademicLocks,
  validateAdminUserId,
} from './adminUtils';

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
    setClientErrors({});
    setFormError('');
  }, [open, isEdit, initialStudent, academicLocks.isLocked, academicLocks.lockedInstitutionName, academicLocks.lockedBranch]);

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

  const handleSubmit = async (e) => {
    e.preventDefault();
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
                <section className="rounded-xl border border-slate-200 bg-white p-5 shadow-sm">
                  <label className="block text-sm font-medium text-slate-700">
                    Registered Student User ID <span className="text-red-500">*</span>
                  </label>
                  <input
                    type="number"
                    min={1}
                    placeholder="Enter existing STUDENT account user ID (e.g. 2)"
                    value={userId}
                    onChange={(e) => {
                      setUserId(e.target.value);
                      setClientErrors((prev) => {
                        if (!prev.userId) return prev;
                        const next = { ...prev };
                        delete next.userId;
                        return next;
                      });
                    }}
                    className="mt-1 w-full max-w-sm rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                  />
                  <p className="mt-1 text-xs text-slate-500">
                    The backend links student records to an existing registered user account with STUDENT role.
                  </p>
                  {mergedErrors.userId && (
                    <p className="mt-1 text-xs text-red-600">{mergedErrors.userId}</p>
                  )}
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
