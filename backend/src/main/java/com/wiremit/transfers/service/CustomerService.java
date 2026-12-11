package com.wiremit.transfers.service;

import com.wiremit.transfers.dto.CustomerResponse;
import com.wiremit.transfers.dto.RecipientResponse;
import com.wiremit.transfers.exception.ApiException;
import com.wiremit.transfers.repositories.CustomerRepository;
import com.wiremit.transfers.repositories.RecipientRepository;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/** Read-only lookups the web page needs to fill its dropdowns. */
@Service
public class CustomerService {

    private final CustomerRepository customers;
    private final RecipientRepository recipients;

    public CustomerService(CustomerRepository customers, RecipientRepository recipients) {
        this.customers = customers;
        this.recipients = recipients;
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> listCustomers() {
        return customers.findAll(Sort.by("fullName")).stream().map(CustomerResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<RecipientResponse> listRecipients(Long customerId) {
        if (!customers.existsById(customerId)) {
            throw ApiException.notFound("Customer " + customerId + " not found");
        }
        return recipients.findByCustomer_IdOrderByFullNameAsc(customerId).stream()
                .map(RecipientResponse::from).toList();
    }
}
