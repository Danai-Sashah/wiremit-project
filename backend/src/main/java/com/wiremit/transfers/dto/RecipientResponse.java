package com.wiremit.transfers.dto;

import com.wiremit.transfers.Recipient;

public record RecipientResponse(Long id, Long customerId, String fullName, String bankOrWallet, String country) {
    public static RecipientResponse from(Recipient r) {
        return new RecipientResponse(r.getId(), r.getCustomer().getId(), r.getFullName(),
                r.getBankOrWallet(), r.getCountry());
    }
}
