package com.placement.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OAuthHandoffExchangeRequest {

    @NotBlank(message = "OAuth handoff code is required")
    private String code;
}
