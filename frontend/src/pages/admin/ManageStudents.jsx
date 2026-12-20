import { useCallback, useEffect, useState } from 'react';
import {
  Users,
  Plus,
  Search,
  Filter,
  RotateCcw,
  ChevronLeft,
  ChevronRight,
  Eye,
  Edit3,
  Trash2,
  AlertTriangle,
  CheckCircle2,
  Lock,
} from 'lucide-react';
import { useAuth } from '../../hooks/useAuth';
import { studentService } from '../../services/studentService';
import { resumeService } from '../../services/resumeService';
import { parseApiError, parseBlobApiError } from '../../utils/apiError';
import { extractDownloadFilename, triggerBlobDownload } from '../../features/resume/resumeUtils';
import { canDeleteStudentsRole } from '../../utils/roleRoutes';
import { StatusBadge } from '../../components/common/StatusBadge';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  PLACEMENT_STATUS_OPTIONS,
  VERIFICATION_STATUS_OPTIONS,
  buildStudentListParams,
} from '../../features/admin/adminUtils';
import {
  FOUNDATION_BRANCH_OPTIONS,
  getBranchLabel,
} from '../../features/admin/branchAdminUtils';
import { StudentFormModal } from '../../features/admin/StudentFormModal';
import { StudentDetailsModal } from '../../features/admin/StudentDetailsModal';

const PAGE_SIZE = 10;

const INITIAL_FILTERS = {
  search: '',
  branch: '',
  graduationYear: '',
  minCgpa: '',
  maxBacklogs: '',
  verificationStatus: '',
  placementStatus: '',
};

