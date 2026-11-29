package com.ivandyshliuk.depotflow.inventory;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;

@Service
public class OrderService {
    private static final RowMapper<Order> MAPPER = (rs, row) -> new Order(
            rs.getLong("id"), rs.getString("reference"), rs.getLong("stock_item_id"),
            rs.getInt("quantity"), Status.valueOf(rs.getString("status")),
            rs.getObject("created_at", OffsetDateTime.class), rs.getObject("updated_at", OffsetDateTime.class));

    private final JdbcTemplate jdbc;
    private final StockItemService stock;

    public OrderService(JdbcTemplate jdbc, StockItemService stock) {
        this.jdbc = jdbc;
        this.stock = stock;
    }

    @Transactional
    public Order reserve(String reference, long stockItemId, int quantity) {
        var item = stock.lockStockItem(stockItemId);
        var existing = jdbc.query("select * from fulfillment_orders where reference = ?", MAPPER, reference);
        if (!existing.isEmpty()) {
            var order = existing.getFirst();
            if (order.stockItemId() != stockItemId || order.quantity() != quantity) {
                throw new StockConflictException("Order reference was used with different stock or quantity");
            }
            return order;
        }
        item.reserve(quantity);
        try {
            return jdbc.queryForObject("""
                    insert into fulfillment_orders (reference, stock_item_id, quantity, status, created_at, updated_at)
                    values (?, ?, ?, 'RESERVED', now(), now()) returning *
                    """, MAPPER, reference, stockItemId, quantity);
        } catch (DuplicateKeyException duplicate) {
            throw new StockConflictException("Order reference already exists");
        }
    }

    public Order get(long id) {
        return find(id, false);
    }

    public OrderPage list(Status status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw new IllegalArgumentException("Invalid page or size");
        long offset = (long) page * size;
        var orders = status == null
                ? jdbc.query("select * from fulfillment_orders order by id desc limit ? offset ?", MAPPER, size + 1, offset)
                : jdbc.query("select * from fulfillment_orders where status = ? order by id desc limit ? offset ?",
                             MAPPER, status.name(), size + 1, offset);
        boolean hasNext = orders.size() > size;
        return new OrderPage(hasNext ? List.copyOf(orders.subList(0, size)) : List.copyOf(orders), page, hasNext);
    }

    @Transactional
    public Order transition(long id, Status target) {
        Order order = find(id, true);
        if (order.status() == target) return order;

        boolean allowed = switch (target) {
            case PICKED -> order.status() == Status.RESERVED;
            case CANCELLED -> order.status() == Status.RESERVED || order.status() == Status.PICKED;
            case SHIPPED -> order.status() == Status.PICKED;
            case RESERVED -> false;
        };
        if (!allowed) throw new StockConflictException("Cannot move order from " + order.status() + " to " + target);

        if (target == Status.CANCELLED) stock.lockStockItem(order.stockItemId()).release(order.quantity());
        if (target == Status.SHIPPED) stock.lockStockItem(order.stockItemId()).ship(order.quantity());

        return jdbc.queryForObject("""
                update fulfillment_orders set status = ?, updated_at = now() where id = ? returning *
                """, MAPPER, target.name(), id);
    }

    private Order find(long id, boolean lock) {
        var rows = jdbc.query("select * from fulfillment_orders where id = ?" + (lock ? " for update" : ""), MAPPER, id);
        return rows.stream().findFirst().orElseThrow(() -> new ResourceNotFoundException("Order " + id + " was not found"));
    }

    public enum Status { RESERVED, PICKED, CANCELLED, SHIPPED }

    public record Order(long id, String reference, long stockItemId, int quantity, Status status,
                        OffsetDateTime createdAt, OffsetDateTime updatedAt) {}

    public record OrderPage(List<Order> items, int page, boolean hasNext) {}
}
