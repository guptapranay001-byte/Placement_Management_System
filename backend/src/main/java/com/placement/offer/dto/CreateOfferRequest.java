package com.placement.offer.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

/**
 * Request payload for creating a draft offer linked to a selected application.
 */
@Getter
@Setter
public class CreateOfferRequest extends UpdateOfferRequest {

    @NotNull(message = "Application ID is required")
    private Long applicationId;
}
