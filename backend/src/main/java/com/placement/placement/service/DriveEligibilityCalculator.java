package com.placement.placement.service;

import com.placement.auth.entity.DepartmentBranch;
import com.placement.auth.entity.User;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.InstitutionalEmailPolicy;
import com.placement.company.entity.Company;
import com.placement.company.entity.CompanyVerificationStatus;
import com.placement.placement.dto.DriveEligibilityResponse;
import com.placement.placement.entity.PlacementDrive;
import com.placement.student.entity.PlacementStatus;
import com.placement.student.entity.Student;
import com.placement.student.entity.VerificationStatus;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Evaluates whether a student satisfies all academic, branch, graduation year, skill, and timing rules for a drive.
 */
@Component
public class DriveEligibilityCalculator {

    public DriveEligibilityResponse evaluate(Student student, PlacementDrive drive, LocalDateTime now) {
        List<String> reasons = new ArrayList<>();

        boolean companyVerified = drive.getCompany() != null
                && drive.getCompany().getVerificationStatus() == CompanyVerificationStatus.VERIFIED;
        if (!companyVerified) {
            reasons.add("Recruiting company is not currently verified");
        }

        boolean companyEnabled = drive.getCompany() != null
                && drive.getCompany().getUser() != null
                && drive.getCompany().getUser().isEnabled();
        if (!companyEnabled) {
            reasons.add("Recruiting company account is currently disabled");
        }

        boolean applicationWindowOpen = drive.isApplicationWindowOpen(now);
        if (!applicationWindowOpen) {
            reasons.add("Applications are not currently open for this drive");
        }

        boolean verificationPassed = student.getVerificationStatus() == VerificationStatus.VERIFIED;
        if (!verificationPassed) {
            reasons.add("Student profile verification status must be VERIFIED (current: "
                    + student.getVerificationStatus() + ")");
        }

        boolean placementStatusPassed = student.getPlacementStatus() == PlacementStatus.UNPLACED;
        if (!placementStatusPassed) {
            reasons.add("Only UNPLACED students can apply (current status: " + student.getPlacementStatus() + ")");
        }

        boolean cgpaPassed = student.getCgpa() != null
                && student.getCgpa().compareTo(drive.getMinCgpa()) >= 0;
        if (!cgpaPassed) {
            reasons.add("Minimum required CGPA is " + drive.getMinCgpa() + " (your CGPA: " + student.getCgpa() + ")");
        }

        boolean backlogsPassed = student.getActiveBacklogs() != null
                && student.getActiveBacklogs() <= drive.getMaxActiveBacklogs();
        if (!backlogsPassed) {
            reasons.add("Maximum allowed active backlogs is " + drive.getMaxActiveBacklogs()
                    + " (your active backlogs: " + student.getActiveBacklogs() + ")");
        }

        DepartmentBranch authoritativeBranch = resolveAuthoritativeStudentBranch(student);
        boolean branchPassed = isBranchEligible(authoritativeBranch, drive.getEligibleBranches());
        if (!branchPassed) {
            String displayBranch = authoritativeBranch != null
                    ? authoritativeBranch.getCode()
                    : student.getBranch();
            reasons.add("Your branch (" + displayBranch + ") is not in the eligible branches: "
                    + drive.getEligibleBranches());
        }

        boolean graduationYearPassed = student.getGraduationYear() != null
                && (drive.getEligibleGraduationYears().isEmpty()
                || drive.getEligibleGraduationYears().contains(student.getGraduationYear()));
        if (!graduationYearPassed) {
            reasons.add("Your graduation year (" + student.getGraduationYear()
                    + ") is not in the eligible years: " + drive.getEligibleGraduationYears());
        }

        List<String> matchedSkills = new ArrayList<>();
        List<String> missingSkills = new ArrayList<>();
        evaluateSkills(student.getSkills(), drive.getRequiredSkills(), matchedSkills, missingSkills);
        boolean skillsPassed = missingSkills.isEmpty();
        if (!skillsPassed) {
            reasons.add("Missing required skills: " + missingSkills);
        }

        boolean eligible = companyVerified
                && companyEnabled
                && applicationWindowOpen
                && verificationPassed
                && placementStatusPassed
                && cgpaPassed
                && backlogsPassed
                && branchPassed
                && graduationYearPassed
                && skillsPassed;

        return DriveEligibilityResponse.builder()
                .driveId(drive.getId())
                .jobTitle(drive.getJobTitle())
                .companyName(drive.getCompany().getCompanyName())
                .studentId(student.getId())
                .eligible(eligible)
                .applicationWindowOpen(applicationWindowOpen)
                .verificationPassed(verificationPassed)
                .placementStatusPassed(placementStatusPassed)
                .cgpaPassed(cgpaPassed)
                .backlogsPassed(backlogsPassed)
                .branchPassed(branchPassed)
                .graduationYearPassed(graduationYearPassed)
                .skillsPassed(skillsPassed)
                .matchedSkills(matchedSkills)
                .missingSkills(missingSkills)
                .reasons(reasons)
                .build();
    }