export default function ManageStudents() {
  const { role, isBranchAdmin, branch } = useAuth();
  const canDeleteStudents = canDeleteStudentsRole(role);

  const [filters, setFilters] = useState(INITIAL_FILTERS);
  const [appliedFilters, setAppliedFilters] = useState(INITIAL_FILTERS);
  const [page, setPage] = useState(0);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [pagedStudents, setPagedStudents] = useState({
    content: [],
    page: 0,
    size: PAGE_SIZE,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });

  // Details & Moderation modal
  const [detailOpen, setDetailOpen] = useState(false);
  const [selectedStudentId, setSelectedStudentId] = useState(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [detailError, setDetailError] = useState('');
  const [detailData, setDetailData] = useState(null);
  const [resumeLoading, setResumeLoading] = useState(false);
  const [resumeError, setResumeError] = useState('');
  const [activeResume, setActiveResume] = useState(null);
  const [resumeVersions, setResumeVersions] = useState([]);
  const [downloadingResumeKey, setDownloadingResumeKey] = useState('');
  const [busyAction, setBusyAction] = useState('');
  const [moderationError, setModerationError] = useState('');

  // Create / Edit modal
  const [formOpen, setFormOpen] = useState(false);
  const [formMode, setFormMode] = useState('create');
  const [editingStudent, setEditingStudent] = useState(null);
  const [loadingEdit, setLoadingEdit] = useState(false);
  const [submittingForm, setSubmittingForm] = useState(false);
  const [formApiError, setFormApiError] = useState('');
  const [formFieldErrors, setFormFieldErrors] = useState({});

  // Delete confirmation
  const [deleteTarget, setDeleteTarget] = useState(null);

  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');

  const loadStudents = useCallback(async () => {
    setLoading(true);
    setError('');

    const params = buildStudentListParams({
      page,
      size: PAGE_SIZE,
      sort: 'updatedAt,desc',
      filters: appliedFilters,
      isBranchAdmin,
    });

    try {
      const response = await studentService.listStudents(params);
      setPagedStudents(
        response || {
          content: [],
          page: 0,
          size: PAGE_SIZE,
          totalElements: 0,
          totalPages: 0,
          last: true,
        }
      );
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load student records');
      setError(parsed.message);
      setPagedStudents((prev) => ({ ...prev, content: [] }));
    } finally {
      setLoading(false);
    }
  }, [appliedFilters, isBranchAdmin, page]);

  useEffect(() => {
    loadStudents();
  }, [loadStudents]);

  const fetchStudentResume = useCallback(async (studentId) => {
    setResumeLoading(true);
    setResumeError('');
    try {
      const [currentResult, historyResult] = await Promise.allSettled([
        resumeService.getStudentCurrentResumeByAdmin(studentId),
        resumeService.getStudentResumeVersionsByAdmin(studentId),
      ]);

      let nextActive = null;
      let nextVersions = [];
      let firstError = null;

      if (currentResult.status === 'fulfilled') {
        nextActive = currentResult.value || null;
      } else if (currentResult.reason?.response?.status !== 404) {
        firstError = currentResult.reason;
      }

      if (historyResult.status === 'fulfilled') {
        nextVersions = historyResult.value?.versions || [];
      } else if (historyResult.reason?.response?.status !== 404) {
        firstError = firstError || historyResult.reason;
      }

      if (firstError) {
        const parsed = parseApiError(firstError, 'Unable to load student resume information');
        setResumeError(parsed.message);
        setActiveResume(null);
        setResumeVersions([]);
      } else {
        setActiveResume(nextActive);
        setResumeVersions(nextVersions);
      }
    } finally {
      setResumeLoading(false);
    }
  }, []);

  const fetchStudentDetails = useCallback(async (studentId) => {
    setDetailLoading(true);
    setDetailError('');
    try {
      const profile = await studentService.getStudentById(studentId);
      setDetailData(profile);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load student record');
      setDetailError(parsed.message);
      setDetailData(null);
    } finally {
      setDetailLoading(false);
    }
  }, []);

  const handleOpenDetails = (studentId) => {
    setSelectedStudentId(studentId);
    setModerationError('');
    setActiveResume(null);
    setResumeVersions([]);
    setResumeError('');
    setDetailOpen(true);
    fetchStudentDetails(studentId);
    fetchStudentResume(studentId);
  };

  const handleDownloadActiveResume = async (studentId, resumeMeta) => {
    setDownloadingResumeKey('current');
    setResumeError('');
    try {
      const response = await resumeService.downloadStudentResumeByAdmin(studentId);
      const filename = extractDownloadFilename(
        response.headers,
        resumeMeta?.originalFilename || `student-${studentId}-resume.pdf`
      );
      triggerBlobDownload(response.data, filename);
    } catch (err) {
      const parsed = await parseBlobApiError(err, 'Unable to download student active resume');
      setResumeError(parsed.message);
    } finally {
      setDownloadingResumeKey('');
    }
  };

  const handleDownloadResumeVersion = async (studentId, version) => {
    if (!version?.id) return;
    setDownloadingResumeKey(`version-${version.id}`);
    setResumeError('');
    try {
      const response = await resumeService.downloadStudentResumeVersionByAdmin(
        studentId,
        version.id
      );
      const filename = extractDownloadFilename(
        response.headers,
        version.originalFilename || `student-${studentId}-v${version.versionNumber || version.id}.pdf`
      );
      triggerBlobDownload(response.data, filename);
    } catch (err) {
      const parsed = await parseBlobApiError(err, 'Unable to download resume version');
      setResumeError(parsed.message);
    } finally {
      setDownloadingResumeKey('');
    }
  };

  const handleOpenCreateModal = () => {
    setFormMode('create');
    setEditingStudent(null);
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);
  };

  const handleOpenEditModal = async (studentOrId) => {
    setFormMode('edit');
    setFormApiError('');
    setFormFieldErrors({});
    setFormOpen(true);

    if (typeof studentOrId === 'object' && studentOrId.academicDetails) {
      setEditingStudent(studentOrId);
      setLoadingEdit(false);
      return;
    }

    const id = typeof studentOrId === 'object' ? studentOrId.id : studentOrId;
    setEditingStudent(null);
    setLoadingEdit(true);
    try {
      const full = await studentService.getStudentById(id);
      setEditingStudent(full);
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to load student details for editing');
      setFormApiError(parsed.message);
    } finally {
      setLoadingEdit(false);
    }
  };

  const handleSubmitForm = async (payload, studentId) => {
    setSubmittingForm(true);
    setFormApiError('');
    setFormFieldErrors({});
    setActionSuccess('');
    setActionError('');

    try {
      const saved =
        formMode === 'edit'
          ? await studentService.updateStudentByAdmin(studentId, payload)
          : await studentService.createStudentByAdmin(payload);

      setFormOpen(false);
      setEditingStudent(null);
      if (detailOpen && selectedStudentId === saved.id) {
        setDetailData(saved);
      }
      setActionSuccess(
        formMode === 'edit'
          ? `Student record for ${saved.fullName} updated.`
          : `Student record created for ${saved.fullName}.`
      );
      await loadStudents();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to save student record');
      setFormApiError(parsed.message);
      setFormFieldErrors(parsed.validationErrors || {});
    } finally {
      setSubmittingForm(false);
    }
  };

  const handleUpdateVerification = async (studentId, payload) => {
    setBusyAction('verification');
    setModerationError('');
    setActionSuccess('');

    try {
      const updated = await studentService.updateStudentVerificationStatus(
        studentId,
        payload
      );
      setDetailData(updated);
      setActionSuccess(
        `${updated.fullName}'s verification status set to ${updated.verificationStatus}.`
      );
      await loadStudents();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update verification status');
      setModerationError(parsed.message);
    } finally {
      setBusyAction('');
    }
  };

  const handleUpdatePlacementStatus = async (studentId, payload) => {
    setBusyAction('placement');
    setModerationError('');
    setActionSuccess('');

    try {
      const updated = await studentService.updateStudentPlacementStatus(
        studentId,
        payload
      );
      setDetailData(updated);
      setActionSuccess(
        `${updated.fullName}'s placement status updated to ${updated.placementStatus}.`
      );
      await loadStudents();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to update placement status');
      setModerationError(parsed.message);
    } finally {
      setBusyAction('');
    }
  };

  const handleConfirmDelete = async () => {
    if (!deleteTarget) return;
    setBusyAction('delete');
    setActionError('');
    setActionSuccess('');

    try {
      await studentService.deleteStudentByAdmin(deleteTarget.id);
      setActionSuccess(
        `Student profile for ${deleteTarget.fullName} (${deleteTarget.enrollmentNumber || 'ID ' + deleteTarget.id}) deleted.`
      );
      if (detailOpen && selectedStudentId === deleteTarget.id) {
        setDetailOpen(false);
        setSelectedStudentId(null);
        setDetailData(null);
      }
      setDeleteTarget(null);
      await loadStudents();
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to delete student record');
      setActionError(parsed.message);
      setDeleteTarget(null);
    } finally {
      setBusyAction('');
    }
  };

  const handleApplyFilters = (e) => {
    e.preventDefault();
    setPage(0);
    setAppliedFilters({ ...filters });
  };

  const handleResetFilters = () => {
    setFilters(INITIAL_FILTERS);
    setAppliedFilters(INITIAL_FILTERS);
    setPage(0);
  };

  const students = pagedStudents.content || [];

  return (
    <div className="mx-auto max-w-7xl space-y-6">
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <Users className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                Manage Students
              </h1>
              {!loading && (
                <span className="rounded-full bg-blue-50 px-2.5 py-0.5 text-xs font-semibold text-blue-700">
                  {pagedStudents.totalElements || 0} records
                </span>
              )}
              {isBranchAdmin && (
                <span className="inline-flex items-center gap-1 rounded-full border border-indigo-200 bg-indigo-50 px-2.5 py-0.5 text-xs font-semibold text-indigo-800">
                  <Lock className="h-3 w-3" />
                  Branch Scope: {getBranchLabel(branch)}
                </span>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              {isBranchAdmin
                ? `Search, verify, and manage JECRC Foundation students assigned strictly to your ${branch || 'department'} branch.`
                : 'Search student profiles, verify academic records, adjust placement status, or create/update student records.'}
            </p>
          </div>

          <button
            type="button"
            onClick={handleOpenCreateModal}
            className="inline-flex w-fit items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
          >
            <Plus className="h-4 w-4" />
            Create Student Record
          </button>
        </div>

        <form onSubmit={handleApplyFilters} className="mt-5 border-t border-slate-100 pt-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-7">
            <div className="lg:col-span-2">
              <label className="block text-xs font-medium text-slate-600">Search</label>
              <div className="relative mt-1">
                <Search className="pointer-events-none absolute top-2.5 left-3 h-4 w-4 text-slate-400" />
                <input
                  type="text"
                  placeholder="Name, email, roll no..."
                  value={filters.search}
                  onChange={(e) => setFilters((prev) => ({ ...prev, search: e.target.value }))}
                  className="w-full rounded-lg border border-slate-300 py-2 pr-3 pl-9 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                />
              </div>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Branch</label>
              {isBranchAdmin ? (
                <input
                  type="text"
                  disabled
                  readOnly
                  aria-label="Assigned Branch Scope"
                  value={getBranchLabel(branch)}
                  className="mt-1 w-full cursor-not-allowed rounded-lg border border-slate-200 bg-slate-100 px-3 py-2 text-sm font-medium text-slate-700"
                />
              ) : (
                <select
                  aria-label="Filter by Branch"
                  value={filters.branch}
                  onChange={(e) => setFilters((prev) => ({ ...prev, branch: e.target.value }))}
                  className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
                >
                  <option value="">All Branches</option>
                  {FOUNDATION_BRANCH_OPTIONS.map((opt) => (
                    <option key={opt.value} value={opt.value}>
                      {opt.value}
                    </option>
                  ))}
                </select>
              )}
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Batch Year</label>
              <input
                type="number"
                min={2000}
                max={2100}
                placeholder="e.g. 2027"
                value={filters.graduationYear}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, graduationYear: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Min CGPA</label>
              <input
                type="number"
                step="0.1"
                min="0"
                max="10"
                placeholder="e.g. 7.0"
                value={filters.minCgpa}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, minCgpa: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Verification</label>
              <select
                value={filters.verificationStatus}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, verificationStatus: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {VERIFICATION_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>

            <div>
              <label className="block text-xs font-medium text-slate-600">Placement</label>
              <select
                value={filters.placementStatus}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, placementStatus: e.target.value }))
                }
                className="mt-1 w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
              >
                {PLACEMENT_STATUS_OPTIONS.map((opt) => (
                  <option key={opt.value || 'ALL'} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </div>
          </div>

          <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
            <div className="flex items-center gap-2">
              <label className="text-xs font-medium text-slate-600">Max Backlogs:</label>
              <input
                type="number"
                min={0}
                max={50}
                placeholder="Any"
                value={filters.maxBacklogs}
                onChange={(e) =>
                  setFilters((prev) => ({ ...prev, maxBacklogs: e.target.value }))
                }
                className="w-24 rounded-lg border border-slate-300 px-2.5 py-1.5 text-xs text-slate-900 focus:border-blue-600 focus:outline-none"
              />
            </div>

            <div className="flex gap-2">
              <button
                type="button"
                onClick={handleResetFilters}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
              >
                <RotateCcw className="h-3.5 w-3.5" />
                Reset
              </button>
              <button
                type="submit"
                className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
              >
                <Filter className="h-3.5 w-3.5" />
                Apply Filters
              </button>
            </div>
          </div>
        </form>
      </header>

      {actionSuccess && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-800">
          <div className="flex items-start gap-2">
            <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
            <span>{actionSuccess}</span>
          </div>
          <button
            type="button"
            onClick={() => setActionSuccess('')}
            className="text-xs font-semibold text-emerald-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {actionError && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{actionError}</span>
          </div>
          <button
            type="button"
            onClick={() => setActionError('')}
            className="text-xs font-semibold text-red-700 hover:underline"
          >
            Dismiss
          </button>
        </div>
      )}

      {error && (
        <div className="flex items-start justify-between gap-3 rounded-xl border border-red-200 bg-red-50 p-4 text-sm text-red-800">
          <div className="flex items-start gap-2">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{error}</span>
          </div>
          <button
            type="button"
            onClick={loadStudents}
            className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
          >
            Retry
          </button>
        </div>
      )}

      {loading ? (
        <div className="space-y-3">
          {[1, 2, 3, 4].map((i) => (
            <div key={i} className="h-16 animate-pulse rounded-xl border border-slate-200 bg-white" />
          ))}
        </div>
      ) : students.length === 0 ? (
        <div className="rounded-xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
          <Users className="mx-auto h-9 w-9 text-slate-400" />
          <h2 className="mt-3 text-base font-semibold text-slate-900">
            No Student Records Found
          </h2>
          <p className="mt-1 text-sm text-slate-600">
            No student profiles matched the active filters.
          </p>
        </div>
      ) : (
        <>
          <div className="overflow-hidden rounded-xl border border-slate-200 bg-white shadow-sm">
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold uppercase tracking-wide text-slate-600">
                  <tr>
                    <th className="px-4 py-3">Student</th>
                    <th className="px-4 py-3">Enrollment & Batch</th>
                    <th className="px-4 py-3">CGPA / Backlogs</th>
                    <th className="px-4 py-3">Verification</th>
                    <th className="px-4 py-3">Placement</th>
                    <th className="px-4 py-3">Completion</th>
                    <th className="px-4 py-3 text-right">Actions</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100">
                  {students.map((st) => (
                    <tr key={st.id} className="hover:bg-slate-50/70">
                      <td className="px-4 py-3">
                        <p className="font-semibold text-slate-900">{st.fullName}</p>
                        <p className="text-xs text-slate-500">{st.email}</p>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-700">
                        <p className="font-medium text-slate-900">{st.enrollmentNumber}</p>
                        <p className="text-slate-500">
                          {st.branch} ({st.graduationYear})
                        </p>
                      </td>
                      <td className="px-4 py-3 text-xs text-slate-700">
                        <span className="font-semibold text-slate-900">
                          {st.cgpa ?? 'N/A'}
                        </span>{' '}
                        CGPA · {st.activeBacklogs ?? 0} backlogs
                      </td>
                      <td className="px-4 py-3">
                        <StatusBadge status={st.verificationStatus} />
                      </td>
                      <td className="px-4 py-3">
                        <StatusBadge status={st.placementStatus} />
                      </td>
                      <td className="px-4 py-3 text-xs font-medium text-slate-700">
                        {st.profileCompletionPercentage ?? 0}%
                      </td>
                      <td className="px-4 py-3">
                        <div className="flex items-center justify-end gap-1.5">
                          <button
                            type="button"
                            onClick={() => handleOpenDetails(st.id)}
                            title="View & Moderate"
                            className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-2.5 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50"
                          >
                            <Eye className="h-3.5 w-3.5" />
                            Manage
                          </button>
                          <button
                            type="button"
                            onClick={() => handleOpenEditModal(st.id)}
                            title="Edit Student"
                            className="rounded-lg border border-slate-300 bg-white p-1.5 text-slate-700 hover:bg-slate-50"
                          >
                            <Edit3 className="h-3.5 w-3.5" />
                          </button>
                          {canDeleteStudents && (
                            <button
                              type="button"
                              onClick={() => setDeleteTarget(st)}
                              title="Delete Student"
                              className="rounded-lg border border-red-200 bg-white p-1.5 text-red-700 hover:bg-red-50"
                            >
                              <Trash2 className="h-3.5 w-3.5" />
                            </button>
                          )}
                        </div>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          </div>

          {pagedStudents.totalPages > 1 && (
            <div className="flex items-center justify-between rounded-xl border border-slate-200 bg-white px-5 py-3.5 text-sm shadow-sm">
              <span className="text-xs text-slate-600">
                Page <strong className="text-slate-900">{pagedStudents.page + 1}</strong> of{' '}
                <strong className="text-slate-900">{pagedStudents.totalPages}</strong> (
                {pagedStudents.totalElements} students)
              </span>
              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={page === 0}
                  onClick={() => setPage((p) => Math.max(0, p - 1))}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  <ChevronLeft className="h-3.5 w-3.5" />
                  Previous
                </button>
                <button
                  type="button"
                  disabled={pagedStudents.last}
                  onClick={() => setPage((p) => p + 1)}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 px-3 py-1.5 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  Next
                  <ChevronRight className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>
          )}
        </>
      )}

      <StudentDetailsModal
        open={detailOpen}
        loading={detailLoading}
        error={detailError}
        student={detailData}
        canDelete={canDeleteStudents}
        busyAction={busyAction}
        moderationError={moderationError}
        resumeLoading={resumeLoading}
        resumeError={resumeError}
        activeResume={activeResume}
        resumeVersions={resumeVersions}
        downloadingResumeKey={downloadingResumeKey}
        onClose={() => {
          setDetailOpen(false);
          setSelectedStudentId(null);
          setDetailData(null);
          setActiveResume(null);
          setResumeVersions([]);
          setResumeError('');
          setModerationError('');
        }}
        onRetry={() => selectedStudentId && fetchStudentDetails(selectedStudentId)}
        onRetryResume={() => selectedStudentId && fetchStudentResume(selectedStudentId)}
        onDownloadActiveResume={handleDownloadActiveResume}
        onDownloadResumeVersion={handleDownloadResumeVersion}
        onEditStudent={(st) => handleOpenEditModal(st)}
        onUpdateVerification={handleUpdateVerification}
        onUpdatePlacementStatus={handleUpdatePlacementStatus}
        onRequestDelete={(st) => {
          if (canDeleteStudents) setDeleteTarget(st);
        }}
      />

      <StudentFormModal
        open={formOpen}
        mode={formMode}
        initialStudent={editingStudent}
        isBranchAdmin={isBranchAdmin}
        assignedBranch={branch || ''}
        loadingInitial={loadingEdit}
        submitting={submittingForm}
        apiError={formApiError}
        apiFieldErrors={formFieldErrors}
        onClose={() => {
          setFormOpen(false);
          setEditingStudent(null);
        }}
        onSubmit={handleSubmitForm}
      />

      {canDeleteStudents && (
        <ConfirmDialog
          open={Boolean(deleteTarget)}
          title="Delete Student Profile"
          description={
            deleteTarget
              ? `Permanently delete the student profile for ${deleteTarget.fullName} (${
                  deleteTarget.enrollmentNumber || deleteTarget.email
                })? This action cannot be undone.`
              : ''
          }
          confirmLabel="Yes, Delete Student"
          variant="danger"
          confirmLoading={busyAction === 'delete'}
          onConfirm={handleConfirmDelete}
          onCancel={() => {
            if (busyAction !== 'delete') setDeleteTarget(null);
          }}
        />
      )}
    </div>
  );
}
