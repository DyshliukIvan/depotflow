package com.ivandyshliuk.depotflow.inventory;


import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.jdbc.core.JdbcTemplate;

@Service
public class StockItemService {

    private final StockItemRepository stockItemRepository;
    private final ProductRepository productRepository;
    private final WarehouseRepository warehouseRepository;
    private final JdbcTemplate jdbc;

    public StockItemService(StockItemRepository stockItemRepository, ProductRepository productRepository,
                            WarehouseRepository warehouseRepository, JdbcTemplate jdbc) {
        this.stockItemRepository = stockItemRepository;
        this.productRepository = productRepository;
        this.warehouseRepository = warehouseRepository;
        this.jdbc = jdbc;
    }

    public StockItem createStockItem(Long productId, Long warehouseId) {
        if (stockItemRepository.existsByProduct_IdAndWarehouse_Id(productId, warehouseId)) {
            throw new DublicateResourseExeption("Stock item already exists for product " + productId
                    + " and warehouse " + warehouseId);
        }
        Product product = productRepository.findById(productId).orElseThrow(() -> new ResourceNotFoundException("Product not found: " + productId));
        Warehouse warehouse = warehouseRepository.findById(warehouseId).orElseThrow(() -> new ResourceNotFoundException("Warehouse not found: " + warehouseId));
        StockItem stockItem = new StockItem(product, warehouse);
        return stockItemRepository.save(stockItem);
    }

    public StockItem getStockItemById(Long id) {
        return stockItemRepository.findById(id).orElseThrow(() -> new ResourceNotFoundException("StockItem with ID " + id + " was not found"));
    }

    StockItem lockStockItem(Long id) {
        return stockItemRepository.findLockedById(id)
                .orElseThrow(() -> new ResourceNotFoundException("StockItem with ID " + id + " was not found"));
    }

    @Transactional
    public StockItem receiveStock(Long id, int quantity, String key) {
        StockItem stockItem = lockStockItem(id);
        if (key != null) {
            if (key.isBlank() || key.length() > 128) throw new IllegalArgumentException("Invalid Idempotency-Key");
            var previous = jdbc.queryForList("""
                    select quantity from receive_requests where stock_item_id = ? and request_key = ?
                    """, Integer.class, id, key);
            if (!previous.isEmpty()) {
                if (previous.getFirst() != quantity) throw new StockConflictException("Idempotency-Key was used with another quantity");
                return stockItem;
            }
            jdbc.update("insert into receive_requests (stock_item_id, request_key, quantity) values (?, ?, ?)", id, key, quantity);
        }
        stockItem.receive(quantity);
        return stockItem;
    }
}
