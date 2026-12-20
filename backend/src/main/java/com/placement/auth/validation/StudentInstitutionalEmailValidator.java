package com.placement.auth.validation;

import com.placement.auth.dto.RegisterRequest;
import com.placement.auth.entity.UserRole;
import com.placement.auth.service.InstitutionalEmailPolicy;
import com.placement.config.InstitutionalEmailProperties;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import org.springframework.beans.factory.annotation.Autowired;

/**
 * Enforces JECRC institutional email rules during STUDENT self-registration
 * and binds errors to the {@code email} field for consistent API error maps.
 */
public class StudentInstitutionalEmailValidator
        implements ConstraintValidator<ValidStudentInstitutionalEmail, RegisterRequest> {

    private InstitutionalEmailProperties institutionalEmailProperties;

    public StudentInstitutionalEmailValidator() {
    }

    @Autowired(required = false)
    public void setInstitutionalEmailProperties(InstitutionalEmailProperties institutionalEmailProperties) {
        this.institutionalEmailProperties = institutionalEmailProperties;
    }

    @Override
    public boolean isValid(RegisterRequest request, ConstraintValidatorContext context) {
        if (request == null || request.getRole() != UserRole.STUDENT) {
            return true;
        }
        String email = request.getEmail();
        if (email == null || email.isBlank()) {
            return true;
        }

        boolean foundationEnabled = institutionalEmailProperties == null
                || institutionalEmailProperties.isFoundationEnabled();
        boolean universityEnabled = institutionalEmailProperties != null
                && institutionalEmailProperties.isUniversityEnabled();

        InstitutionalEmailPolicy.ValidationResult result =
                InstitutionalEmailPolicy.evaluate(UserRole.STUDENT, email, foundationEnabled, universityEnabled);
        if (result.valid()) {
            return true;
        }

        context.disableDefaultConstraintViolation();
        context.buildConstraintViolationWithTemplate(result.errorMessage())
                .addPropertyNode("email")
                .addConstraintViolation();
        return false;
    }
}
