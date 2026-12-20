package com.placement.offer.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Optional remarks provided by a student when accepting or rejecting an offer.
 */
@Getter
@Setter
public class StudentOfferDecisionRequest {

    @Size(max = 1000, message = "Response remarks must not exceed 1000 characters")
    private String responseRemarks;
}
