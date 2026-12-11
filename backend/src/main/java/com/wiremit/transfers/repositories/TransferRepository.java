package com.wiremit.transfers.repositories;

import com.wiremit.transfers.Transfer;
import com.wiremit.transfers.TransferStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

public interface TransferRepository extends JpaRepository<Transfer, Long> {

    List<Transfer> findByCustomer_IdOrderByCreatedAtDescIdDesc(Long customerId);

    List<Transfer> findByCustomer_IdAndStatusOrderByCreatedAtDescIdDesc(Long customerId, TransferStatus status);

    /**
     * Changes the status only if it is still {@code from}, in a single UPDATE statement.
     * Two cancel requests at the same time can't both succeed: the second one updates 0 rows.
     */
    @Modifying(flushAutomatically = true, clearAutomatically = true)
    @Query("UPDATE Transfer t SET t.status = :to WHERE t.id = :id AND t.status = :from")
    int updateStatusIfCurrent(@Param("id") Long id,
                              @Param("from") TransferStatus from,
                              @Param("to") TransferStatus to);
}
