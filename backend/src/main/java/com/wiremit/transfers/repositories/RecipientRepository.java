package com.wiremit.transfers.repositories;

import com.wiremit.transfers.Recipient;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RecipientRepository extends JpaRepository<Recipient, Long> {
    List<Recipient> findByCustomer_IdOrderByFullNameAsc(Long customerId);
}
