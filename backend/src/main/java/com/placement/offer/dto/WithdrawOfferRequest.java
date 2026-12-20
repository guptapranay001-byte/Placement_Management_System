package com.placement.offer.dto;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

/**
 * Optional remarks when admin or company withdraws an unreleased or pending offer.
 */
@Getter
@Setter
public class WithdrawOfferRequest {

    @Size(max = 1000, message = "Withdrawal remarks must not exceed 1000 characters")
    private String remarks;
}
