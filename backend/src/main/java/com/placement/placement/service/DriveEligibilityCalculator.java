package com.placement.placement.service;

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

        boolean companyVerified = drive.getCompany().getVerificationStatus() == CompanyVerificationStatus.VERIFIED;
        if (!companyVerified) {
            reasons.add("Recruiting company is not currently verified");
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

        boolean branchPassed = isBranchEligible(student.getBranch(), drive.getEligibleBranches());
        if (!branchPassed) {
            reasons.add("Your branch (" + student.getBranch() + ") is not in the eligible branches: "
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

    private boolean isBranchEligible(String studentBranch, Set<String> eligibleBranches) {
        if (eligibleBranches == null || eligibleBranches.isEmpty()) {
            return true;
        }
        if (studentBranch == null || studentBranch.isBlank()) {
            return false;
        }
        String normalizedStudentBranch = studentBranch.trim().toLowerCase(Locale.ROOT);
        for (String allowed : eligibleBranches) {
            if (allowed != null && allowed.trim().toLowerCase(Locale.ROOT).equals(normalizedStudentBranch)) {
                return true;
            }
        }
        return false;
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
        Set<String> studentSkillLower = new HashSet<>();
        if (studentSkills != null) {
            for (String skill : studentSkills) {
                if (skill != null && !skill.isBlank()) {
                    studentSkillLower.add(skill.trim().toLowerCase(Locale.ROOT));
                }
            }
        }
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
}
