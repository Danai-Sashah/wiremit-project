package com.wiremit.transfers.dto;

import com.wiremit.transfers.Transfer;
import com.wiremit.transfers.TransferStatus;
import java.math.BigDecimal;
import java.time.Instant;

/**
 * What the API returns for a transfer. We don't return the JPA entity directly,
 * so the JSON shape stays stable and we never leak customer details by accident.
 */
public record TransferResponse(
        Long id,
        Long customerId,
        Long recipientId,
        String recipientName,
        BigDecimal amount,
        BigDecimal fee,
        BigDecimal total,
        String currency,
        TransferStatus status,
        Instant createdAt
) {
    public static TransferResponse from(Transfer t) {
        return new TransferResponse(
                t.getId(),
                t.getCustomer().getId(),
                t.getRecipient().getId(),
                t.getRecipient().getFullName(),
                t.getAmount(),
                t.getFee(),
                t.getTotal(),
                "USD",
                t.getStatus(),
                t.getCreatedAt());
    }
}
