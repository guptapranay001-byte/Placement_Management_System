package com.placement.student.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
public class UpdateCertificationsRequest {

    @NotNull(message = "Certifications list must not be null")
    @Size(max = 30, message = "Certifications list must not exceed 30 entries")
    @Valid
    private List<CertificationDto> certifications = new ArrayList<>();
}
