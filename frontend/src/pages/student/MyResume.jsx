import { useCallback, useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  FileText,
  Upload,
  Download,
  Trash2,
  History,
  CheckCircle2,
  AlertTriangle,
  RefreshCw,
  FileUp,
  Loader2,
  X,
  ArrowRight,
  ShieldCheck,
} from 'lucide-react';
import { resumeService } from '../../services/resumeService';
import { parseApiError, parseBlobApiError } from '../../utils/apiError';
import { formatDateTime } from '../../features/placement/driveFormatters';
import { ConfirmDialog } from '../../components/common/ConfirmDialog';
import {
  MAX_RESUME_SIZE_LABEL,
  extractDownloadFilename,
  formatFileSize,
  triggerBlobDownload,
  validatePdfFile,
} from '../../features/resume/resumeUtils';

export default function MyResume() {
  const fileInputRef = useRef(null);
  const uploadSectionRef = useRef(null);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [profileMissing, setProfileMissing] = useState(false);

  const [activeResume, setActiveResume] = useState(null);
  const [history, setHistory] = useState({
    studentId: null,
    activeVersionNumber: null,
    totalVersions: 0,
    versions: [],
  });

  // Upload / Replace state
  const [selectedFile, setSelectedFile] = useState(null);
  const [dragActive, setDragActive] = useState(false);
  const [fileValidationError, setFileValidationError] = useState('');
  const [uploading, setUploading] = useState(false);
  const [uploadProgress, setUploadProgress] = useState(0);

  // Action feedback & busy state
  const [actionSuccess, setActionSuccess] = useState('');
  const [actionError, setActionError] = useState('');
  const [downloadingKey, setDownloadingKey] = useState('');
  const [deleteDialogOpen, setDeleteDialogOpen] = useState(false);
  const [deleting, setDeleting] = useState(false);

  const loadResumeData = useCallback(async ({ silent = false } = {}) => {
    if (!silent) {
      setLoading(true);
    }
    setError('');
    setProfileMissing(false);

    const [currentRes, historyRes] = await Promise.allSettled([
      resumeService.getCurrentResume(),
      resumeService.getVersionHistory(),
    ]);

    if (historyRes.status === 'rejected') {
      const parsedHistErr = parseApiError(
        historyRes.reason,
        'Unable to load resume information'
      );
      if (parsedHistErr.status === 404) {
        setProfileMissing(true);
      } else {
        setError(parsedHistErr.message);
      }
      setActiveResume(null);
      setHistory({
        studentId: null,
        activeVersionNumber: null,
        totalVersions: 0,
        versions: [],
      });
      if (!silent) setLoading(false);
      return;
    }

    setHistory(
      historyRes.value || {
        studentId: null,
        activeVersionNumber: null,
        totalVersions: 0,
        versions: [],
      }
    );

    if (currentRes.status === 'fulfilled') {
      setActiveResume(currentRes.value);
    } else if (currentRes.reason?.response?.status === 404) {
      setActiveResume(null);
    } else {
      const parsedCurErr = parseApiError(
        currentRes.reason,
        'Unable to load active resume details'
      );
      setError(parsedCurErr.message);
      setActiveResume(null);
    }

    if (!silent) {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadResumeData();
  }, [loadResumeData]);

  const handleFileCandidate = async (file) => {
    setActionError('');
    setActionSuccess('');
    setFileValidationError('');

    if (!file) {
      setSelectedFile(null);
      return;
    }

    const validation = await validatePdfFile(file);
    if (!validation.valid) {
      setSelectedFile(null);
      setFileValidationError(validation.error);
      return;
    }

    setSelectedFile(file);
  };

  const handleFileInputChange = async (event) => {
    const file = event.target.files?.[0] || null;
    event.target.value = '';
    await handleFileCandidate(file);
  };

  const handleDrop = async (event) => {
    event.preventDefault();
    event.stopPropagation();
    setDragActive(false);
    if (uploading) return;
    const droppedFile = event.dataTransfer.files?.[0] || null;
    await handleFileCandidate(droppedFile);
  };

  const handleUploadOrReplace = async () => {
    if (!selectedFile || uploading) return;

    setUploading(true);
    setUploadProgress(0);
    setActionError('');
    setActionSuccess('');
    setFileValidationError('');

    const isReplacing = Boolean(activeResume);
    const config = {
      onUploadProgress: (progressEvent) => {
        if (progressEvent.total && progressEvent.total > 0) {
          const percent = Math.min(
            100,
            Math.round((progressEvent.loaded * 100) / progressEvent.total)
          );
          setUploadProgress(percent);
        }
      },
    };

    try {
      const saved = isReplacing
        ? await resumeService.replaceResume(selectedFile, config)
        : await resumeService.uploadResume(selectedFile, config);

      setSelectedFile(null);
      setUploadProgress(0);
      setActionSuccess(
        isReplacing
          ? `Resume replaced successfully. "${saved.originalFilename}" is now active (v${saved.versionNumber}).`
          : `Resume "${saved.originalFilename}" uploaded successfully (v${saved.versionNumber}).`
      );
      await loadResumeData({ silent: true });
    } catch (err) {
      const parsed = parseApiError(
        err,
        isReplacing ? 'Failed to replace resume' : 'Failed to upload resume'
      );
      setActionError(parsed.message);
      await loadResumeData({ silent: true });
    } finally {
      setUploading(false);
      setUploadProgress(0);
    }
  };

  const handleDownloadCurrent = async () => {
    if (!activeResume || downloadingKey) return;
    setDownloadingKey('active');
    setActionError('');

    try {
      const response = await resumeService.downloadCurrentResume();
      const filename = extractDownloadFilename(
        response.headers,
        activeResume.originalFilename || 'resume.pdf'
      );
      triggerBlobDownload(response.data, filename);
    } catch (err) {
      const parsed = await parseBlobApiError(err, 'Unable to download active resume');
      setActionError(parsed.message);
    } finally {
      setDownloadingKey('');
    }
  };

  const handleDownloadVersion = async (version) => {
    if (!version || downloadingKey) return;
    const key = `version-${version.id}`;
    setDownloadingKey(key);
    setActionError('');

    try {
      const response = await resumeService.downloadVersion(version.id);
      const filename = extractDownloadFilename(
        response.headers,
        version.originalFilename || `resume-v${version.versionNumber}.pdf`
      );
      triggerBlobDownload(response.data, filename);
    } catch (err) {
      const parsed = await parseBlobApiError(
        err,
        `Unable to download resume version v${version.versionNumber}`
      );
      setActionError(parsed.message);
    } finally {
      setDownloadingKey('');
    }
  };

  const handleConfirmDelete = async () => {
    if (!activeResume || deleting) return;
    setDeleting(true);
    setActionError('');
    setActionSuccess('');

    try {
      await resumeService.deleteCurrentResume();
      setDeleteDialogOpen(false);
      setActionSuccess(
        `Active resume "${activeResume.originalFilename}" (v${activeResume.versionNumber}) has been deleted.`
      );
      await loadResumeData({ silent: true });
    } catch (err) {
      const parsed = parseApiError(err, 'Unable to delete active resume');
      setActionError(parsed.message);
      setDeleteDialogOpen(false);
    } finally {
      setDeleting(false);
    }
  };

  const handleChooseReplacement = () => {
    uploadSectionRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    fileInputRef.current?.click();
  };

  if (loading) {
    return (
      <div className="mx-auto max-w-5xl animate-pulse space-y-6">
        <div className="h-28 rounded-xl border border-slate-200 bg-white" />
        <div className="h-44 rounded-xl border border-slate-200 bg-white" />
        <div className="h-56 rounded-xl border border-slate-200 bg-white" />
      </div>
    );
  }

  if (profileMissing) {
    return (
      <div className="mx-auto max-w-3xl rounded-xl border border-amber-200 bg-amber-50 p-6 shadow-sm">
        <div className="flex items-start gap-3">
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-700" />
          <div>
            <h1 className="text-base font-semibold text-amber-950">
              Complete Your Student Profile First
            </h1>
            <p className="mt-1 text-sm text-amber-900">
              Create your student profile before uploading and managing your placement resumes.
            </p>
            <Link
              to="/student/profile"
              className="mt-4 inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-2 text-xs font-semibold text-white hover:bg-blue-800"
            >
              Create Profile
              <ArrowRight className="h-3.5 w-3.5" />
            </Link>
          </div>
        </div>
      </div>
    );
  }

  const versions = history.versions || [];

  return (
    <div className="mx-auto max-w-5xl space-y-6">
      {/* Header */}
      <header className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
          <div>
            <div className="flex items-center gap-2">
              <FileText className="h-5 w-5 text-blue-700" />
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                My Resume
              </h1>
            </div>
            <p className="mt-1 text-sm text-slate-600">
              Upload your PDF resume, maintain version history, and manage the active resume attached to new drive applications.
            </p>
          </div>
          <span className="inline-flex w-fit items-center gap-1.5 rounded-full border border-slate-200 bg-slate-50 px-3 py-1 text-xs font-medium text-slate-700">
            <ShieldCheck className="h-3.5 w-3.5 text-emerald-600" />
            PDF only · Max {MAX_RESUME_SIZE_LABEL}
          </span>
        </div>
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
            onClick={() => loadResumeData()}
            className="shrink-0 rounded-lg bg-red-700 px-3 py-1 text-xs font-semibold text-white hover:bg-red-800"
          >
            Retry
          </button>
        </div>
      )}

      {/* Active Resume Card */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
          <h2 className="text-base font-semibold text-slate-900">Active Resume</h2>
          {activeResume && (
            <span className="inline-flex items-center gap-1 rounded-full border border-emerald-200 bg-emerald-50 px-2.5 py-0.5 text-xs font-semibold text-emerald-700">
              Active · v{activeResume.versionNumber}
            </span>
          )}
        </div>

        {activeResume ? (
          <div className="flex flex-col gap-4 sm:flex-row sm:items-center sm:justify-between">
            <div className="flex items-start gap-3.5">
              <div className="flex h-11 w-11 shrink-0 items-center justify-center rounded-xl border border-blue-200 bg-blue-50 text-blue-700">
                <FileText className="h-5 w-5" />
              </div>
              <div className="min-w-0">
                <p className="truncate text-sm font-semibold text-slate-900">
                  {activeResume.originalFilename}
                </p>
                <div className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-slate-600">
                  <span>{formatFileSize(activeResume.fileSize)}</span>
                  <span>·</span>
                  <span>{activeResume.contentType}</span>
                  <span>·</span>
                  <span>Uploaded {formatDateTime(activeResume.uploadedAt)}</span>
                </div>
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                disabled={downloadingKey === 'active'}
                onClick={handleDownloadCurrent}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
              >
                {downloadingKey === 'active' ? (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                ) : (
                  <Download className="h-3.5 w-3.5" />
                )}
                Download
              </button>

              <button
                type="button"
                disabled={uploading}
                onClick={handleChooseReplacement}
                className="inline-flex items-center gap-1.5 rounded-lg border border-blue-300 bg-blue-50 px-3.5 py-2 text-xs font-semibold text-blue-800 hover:bg-blue-100 disabled:opacity-50"
              >
                <RefreshCw className="h-3.5 w-3.5" />
                Replace PDF
              </button>

              <button
                type="button"
                disabled={uploading || deleting}
                onClick={() => setDeleteDialogOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-lg border border-red-300 bg-white px-3.5 py-2 text-xs font-semibold text-red-700 hover:bg-red-50 disabled:opacity-50"
              >
                <Trash2 className="h-3.5 w-3.5" />
                Delete
              </button>
            </div>
          </div>
        ) : (
          <div className="rounded-lg border border-dashed border-slate-300 bg-slate-50 p-5 text-center">
            <FileUp className="mx-auto h-7 w-7 text-slate-400" />
            <p className="mt-2 text-sm font-semibold text-slate-800">
              No Active Resume Set
            </p>
            <p className="mt-1 text-xs text-slate-600">
              {versions.length > 0
                ? 'Your previous active resume was deleted. Upload a new PDF below to activate a resume for future applications.'
                : 'Upload your PDF resume below so it is ready when you apply to placement drives.'}
            </p>
          </div>
        )}
      </section>

      {/* Upload / Replace Resume Panel */}
      <section
        ref={uploadSectionRef}
        className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm"
      >
        <div className="mb-4 border-b border-slate-100 pb-3">
          <h2 className="text-base font-semibold text-slate-900">
            {activeResume ? 'Upload Replacement Version' : 'Upload PDF Resume'}
          </h2>
          <p className="mt-0.5 text-xs text-slate-600">
            {activeResume
              ? `Replacing archives v${activeResume.versionNumber} in version history and marks the new upload as active.`
              : 'Select a validated PDF document (up to 5 MB) to set as your active resume.'}
          </p>
        </div>

        <input
          ref={fileInputRef}
          type="file"
          accept=".pdf,application/pdf"
          onChange={handleFileInputChange}
          className="hidden"
          disabled={uploading}
        />

        <div
          onDragOver={(e) => {
            e.preventDefault();
            if (!uploading) setDragActive(true);
          }}
          onDragLeave={(e) => {
            e.preventDefault();
            setDragActive(false);
          }}
          onDrop={handleDrop}
          className={`rounded-xl border-2 border-dashed p-6 text-center transition ${
            dragActive
              ? 'border-blue-600 bg-blue-50/70'
              : 'border-slate-300 bg-slate-50/60 hover:border-slate-400'
          }`}
        >
          <Upload className="mx-auto h-8 w-8 text-blue-700" />
          <p className="mt-2 text-sm font-medium text-slate-900">
            Drag and drop your PDF resume here, or{' '}
            <button
              type="button"
              disabled={uploading}
              onClick={() => fileInputRef.current?.click()}
              className="font-semibold text-blue-700 hover:underline disabled:opacity-50"
            >
              browse from computer
            </button>
          </p>
          <p className="mt-1 text-xs text-slate-500">
            Allowed format: .pdf (application/pdf) · Maximum file size: {MAX_RESUME_SIZE_LABEL}
          </p>
        </div>

        {fileValidationError && (
          <div className="mt-3 flex items-start gap-2 rounded-lg border border-red-200 bg-red-50 px-3.5 py-2.5 text-xs font-medium text-red-800">
            <AlertTriangle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" />
            <span>{fileValidationError}</span>
          </div>
        )}

        {selectedFile && (
          <div className="mt-4 rounded-xl border border-blue-200 bg-blue-50/60 p-4">
            <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
              <div className="flex min-w-0 items-center gap-3">
                <FileText className="h-5 w-5 shrink-0 text-blue-700" />
                <div className="min-w-0">
                  <p className="truncate text-sm font-semibold text-slate-900">
                    {selectedFile.name}
                  </p>
                  <p className="text-xs text-slate-600">
                    {formatFileSize(selectedFile.size)} · Ready to{' '}
                    {activeResume ? 'replace active resume' : 'upload'}
                  </p>
                </div>
              </div>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  disabled={uploading}
                  onClick={() => setSelectedFile(null)}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                >
                  <X className="h-3.5 w-3.5" />
                  Clear
                </button>
                <button
                  type="button"
                  disabled={uploading}
                  onClick={handleUploadOrReplace}
                  className="inline-flex items-center gap-1.5 rounded-lg bg-blue-700 px-4 py-1.5 text-xs font-semibold text-white hover:bg-blue-800 disabled:opacity-60"
                >
                  {uploading ? (
                    <>
                      <Loader2 className="h-3.5 w-3.5 animate-spin" />
                      {uploadProgress >= 100
                        ? 'Validating PDF...'
                        : `Uploading ${uploadProgress}%`}
                    </>
                  ) : (
                    <>
                      <Upload className="h-3.5 w-3.5" />
                      {activeResume ? 'Replace Active Resume' : 'Upload Resume'}
                    </>
                  )}
                </button>
              </div>
            </div>

            {uploading && (
              <div className="mt-3">
                <div className="h-2 w-full overflow-hidden rounded-full bg-blue-100">
                  <div
                    className="h-full rounded-full bg-blue-700 transition-all duration-150"
                    style={{ width: `${uploadProgress}%` }}
                  />
                </div>
              </div>
            )}
          </div>
        )}
      </section>

      {/* Version History */}
      <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="mb-4 flex items-center justify-between border-b border-slate-100 pb-3">
          <div className="flex items-center gap-2">
            <History className="h-5 w-5 text-blue-700" />
            <h2 className="text-base font-semibold text-slate-900">Version History</h2>
          </div>
          <span className="rounded-full bg-slate-100 px-2.5 py-0.5 text-xs font-semibold text-slate-700">
            {history.totalVersions || 0} version{history.totalVersions === 1 ? '' : 's'}
          </span>
        </div>

        {versions.length === 0 ? (
          <div className="rounded-lg border border-dashed border-slate-200 bg-slate-50 px-4 py-8 text-center text-sm text-slate-500">
            No resume versions uploaded yet.
          </div>
        ) : (
          <ul className="divide-y divide-slate-100">
            {versions.map((version) => {
              const dlKey = `version-${version.id}`;
              return (
                <li
                  key={version.id}
                  className="flex flex-col gap-3 py-3.5 first:pt-0 last:pb-0 sm:flex-row sm:items-center sm:justify-between"
                >
                  <div className="flex min-w-0 items-start gap-3">
                    <span
                      className={`mt-0.5 inline-flex shrink-0 items-center rounded-md border px-2 py-0.5 text-xs font-bold ${
                        version.active
                          ? 'border-emerald-200 bg-emerald-50 text-emerald-700'
                          : 'border-slate-200 bg-slate-100 text-slate-700'
                      }`}
                    >
                      v{version.versionNumber}
                    </span>

                    <div className="min-w-0">
                      <div className="flex flex-wrap items-center gap-2">
                        <p className="truncate text-sm font-medium text-slate-900">
                          {version.originalFilename}
                        </p>
                        {version.active && (
                          <span className="rounded-full bg-emerald-100 px-2 py-0.5 text-[10px] font-semibold uppercase tracking-wide text-emerald-800">
                            Active
                          </span>
                        )}
                      </div>
                      <p className="mt-0.5 text-xs text-slate-500">
                        {formatFileSize(version.fileSize)} · Uploaded{' '}
                        {formatDateTime(version.uploadedAt)}
                      </p>
                    </div>
                  </div>

                  <button
                    type="button"
                    disabled={downloadingKey === dlKey}
                    onClick={() => handleDownloadVersion(version)}
                    className="inline-flex w-fit shrink-0 items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50 disabled:opacity-50"
                  >
                    {downloadingKey === dlKey ? (
                      <Loader2 className="h-3.5 w-3.5 animate-spin" />
                    ) : (
                      <Download className="h-3.5 w-3.5" />
                    )}
                    Download v{version.versionNumber}
                  </button>
                </li>
              );
            })}
          </ul>
        )}
      </section>

      <ConfirmDialog
        open={deleteDialogOpen}
        title="Delete Active Resume"
        description={
          activeResume
            ? `Are you sure you want to delete your active resume "${activeResume.originalFilename}" (v${activeResume.versionNumber})? Previous archived versions in your history will remain accessible, and new applications requiring an active resume will need a fresh upload.`
            : ''
        }
        confirmLabel="Yes, Delete Resume"
        cancelLabel="Cancel"
        variant="danger"
        confirmLoading={deleting}
        onConfirm={handleConfirmDelete}
        onCancel={() => {
          if (!deleting) setDeleteDialogOpen(false);
        }}
      />
    </div>
  );
}
