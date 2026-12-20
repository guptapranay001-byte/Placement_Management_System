package com.placement.auth.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.Institution;
import com.placement.auth.entity.UserRole;
import com.placement.common.exception.BadRequestException;
import com.placement.common.util.EmailNormalizer;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Validates institutional email rules for student self-registration and resolves
 * the student's authoritative institution and department branch from the normalized email.
 */
public final class InstitutionalEmailPolicy {

    public static final String FOUNDATION_DOMAIN = "jecrc.ac.in";
    public static final String UNIVERSITY_DOMAIN = "jecrcu.edu.in";

    public static final String UNSUPPORTED_FOUNDATION_ONLY_DOMAIN_MESSAGE =
            "Student registration currently supports JECRC Foundation (@jecrc.ac.in) institutional email addresses only";

    public static final String UNIVERSITY_REGISTRATION_DISABLED_MESSAGE =
            "JECRC University (@jecrcu.edu.in) registration is currently disabled. Please use your JECRC Foundation (@jecrc.ac.in) email address";

    public static final String UNSUPPORTED_DOMAIN_MESSAGE =
            "Student registration requires a valid @jecrc.ac.in (JECRC Foundation) or @jecrcu.edu.in (JECRC University) email address";

    public static final String INVALID_FOUNDATION_FORMAT_MESSAGE =
            "JECRC Foundation emails must follow name.branchYY@jecrc.ac.in with an allowed branch code (CSE, IT, CSAI, ME, CE, EE, AIDS, ECE) and 2 digits";

    public static final String INVALID_UNIVERSITY_FORMAT_MESSAGE =
            "JECRC University emails must be a valid email address ending with @jecrcu.edu.in";

    private static final Pattern FOUNDATION_LOCAL_PART_PATTERN = Pattern.compile(
            "^[a-z0-9_-]+(?:\\.[a-z0-9_-]+)*\\.(csai|aids|cse|ece|it|me|ce|ee)\\d{2}$"
    );

    private static final Pattern UNIVERSITY_LOCAL_PART_PATTERN = Pattern.compile(
            "^[a-z0-9!#$%&'*+/=?^_`{|}~-]+(?:\\.[a-z0-9!#$%&'*+/=?^_`{|}~-]+)*$"
    );

    private InstitutionalEmailPolicy() {
    }

    /**
     * Evaluates an email against default Phase 1 policy (JECRC Foundation only).
     */
    public static ValidationResult evaluate(UserRole role, String rawEmail) {
        return evaluate(role, rawEmail, false);
    }

    /**
     * Validates an email address against student registration policy when {@code role == UserRole.STUDENT}.
     * Non-student roles return empty optional institution/branch and bypass institutional domain checks.
     */
    public static ValidationResult evaluate(UserRole role, String rawEmail, boolean universityEnabled) {
        return evaluate(role, rawEmail, true, universityEnabled);
    }

