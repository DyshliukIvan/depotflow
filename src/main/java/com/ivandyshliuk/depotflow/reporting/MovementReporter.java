package com.ivandyshliuk.depotflow.reporting;

import com.ivandyshliuk.depotflow.inventory.MovementType;
import org.apache.kafka.clients.admin.NewTopic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.util.backoff.FixedBackOff;
import tools.jackson.databind.ObjectMapper;

import java.util.concurrent.TimeUnit;

@Service
@ConditionalOnProperty(name = "depotflow.reporting.enabled", havingValue = "true")
class MovementReporter {
    static final String TOPIC = "depotflow.stock-movements.v1";
    private static final Logger log = LoggerFactory.getLogger(MovementReporter.class);
    private final JdbcTemplate jdbc;
    private final TransactionTemplate transaction;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper mapper;

    MovementReporter(JdbcTemplate jdbc, TransactionTemplate transaction,
                     KafkaTemplate<String, String> kafka, ObjectMapper mapper) {
        this.jdbc = jdbc;
        this.transaction = transaction;
        this.kafka = kafka;
        this.mapper = mapper;
    }

    @Scheduled(fixedDelay = 1000)
    void publishPending() {
        for (int i = 0; i < 20; i++) {
            try {
                if (!Boolean.TRUE.equals(transaction.execute(ignored -> publishOne()))) return;
            } catch (RuntimeException failure) {
                log.warn("Movement outbox publish failed; event stays pending", failure);
                return;
            }
        }
    }

    private boolean publishOne() {
        var events = jdbc.query("""
                select event_id, stock_item_id, payload::text from movement_outbox
                where published_at is null order by event_id limit 1 for update skip locked
                """, (rs, n) -> new Pending(rs.getLong(1), rs.getLong(2), rs.getString(3)));
        if (events.isEmpty()) return false;
        var event = events.getFirst();
        try {
            kafka.send(TOPIC, Long.toString(event.stockItemId()), event.payload()).get(5, TimeUnit.SECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Outbox publisher interrupted", interrupted);
        } catch (Exception failure) {
            throw new IllegalStateException("Kafka did not acknowledge movement publication", failure);
        }
        jdbc.update("update movement_outbox set published_at = now() where event_id = ?", event.id());
        return true;
    }

    @KafkaListener(topics = TOPIC, groupId = "depotflow-reporting-v1")
    public void consume(String payload) {
        var event = mapper.readValue(payload, MovementEvent.class);
        transaction.executeWithoutResult(ignored -> {
            int inserted = jdbc.update("""
                    insert into processed_movement_events(event_id) values (?) on conflict do nothing
                    """, event.id());
            if (inserted == 0) return;
            jdbc.update("""
                    insert into movement_totals(stock_item_id, type, total_quantity) values (?, ?, ?)
                    on conflict (stock_item_id, type) do update
                    set total_quantity = movement_totals.total_quantity + excluded.total_quantity
                    """, event.stockItemId(), event.type().name(), event.quantity());
        });
    }

    private record Pending(long id, long stockItemId, String payload) {}
    record MovementEvent(long id, long stockItemId, MovementType type, int quantity) {}
}

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "depotflow.reporting.enabled", havingValue = "true")
class ReportingConfiguration {
    @Bean
    NewTopic movementTopic() {
        return TopicBuilder.name(MovementReporter.TOPIC).partitions(1).replicas(1).build();
    }

    @Bean
    DefaultErrorHandler reportingErrorHandler() {
        return new DefaultErrorHandler(new FixedBackOff(2000, FixedBackOff.UNLIMITED_ATTEMPTS));
    }
}
