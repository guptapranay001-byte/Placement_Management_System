package com.placement.config;

import jakarta.validation.constraints.NotEmpty;
import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;

/**
 * Configuration properties for Cross-Origin Resource Sharing (React frontend origins).
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "app.cors")
public class CorsProperties {

    @NotEmpty(message = "app.cors.allowed-origins must contain at least one origin")
    private List<String> allowedOrigins = new ArrayList<>(
            List.of("http://localhost:3000", "http://localhost:5173", "http://localhost:5174")
    );
}
