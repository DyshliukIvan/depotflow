package com.ivandyshliuk.depotflow.reporting;

import com.ivandyshliuk.depotflow.inventory.StockItemService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import tools.jackson.databind.ObjectMapper;

import java.time.Duration;
import java.util.List;

@RestController
@RequestMapping("/api/reports")
@ConditionalOnProperty(name = "depotflow.reporting.enabled", havingValue = "true")
class ReportController {
    private final StockItemService stock;
    private final JdbcTemplate jdbc;
    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    ReportController(StockItemService stock, JdbcTemplate jdbc, StringRedisTemplate redis, ObjectMapper mapper) {
        this.stock = stock;
        this.jdbc = jdbc;
        this.redis = redis;
        this.mapper = mapper;
    }

    @GetMapping("/stock-items/{id}/movement-totals")
    Report totals(@PathVariable long id) {
        stock.getStockItemById(id);
        String key = "depotflow:v1:movement-totals:" + id;
        try {
            var cached = redis.opsForValue().get(key);
            if (cached != null) return mapper.readValue(cached, Report.class);
        } catch (DataAccessException unavailable) {
            // PostgreSQL is authoritative for this projection; Redis is optional.
        }
        var result = new Report(id, jdbc.query("""
                select type, total_quantity from movement_totals where stock_item_id = ? order by type
                """, (rs, n) -> new Total(rs.getString(1), rs.getLong(2)), id));
        try {
            redis.opsForValue().set(key, mapper.writeValueAsString(result), Duration.ofSeconds(5));
        } catch (DataAccessException unavailable) {
            // Return the report even if the cache cannot be reached.
        }
        return result;
    }

    record Report(long stockItemId, List<Total> totals) {}
    record Total(String type, long quantity) {}
}
