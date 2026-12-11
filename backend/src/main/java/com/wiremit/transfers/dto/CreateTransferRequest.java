package com.wiremit.transfers.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record CreateTransferRequest(
        @NotNull(message = "customerId is required")
        @Positive(message = "customerId must be a positive number")
        Long customerId,

        @NotNull(message = "recipientId is required")
        @Positive(message = "recipientId must be a positive number")
        Long recipientId,

        @NotNull(message = "amount is required")
        @DecimalMin(value = "10.00", message = "amount must be at least USD 10.00")
        @DecimalMax(value = "1000.00", message = "amount must be at most USD 1,000.00")
        @Digits(integer = 4, fraction = 2, message = "amount can have at most 2 decimal places")
        BigDecimal amount
) {
}
