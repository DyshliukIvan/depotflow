package com.ivandyshliuk.depotflow.inventory;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface StockItemRepository extends JpaRepository<StockItem, Long> {
    boolean existsByProduct_IdAndWarehouse_Id(Long productId, Long warehouseId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    Optional<StockItem> findLockedById(Long id);
}
