import { Award, Plus, Trash2, Loader2, Save, ExternalLink } from 'lucide-react';
import { createEmptyCertification, inputClassName } from './profileFormUtils';
import { getSafeExternalUrl } from '../../utils/urlUtils';

export function CertificationsSection({
  certifications,
  onChangeCertifications,
  isNewProfile,
  saving,
  error,
  fieldErrors,
  successMessage,
  onSaveCertifications,
}) {
  const err = (index, field) => fieldErrors[`certifications[${index}].${field}`];

  const handleAdd = () => {
    onChangeCertifications([...certifications, createEmptyCertification()]);
  };

  const handleRemove = (index) => {
    onChangeCertifications(certifications.filter((_, i) => i !== index));
  };

  const handleFieldChange = (index, field, value) => {
    const updated = certifications.map((cert, i) =>
      i === index ? { ...cert, [field]: value } : cert
    );
    onChangeCertifications(updated);
  };

  const handleSubmit = (e) => {
    e.preventDefault();
    if (!isNewProfile && onSaveCertifications) {
      onSaveCertifications();
    }
  };

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <form onSubmit={handleSubmit}>
        <div className="mb-4 flex flex-col gap-3 border-b border-slate-100 pb-3 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex items-center gap-2">
            <Award className="h-5 w-5 text-blue-700" />
            <div>
              <h2 className="text-base font-semibold text-slate-900">Certifications</h2>
              <p className="text-xs text-slate-500">
                Add verified technical certifications, issue/expiry dates, and credential URLs.
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <button
              type="button"
              onClick={handleAdd}
              className="inline-flex items-center gap-1.5 rounded-lg border border-slate-300 bg-white px-3 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50"
            >
              <Plus className="h-3.5 w-3.5" />
              Add Certification
            </button>

            {!isNewProfile && (
              <button
                type="submit"
                disabled={saving}
                className="inline-flex items-center gap-1.5 rounded-lg bg-slate-900 px-3.5 py-2 text-xs font-semibold text-white hover:bg-slate-800 disabled:opacity-60"
              >
                {saving ? (
                  <Loader2 className="h-3.5 w-3.5 animate-spin" />
                ) : (
                  <Save className="h-3.5 w-3.5" />
                )}
                {saving ? 'Saving...' : 'Save Certifications'}
              </button>
            )}
          </div>
        </div>

        {error && (
          <div className="mb-4 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</div>
        )}
        {successMessage && (
          <div className="mb-4 rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700">
            {successMessage}
          </div>
        )}

        {certifications.length === 0 ? (
          <p className="text-xs text-slate-500">
            No certifications added yet. Click &ldquo;Add Certification&rdquo; to include your credentials.
          </p>
        ) : (
          <div className="space-y-4">
            {certifications.map((cert, index) => (
              <div
                key={index}
                className="rounded-lg border border-slate-200 bg-slate-50/60 p-4"
              >
                <div className="mb-3 flex items-center justify-between">
                  <span className="text-xs font-semibold uppercase tracking-wide text-slate-500">
                    Certification #{index + 1}
                  </span>
                  <div className="flex items-center gap-2">
                    {(() => {
                      const safeCredentialUrl = getSafeExternalUrl(cert.credentialUrl);
                      if (!safeCredentialUrl) return null;
                      return (
                        <a
                          href={safeCredentialUrl}
                          target="_blank"
                          rel="noopener noreferrer"
                          className="inline-flex items-center gap-1 text-xs font-medium text-blue-700 hover:underline"
                        >
                          <ExternalLink className="h-3 w-3" />
                          Verify link
                        </a>
                      );
                    })()}
                    <button
                      type="button"
                      onClick={() => handleRemove(index)}
                      className="inline-flex items-center gap-1 rounded-md px-2 py-1 text-xs font-medium text-red-600 hover:bg-red-50"
                    >
                      <Trash2 className="h-3.5 w-3.5" />
                      Remove
                    </button>
                  </div>
                </div>

                <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-3">
                  <div>
                    <label className="block text-xs font-medium text-slate-700">
                      Certification Title <span className="text-red-500">*</span>
                    </label>
                    <input
                      type="text"
                      required
                      placeholder="AWS Certified Cloud Practitioner"
                      value={cert.title}
                      onChange={(e) => handleFieldChange(index, 'title', e.target.value)}
                      className={inputClassName(err(index, 'title'))}
                    />
                    {err(index, 'title') && (
                      <p className="mt-1 text-xs text-red-600">{err(index, 'title')}</p>
                    )}
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-slate-700">
                      Issuing Organization <span className="text-red-500">*</span>
                    </label>
                    <input
                      type="text"
                      required
                      placeholder="Amazon Web Services"
                      value={cert.issuingOrganization}
                      onChange={(e) =>
                        handleFieldChange(index, 'issuingOrganization', e.target.value)
                      }
                      className={inputClassName(err(index, 'issuingOrganization'))}
                    />
                    {err(index, 'issuingOrganization') && (
                      <p className="mt-1 text-xs text-red-600">
                        {err(index, 'issuingOrganization')}
                      </p>
                    )}
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-slate-700">
                      Credential ID
                    </label>
                    <input
                      type="text"
                      value={cert.credentialId}
                      onChange={(e) => handleFieldChange(index, 'credentialId', e.target.value)}
                      className={inputClassName(err(index, 'credentialId'))}
                    />
                    {err(index, 'credentialId') && (
                      <p className="mt-1 text-xs text-red-600">{err(index, 'credentialId')}</p>
                    )}
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-slate-700">Issue Date</label>
                    <input
                      type="date"
                      value={cert.issueDate}
                      onChange={(e) => handleFieldChange(index, 'issueDate', e.target.value)}
                      className={inputClassName(err(index, 'issueDate'))}
                    />
                    {err(index, 'issueDate') && (
                      <p className="mt-1 text-xs text-red-600">{err(index, 'issueDate')}</p>
                    )}
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-slate-700">
                      Expiry Date
                    </label>
                    <input
                      type="date"
                      value={cert.expiryDate}
                      onChange={(e) => handleFieldChange(index, 'expiryDate', e.target.value)}
                      className={inputClassName(err(index, 'expiryDate'))}
                    />
                    {err(index, 'expiryDate') && (
                      <p className="mt-1 text-xs text-red-600">{err(index, 'expiryDate')}</p>
                    )}
                  </div>

                  <div>
                    <label className="block text-xs font-medium text-slate-700">
                      Credential URL
                    </label>
                    <input
                      type="url"
                      placeholder="https://..."
                      value={cert.credentialUrl}
                      onChange={(e) => handleFieldChange(index, 'credentialUrl', e.target.value)}
                      className={inputClassName(err(index, 'credentialUrl'))}
                    />
                    {err(index, 'credentialUrl') && (
                      <p className="mt-1 text-xs text-red-600">{err(index, 'credentialUrl')}</p>
                    )}
                  </div>
                </div>
              </div>
            ))}
          </div>
        )}
      </form>
    </section>
  );
}
