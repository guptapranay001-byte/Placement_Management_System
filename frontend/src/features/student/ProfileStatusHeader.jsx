import { CheckCircle2, Clock, ShieldAlert, Briefcase, UserCheck, AlertCircle } from 'lucide-react';

const VERIFICATION_STYLES = {
  VERIFIED: {
    badge: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    icon: CheckCircle2,
    label: 'Verified',
  },
  PENDING: {
    badge: 'bg-amber-50 text-amber-700 border-amber-200',
    icon: Clock,
    label: 'Pending Verification',
  },
  REJECTED: {
    badge: 'bg-red-50 text-red-700 border-red-200',
    icon: ShieldAlert,
    label: 'Verification Rejected',
  },
};

const PLACEMENT_STYLES = {
  PLACED: {
    badge: 'bg-emerald-50 text-emerald-700 border-emerald-200',
    label: 'Placed',
  },
  UNPLACED: {
    badge: 'bg-blue-50 text-blue-700 border-blue-200',
    label: 'Unplaced',
  },
  OPTED_OUT: {
    badge: 'bg-slate-100 text-slate-700 border-slate-300',
    label: 'Opted Out',
  },
};

export function ProfileStatusHeader({
  fullName,
  email,
  isNewProfile,
  verificationStatus,
  placementStatus,
  verificationRemarks,
  completion,
}) {
  const percentage = completion?.completionPercentage ?? 0;
  const sections = completion?.sections;
  const missingSections = completion?.missingSections || [];

  const verificationMeta = VERIFICATION_STYLES[verificationStatus] || VERIFICATION_STYLES.PENDING;
  const VerificationIcon = verificationMeta.icon;
  const placementMeta = PLACEMENT_STYLES[placementStatus] || PLACEMENT_STYLES.UNPLACED;

  return (
    <div className="space-y-4">
      <div className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
        <div className="flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-2xl font-bold tracking-tight text-slate-900">
                {isNewProfile ? 'Create Student Profile' : 'Student Profile'}
              </h1>
              {!isNewProfile && (
                <>
                  <span
                    className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-semibold ${verificationMeta.badge}`}
                  >
                    <VerificationIcon className="h-3.5 w-3.5" />
                    {verificationMeta.label}
                  </span>
                  <span
                    className={`inline-flex items-center gap-1.5 rounded-full border px-3 py-1 text-xs font-semibold ${placementMeta.badge}`}
                  >
                    <Briefcase className="h-3.5 w-3.5" />
                    {placementMeta.label}
                  </span>
                </>
              )}
            </div>
            <p className="mt-1 text-sm text-slate-600">
              {fullName ? `${fullName} (${email})` : email || 'Manage your placement cell details'}
            </p>
            {!isNewProfile && verificationRemarks && (
              <p className="mt-2 inline-flex items-center gap-1.5 rounded-lg bg-slate-50 px-3 py-1.5 text-xs text-slate-700">
                <UserCheck className="h-3.5 w-3.5 text-slate-500" />
                <span>
                  <strong className="font-medium">Verification note:</strong> {verificationRemarks}
                </span>
              </p>
            )}
          </div>

          <div className="w-full lg:w-72">
            <div className="flex items-center justify-between text-sm">
              <span className="font-medium text-slate-700">Profile Completion</span>
              <span className="font-bold text-blue-700">{percentage}%</span>
            </div>
            <div className="mt-2 h-2.5 w-full overflow-hidden rounded-full bg-slate-100">
              <div
                className={`h-full rounded-full transition-all duration-300 ${
                  percentage >= 100 ? 'bg-emerald-600' : 'bg-blue-600'
                }`}
                style={{ width: `${Math.min(100, Math.max(0, percentage))}%` }}
              />
            </div>
            <p className="mt-1.5 text-xs text-slate-500">
              {isNewProfile
                ? 'Save your academic and profile details to calculate completion.'
                : completion?.complete
                ? 'All profile sections are complete.'
                : 'Complete remaining sections to maximize eligibility readiness.'}
            </p>
          </div>
        </div>

        {sections && (
          <div className="mt-5 grid grid-cols-2 gap-3 border-t border-slate-100 pt-4 sm:grid-cols-5">
            <ScoreTile
              label="Personal"
              score={sections.personalInfoScore}
              max={sections.personalInfoMax}
            />
            <ScoreTile
              label="Academic"
              score={sections.academicDetailsScore}
              max={sections.academicDetailsMax}
            />
            <ScoreTile
              label="Education"
              score={sections.educationDetailsScore}
              max={sections.educationDetailsMax}
            />
            <ScoreTile
              label="Skills"
              score={sections.skillsScore}
              max={sections.skillsMax}
            />
            <ScoreTile
              label="Certifications"
              score={sections.certificationsScore}
              max={sections.certificationsMax}
            />
          </div>
        )}

        {missingSections.length > 0 && (
          <div className="mt-4 flex flex-wrap items-center gap-2 rounded-lg bg-amber-50/70 px-3 py-2 text-xs text-amber-800">
            <AlertCircle className="h-4 w-4 shrink-0 text-amber-600" />
            <span className="font-medium">Pending sections:</span>
            {missingSections.map((section) => (
              <span
                key={section}
                className="rounded-md bg-white px-2 py-0.5 font-medium text-amber-900 shadow-xs"
              >
                {section}
              </span>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

function ScoreTile({ label, score, max }) {
  return (
    <div className="rounded-lg border border-slate-100 bg-slate-50 px-3 py-2">
      <p className="text-xs font-medium text-slate-500">{label}</p>
      <p className="mt-0.5 text-sm font-semibold text-slate-900">
        {score ?? 0} / {max ?? 0}
      </p>
    </div>
  );
}
