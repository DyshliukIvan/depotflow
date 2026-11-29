package com.ivandyshliuk.depotflow.inventory;

import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/stock-items")
public class StockItemController {

    private final StockItemService stockItemService;
    private final StockMovementRepository movementRepository;

    public StockItemController(StockItemService stockItemService, StockMovementRepository movementRepository) {
        this.stockItemService = stockItemService;
        this.movementRepository = movementRepository;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StockItem createStockItem(@Valid @RequestBody CreateStockItemRequest request) {
        return stockItemService.createStockItem(request.productId(), request.warehouseId());
    }

    @GetMapping("/{id}")
    public StockItem getStockItemById(@PathVariable Long id) {
        return stockItemService.getStockItemById(id);
    }

    @PostMapping("/{id}/receive")
    public StockItem receiveStock(@PathVariable Long id, @Valid @RequestBody ReceiveStockRequest request,
                                  @RequestHeader(value = "Idempotency-Key", required = false) String key) {
        return stockItemService.receiveStock(id, request.quantity(), key);
    }

    @GetMapping("/{id}/movements")
    public MovementPage getMovements(@PathVariable Long id,
                                     @RequestParam(required = false) MovementType type,
                                     @RequestParam(defaultValue = "0") int page,
                                     @RequestParam(defaultValue = "20") int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid page or size (1–100)");
        stockItemService.getStockItemById(id);
        var pageable = PageRequest.of(page, size);
        var result = type == null ? movementRepository.findByStockItem_IdOrderByIdDesc(id, pageable)
                : movementRepository.findByStockItem_IdAndTypeOrderByIdDesc(id, type, pageable);
        return new MovementPage(result.getContent(), page, result.hasNext());
    }

    public record MovementPage(List<StockMovement> items, int page, boolean hasNext) {}
}
