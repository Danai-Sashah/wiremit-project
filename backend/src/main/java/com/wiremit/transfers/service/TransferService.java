package com.wiremit.transfers.service;

import com.wiremit.transfers.Customer;
import com.wiremit.transfers.Recipient;
import com.wiremit.transfers.Transfer;
import com.wiremit.transfers.TransferStatus;
import com.wiremit.transfers.dto.TransferResponse;
import com.wiremit.transfers.exception.ApiException;
import com.wiremit.transfers.repositories.CustomerRepository;
import com.wiremit.transfers.repositories.RecipientRepository;
import com.wiremit.transfers.repositories.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;

@Service
public class TransferService {

    private final CustomerRepository customers;
    private final RecipientRepository recipients;
    private final TransferRepository transfers;
    private final FeeCalculator feeCalculator;

    public TransferService(CustomerRepository customers, RecipientRepository recipients,
                           TransferRepository transfers, FeeCalculator feeCalculator) {
        this.customers = customers;
        this.recipients = recipients;
        this.transfers = transfers;
        this.feeCalculator = feeCalculator;
    }

    /** The request body has already been validated (required fields, 10 <= amount <= 1000). */
    @Transactional
    public TransferResponse createTransfer(Long customerId, Long recipientId, BigDecimal amount) {
        Customer customer = customers.findById(customerId)
                .orElseThrow(() -> ApiException.badRequest("Customer " + customerId + " does not exist"));
        Recipient recipient = recipients.findById(recipientId)
                .orElseThrow(() -> ApiException.badRequest("Recipient " + recipientId + " does not exist"));
        if (!recipient.getCustomer().getId().equals(customer.getId())) {
            throw ApiException.badRequest(
                    "Recipient " + recipientId + " does not belong to customer " + customerId);
        }

        BigDecimal cleanAmount = amount.setScale(2, RoundingMode.UNNECESSARY);
        BigDecimal fee = feeCalculator.calculateFee(cleanAmount);

        Transfer t = new Transfer();
        t.setCustomer(customer);
        t.setRecipient(recipient);
        t.setAmount(cleanAmount);
        t.setFee(fee);
        t.setTotal(cleanAmount.add(fee));
        t.setStatus(TransferStatus.PENDING);
        t.setCreatedAt(Instant.now());
        return TransferResponse.from(transfers.save(t));
    }

    @Transactional(readOnly = true)
    public TransferResponse getById(Long id) {
        return TransferResponse.from(findTransfer(id));
    }

    @Transactional
    public TransferResponse cancel(Long id) {
        int updated = transfers.updateStatusIfCurrent(id, TransferStatus.PENDING, TransferStatus.CANCELLED);
        Transfer t = findTransfer(id); // 404 if it doesn't exist
        if (updated == 0) {
            throw ApiException.conflict("Transfer " + id + " is " + t.getStatus()
                    + "; only PENDING transfers can be cancelled");
        }
        return TransferResponse.from(t);
    }

    @Transactional(readOnly = true)
    public List<TransferResponse> listForCustomer(Long customerId, String status) {
        if (!customers.existsById(customerId)) {
            throw ApiException.notFound("Customer " + customerId + " not found");
        }
        List<Transfer> result = (status == null || status.isBlank())
                ? transfers.findByCustomer_IdOrderByCreatedAtDescIdDesc(customerId)
                : transfers.findByCustomer_IdAndStatusOrderByCreatedAtDescIdDesc(customerId, parseStatus(status));
        return result.stream().map(TransferResponse::from).toList();
    }

    private Transfer findTransfer(Long id) {
        return transfers.findById(id)
                .orElseThrow(() -> ApiException.notFound("Transfer " + id + " not found"));
    }

    private static TransferStatus parseStatus(String status) {
        try {
            return TransferStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            String allowed = Arrays.stream(TransferStatus.values()).map(Enum::name).collect(Collectors.joining(", "));
            throw ApiException.badRequest("Invalid status '" + status + "'. Allowed values: " + allowed);
        }
    }
}
