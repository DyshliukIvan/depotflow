package com.ivandyshliuk.depotflow.inventory;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.persistence.*;

import java.util.List;
import java.util.ArrayList;
import java.time.Instant;

@Entity
@Table(name = "stock_items")
public class StockItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "product_id")
    private Product product;

    @ManyToOne(optional = false)
    @JoinColumn(name = "warehouse_id")
    private Warehouse warehouse;


    @Column(name = "on_hand", nullable = false)
    private int onHand;

    @Column(nullable = false)
    private int reserved;

    @Version
    private int version;

    @OneToMany(mappedBy = "stockItem", cascade = CascadeType.PERSIST)
    @OrderBy("id ASC")
    private List<StockMovement> movements = new ArrayList<>();

    public StockItem(Product newProduct, Warehouse newWarehouse) {
        if (newProduct == null ||  newWarehouse == null) throw new IllegalArgumentException();
        this.onHand = 0;
        this.reserved = 0;
        this.product = newProduct;
        this.warehouse = newWarehouse;

    }

    public Long getId() {
        return id;
    }

    public int getOnHand() {
        return onHand;
    }

    public int getReserved() {
        return reserved;
    }

    public int getAvailable() {
        return onHand - reserved;
    }

    public Warehouse getWarehouse() { return warehouse; }

    public Product getProduct() { return product; }

    public void receive(int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException();
        if (quantity > Integer.MAX_VALUE - onHand) throw new StockConflictException("Stock limit exceeded");
        onHand += quantity;
        addMovement(MovementType.RECEIVE, quantity);
    }

    public void reserve(int quantity) {
        var available = getAvailable();
        if (quantity <= 0) throw new IllegalArgumentException();
        if (quantity > available) throw new StockConflictException("Not enough available stock");
        reserved += quantity;
        addMovement(MovementType.RESERVE, quantity);
    }

    public void release(int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException();
        if (reserved < quantity) throw new StockConflictException("Not enough reserved stock");
        reserved -= quantity;
        addMovement(MovementType.RELEASE, quantity);
    }

    public void ship(int quantity) {
        if (quantity <= 0) throw new IllegalArgumentException();
        if (reserved < quantity || onHand < quantity) throw new StockConflictException("Not enough reserved stock");
        reserved -= quantity;
        onHand -= quantity;
        addMovement(MovementType.SHIP, quantity);
    }

    private void addMovement(MovementType type, int quantity) {
        var movement = new StockMovement(type, quantity, Instant.now());
        movement.attachTo(this);
        movements.add(movement);
    }

    @JsonIgnore
    public List<StockMovement> getMovements() {
        return List.copyOf(movements);
    }

    protected StockItem() {
    }
}
