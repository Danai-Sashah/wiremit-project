package com.wiremit.transfers.repositories;

import com.wiremit.transfers.Customer;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<Customer, Long> {
}