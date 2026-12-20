package com.placement.student.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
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
    @Valid
    private List<CertificationDto> certifications = new ArrayList<>();
}
