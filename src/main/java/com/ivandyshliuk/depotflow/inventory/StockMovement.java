package com.ivandyshliuk.depotflow.inventory;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "stock_movements")
public class StockMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    private MovementType type;
    private int quantity;
    @Column(name = "occurred_at")
    private Instant occurredAt;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "stock_item_id", nullable = false)
    private StockItem stockItem;

    protected StockMovement() {}

    public StockMovement(MovementType newType, int newQuantity, Instant newOccurredAt) {
        if (newType == null || newQuantity <= 0 || newOccurredAt == null) throw new IllegalArgumentException();
        this.type = newType;
        this.quantity = newQuantity;
        this.occurredAt = newOccurredAt;
    }

    void attachTo(StockItem stockItem) {
        this.stockItem = stockItem;
    }

    public Long getId() {
        return id;
    }

    public MovementType getType() {
        return type;
    }

    public int getQuantity() {
        return quantity;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }
}
