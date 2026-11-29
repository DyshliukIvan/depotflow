CREATE TABLE movement_outbox (
    event_id BIGINT PRIMARY KEY REFERENCES stock_movements(id),
    stock_item_id BIGINT NOT NULL,
    payload JSONB NOT NULL,
    published_at TIMESTAMPTZ
);
CREATE INDEX idx_pending_movement_events ON movement_outbox(event_id) WHERE published_at IS NULL;

CREATE FUNCTION enqueue_movement() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO movement_outbox (event_id, stock_item_id, payload)
        VALUES (NEW.id, NEW.stock_item_id, jsonb_build_object(
            'id', NEW.id, 'stockItemId', NEW.stock_item_id, 'type', NEW.type, 'quantity', NEW.quantity));
    RETURN NEW;
END;
$$;
CREATE TRIGGER enqueue_movement_after_insert
    AFTER INSERT ON stock_movements FOR EACH ROW EXECUTE FUNCTION enqueue_movement();

INSERT INTO movement_outbox (event_id, stock_item_id, payload)
SELECT id, stock_item_id, jsonb_build_object('id', id, 'stockItemId', stock_item_id, 'type', type, 'quantity', quantity)
FROM stock_movements;

CREATE TABLE processed_movement_events (event_id BIGINT PRIMARY KEY);
CREATE TABLE movement_totals (
    stock_item_id BIGINT NOT NULL REFERENCES stock_items(id),
    type VARCHAR(32) NOT NULL,
    total_quantity BIGINT NOT NULL,
    PRIMARY KEY (stock_item_id, type)
);
