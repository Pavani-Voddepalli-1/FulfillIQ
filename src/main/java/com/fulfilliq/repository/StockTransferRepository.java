package com.fulfilliq.repository;

import com.fulfilliq.entity.StockTransfer;
import com.fulfilliq.entity.TransferStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StockTransferRepository extends JpaRepository<StockTransfer, Long> {

    @EntityGraph(attributePaths = {"sourceWarehouse", "destinationWarehouse", "product"})
    List<StockTransfer> findAllByOrderByCreatedAtDesc();

    @EntityGraph(attributePaths = {"sourceWarehouse", "destinationWarehouse", "product"})
    List<StockTransfer> findByStatusOrderByCreatedAtDesc(TransferStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT t FROM StockTransfer t WHERE t.id = :id")
    Optional<StockTransfer> findByIdForUpdate(@Param("id") Long id);
}
