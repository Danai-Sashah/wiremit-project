package com.wiremit.transfers.dto;

import com.wiremit.transfers.Customer;

public record CustomerResponse(Long id, String fullName, String country) {
    public static CustomerResponse from(Customer c) {
        return new CustomerResponse(c.getId(), c.getFullName(), c.getCountry());
    }
}
