import { useState } from 'react';
import { Wrench, Plus, X, Loader2, Save } from 'lucide-react';

export function SkillsSection({
  skills,
  onChangeSkills,
  isNewProfile,
  saving,
  error,
  fieldErrors,
  successMessage,
  onSaveSkills,
}) {
  const [skillInput, setSkillInput] = useState('');

  const indexedErrors = Object.entries(fieldErrors || {})
    .filter(([key]) => key === 'skills' || key.startsWith('skills['))
    .map(([, msg]) => msg);

  const handleAddSkill = () => {
    const trimmed = skillInput.trim();
    if (!trimmed) return;
    const duplicate = skills.some((s) => s.toLowerCase() === trimmed.toLowerCase());
    if (!duplicate) {
      onChangeSkills([...skills, trimmed]);
    }
    setSkillInput('');
  };

  const handleKeyDown = (e) => {
    if (e.key === 'Enter') {
      e.preventDefault();
      handleAddSkill();
    }
  };

  const handleRemoveSkill = (skillToRemove) => {
    onChangeSkills(skills.filter((s) => s !== skillToRemove));
  };

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-6 shadow-sm">
      <div className="mb-4 flex flex-col gap-3 border-b border-slate-100 pb-3 sm:flex-row sm:items-center sm:justify-between">
        <div className="flex items-center gap-2">
          <Wrench className="h-5 w-5 text-blue-700" />
          <div>
            <h2 className="text-base font-semibold text-slate-900">Technical Skills</h2>
            <p className="text-xs text-slate-500">
              Add programming languages, frameworks, and tools matched against drive eligibility.
            </p>
          </div>
        </div>
        {!isNewProfile && (
          <button
            type="button"
            disabled={saving}
            onClick={onSaveSkills}
            className="inline-flex items-center gap-1.5 rounded-lg bg-slate-900 px-3.5 py-2 text-xs font-semibold text-white hover:bg-slate-800 disabled:opacity-60"
          >
            {saving ? (
              <Loader2 className="h-3.5 w-3.5 animate-spin" />
            ) : (
              <Save className="h-3.5 w-3.5" />
            )}
            {saving ? 'Saving Skills...' : 'Save Skills'}
          </button>
        )}
      </div>

      {error && (
        <div className="mb-3 rounded-lg bg-red-50 px-3 py-2 text-sm text-red-700">{error}</div>
      )}
      {indexedErrors.length > 0 && (
        <div className="mb-3 rounded-lg bg-red-50 px-3 py-2 text-xs text-red-700">
          {indexedErrors.join(', ')}
        </div>
      )}
      {successMessage && (
        <div className="mb-3 rounded-lg bg-emerald-50 px-3 py-2 text-sm text-emerald-700">
          {successMessage}
        </div>
      )}

      <div className="flex flex-col gap-2 sm:flex-row">
        <input
          type="text"
          maxLength={80}
          placeholder="Add a skill (e.g. Java, Spring Boot, React) and press Enter"
          value={skillInput}
          onChange={(e) => setSkillInput(e.target.value)}
          onKeyDown={handleKeyDown}
          className="flex-1 rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900 focus:border-blue-600 focus:outline-none"
        />
        <button
          type="button"
          onClick={handleAddSkill}
          className="inline-flex items-center justify-center gap-1.5 rounded-lg border border-slate-300 bg-white px-4 py-2 text-sm font-medium text-slate-700 hover:bg-slate-50"
        >
          <Plus className="h-4 w-4" />
          Add Skill
        </button>
      </div>

      <div className="mt-4 flex flex-wrap gap-2">
        {skills.length === 0 ? (
          <p className="text-xs text-slate-500">
            No skills added yet. Adding skills improves placement drive matching and profile completeness.
          </p>
        ) : (
          skills.map((skill) => (
            <span
              key={skill}
              className="inline-flex items-center gap-1.5 rounded-full border border-blue-200 bg-blue-50 px-3 py-1 text-xs font-medium text-blue-800"
            >
              {skill}
              <button
                type="button"
                onClick={() => handleRemoveSkill(skill)}
                aria-label={`Remove ${skill}`}
                className="rounded-full p-0.5 text-blue-600 hover:bg-blue-100 hover:text-blue-900"
              >
                <X className="h-3 w-3" />
              </button>
            </span>
          ))
        )}
      </div>
    </section>
  );
}