    /**
     * Resolves a student's canonical JECRC Foundation branch from authoritative DB records,
     * preferring User.branch, then institutional email policy, then Student.branch.
     */
    public static DepartmentBranch resolveAuthoritativeStudentBranch(Student student) {
        if (student == null) {
            return null;
        }
        User user = student.getUser();
        if (user != null) {
            if (user.getBranch() != null) {
                return user.getBranch();
            }
            if (user.getRole() == UserRole.STUDENT) {
                Optional<DepartmentBranch> derived = InstitutionalEmailPolicy
                        .evaluate(UserRole.STUDENT, user.getEmail(), false)
                        .branch();
                if (derived.isPresent()) {
                    return derived.get();
                }
            }
        }
        return DepartmentBranch.fromCode(student.getBranch()).orElse(null);
    }

    private boolean isBranchEligible(DepartmentBranch studentBranch, Set<String> eligibleBranches) {
        if (studentBranch == null || eligibleBranches == null || eligibleBranches.isEmpty()) {
            return false;
        }
        for (String allowed : eligibleBranches) {
            if (DepartmentBranch.fromCode(allowed).map(studentBranch::equals).orElse(false)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Checks whether a student satisfies all required drive skills case-insensitively without hydrating full drives.
     */
    public boolean areRequiredSkillsSatisfied(Set<String> studentSkills, Collection<String> requiredSkills) {
        if (requiredSkills == null || requiredSkills.isEmpty()) {
            return true;
        }
        Set<String> studentSkillLower = normalizeSkillTokens(studentSkills);
        for (String required : requiredSkills) {
            if (required != null && !required.isBlank()
                    && !studentSkillLower.contains(required.trim().toLowerCase(Locale.ROOT))) {
                return false;
            }
        }
        return true;
    }

    private void evaluateSkills(
            Set<String> studentSkills,
            Set<String> requiredSkills,
            List<String> matchedSkills,
            List<String> missingSkills
    ) {
        if (requiredSkills == null || requiredSkills.isEmpty()) {
            return;
        }
        Set<String> studentSkillLower = normalizeSkillTokens(studentSkills);
        for (String required : requiredSkills) {
            if (required == null || required.isBlank()) {
                continue;
            }
            if (studentSkillLower.contains(required.trim().toLowerCase(Locale.ROOT))) {
                matchedSkills.add(required);
            } else {
                missingSkills.add(required);
            }
        }
    }

    private Set<String> normalizeSkillTokens(Set<String> studentSkills) {
        Set<String> studentSkillLower = new HashSet<>();
        if (studentSkills != null) {
            for (String skill : studentSkills) {
                if (skill != null && !skill.isBlank()) {
                    studentSkillLower.add(skill.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
        return studentSkillLower;
    }
}
