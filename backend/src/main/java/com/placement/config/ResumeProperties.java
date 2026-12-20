package com.placement.config;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Configuration properties for secure resume filesystem storage and upload limits.
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.resume")
public class ResumeProperties {

    @NotBlank(message = "app.resume.storage-dir must not be blank")
    private String storageDir = "./storage/resumes";

    @Positive(message = "app.resume.max-file-size-bytes must be positive")
    private long maxFileSizeBytes = 5_242_880L;
}