    /**
     * Validates an email address against configurable JECRC Foundation / University student policies.
     */
    public static ValidationResult evaluate(
            UserRole role,
            String rawEmail,
            boolean foundationEnabled,
            boolean universityEnabled
    ) {
        if (role != UserRole.STUDENT) {
            return ValidationResult.valid(null, null);
        }

        String normalizedEmail = EmailNormalizer.normalize(rawEmail);
        if (normalizedEmail == null || normalizedEmail.isBlank()) {
            return ValidationResult.invalid(unsupportedDomainMessage(universityEnabled));
        }

        int atIndex = normalizedEmail.indexOf('@');
        if (atIndex <= 0
                || atIndex != normalizedEmail.lastIndexOf('@')
                || atIndex >= normalizedEmail.length() - 1) {
            return ValidationResult.invalid(unsupportedDomainMessage(universityEnabled));
        }

        String localPart = normalizedEmail.substring(0, atIndex);
        String domain = normalizedEmail.substring(atIndex + 1);

        if (localPart.length() > 64 || normalizedEmail.length() > 255) {
            if (FOUNDATION_DOMAIN.equals(domain)) {
                return ValidationResult.invalid(
                        foundationEnabled ? INVALID_FOUNDATION_FORMAT_MESSAGE : unsupportedDomainMessage(universityEnabled)
                );
            }
            if (UNIVERSITY_DOMAIN.equals(domain)) {
                return ValidationResult.invalid(
                        universityEnabled ? INVALID_UNIVERSITY_FORMAT_MESSAGE : UNIVERSITY_REGISTRATION_DISABLED_MESSAGE
                );
            }
            return ValidationResult.invalid(unsupportedDomainMessage(universityEnabled));
        }

        if (FOUNDATION_DOMAIN.equals(domain)) {
            if (!foundationEnabled) {
                return ValidationResult.invalid(unsupportedDomainMessage(universityEnabled));
            }
            Matcher matcher = FOUNDATION_LOCAL_PART_PATTERN.matcher(localPart);
            if (!matcher.matches()) {
                return ValidationResult.invalid(INVALID_FOUNDATION_FORMAT_MESSAGE);
            }
            DepartmentBranch branch = DepartmentBranch.fromCode(matcher.group(1))
                    .orElseThrow(() -> new IllegalStateException("Unsupported matched branch token"));
            return ValidationResult.valid(Institution.JECRC_FOUNDATION, branch);
        }

        if (UNIVERSITY_DOMAIN.equals(domain)) {
            if (!universityEnabled) {
                return ValidationResult.invalid(UNIVERSITY_REGISTRATION_DISABLED_MESSAGE);
            }
            if (!UNIVERSITY_LOCAL_PART_PATTERN.matcher(localPart).matches()) {
                return ValidationResult.invalid(INVALID_UNIVERSITY_FORMAT_MESSAGE);
            }
            return ValidationResult.valid(Institution.JECRC_UNIVERSITY, null);
        }

        return ValidationResult.invalid(unsupportedDomainMessage(universityEnabled));
    }

    /**
     * Resolves and returns the student's institution during registration under default Foundation-only policy.
     */
    public static Institution resolveAndValidate(UserRole role, String rawEmail) {
        return resolvePolicy(role, rawEmail, true, false).institution();
    }

    /**
     * Resolves and validates both institution and canonical department branch for registration.
     * Throws {@link BadRequestException} when a student email violates institutional rules.
     */
    public static ResolvedIdentity resolvePolicy(UserRole role, String rawEmail, boolean universityEnabled) {
        return resolvePolicy(role, rawEmail, true, universityEnabled);
    }

    /**
     * Resolves and validates both institution and canonical department branch under configurable domain flags.
     */
    public static ResolvedIdentity resolvePolicy(
            UserRole role,
            String rawEmail,
            boolean foundationEnabled,
            boolean universityEnabled
    ) {
        ValidationResult result = evaluate(role, rawEmail, foundationEnabled, universityEnabled);
        if (!result.valid()) {
            throw new BadRequestException(result.errorMessage());
        }
        return new ResolvedIdentity(result.institutionValue(), result.branchValue());
    }

    private static String unsupportedDomainMessage(boolean universityEnabled) {
        return universityEnabled ? UNSUPPORTED_DOMAIN_MESSAGE : UNSUPPORTED_FOUNDATION_ONLY_DOMAIN_MESSAGE;
    }

    public record ResolvedIdentity(Institution institution, DepartmentBranch branch) {
    }

    public record ValidationResult(
            boolean valid,
            Institution institutionValue,
            DepartmentBranch branchValue,
            String errorMessage
    ) {

        public Optional<Institution> institution() {
            return Optional.ofNullable(institutionValue);
        }

        public Optional<DepartmentBranch> branch() {
            return Optional.ofNullable(branchValue);
        }

        static ValidationResult valid(Institution institution, DepartmentBranch branch) {
            return new ValidationResult(true, institution, branch, null);
        }

        static ValidationResult invalid(String errorMessage) {
            return new ValidationResult(false, null, null, errorMessage);
        }
    }
}
