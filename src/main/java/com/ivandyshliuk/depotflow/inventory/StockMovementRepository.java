package com.ivandyshliuk.depotflow.inventory;

import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockMovementRepository extends JpaRepository<StockMovement, Long> {
    Slice<StockMovement> findByStockItem_IdOrderByIdDesc(Long stockItemId, Pageable page);
    Slice<StockMovement> findByStockItem_IdAndTypeOrderByIdDesc(Long stockItemId, MovementType type, Pageable page);
}
