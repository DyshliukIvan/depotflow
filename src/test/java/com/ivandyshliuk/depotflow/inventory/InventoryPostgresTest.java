package com.ivandyshliuk.depotflow.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.jdbc.core.JdbcTemplate;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.*;

@SpringBootTest(properties = {"depotflow.reporting.enabled=false", "depotflow.auth.admin-password="})
@Testcontainers(disabledWithoutDocker = true)
class InventoryPostgresTest {
    @Container @ServiceConnection
    static final PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired ProductService products;
    @Autowired WarehouseService warehouses;
    @Autowired StockItemService stocks;
    @Autowired OrderService orders;
    @Autowired JdbcTemplate db;

    @Test
    void persistedMovementAndOutboxCommitTogetherAndReplayDoesNotDuplicateEither() {
        var product = products.createProduct("PG-001", "Keyboard");
        var warehouse = warehouses.createWarehouse("PG-BA", "Bratislava");
        long id = stocks.createStockItem(product.getId(), warehouse.getId()).getId();
        stocks.receiveStock(id, 2, "receive#001");
        stocks.receiveStock(id, 2, "receive#001");
        assertThat(stocks.getStockItemById(id).getOnHand()).isEqualTo(2);
        assertThat(count("select count(*) from stock_movements where stock_item_id = ?", id)).isEqualTo(1);
        assertThat(count("select count(*) from movement_outbox where stock_item_id = ?", id)).isEqualTo(1);

        assertThatThrownBy(() -> orders.reserve("bad-order", id, 3)).isInstanceOf(StockConflictException.class);
        assertThat(stocks.getStockItemById(id).getReserved()).isZero();
        assertThat(db.queryForObject("select count(*) from fulfillment_orders where reference = 'bad-order'", Long.class)).isZero();
        assertThat(count("select count(*) from movement_outbox where stock_item_id = ?", id)).isEqualTo(1);
    }

    private long count(String sql, long id) {
        return db.queryForObject(sql, Long.class, id);
    }
}
