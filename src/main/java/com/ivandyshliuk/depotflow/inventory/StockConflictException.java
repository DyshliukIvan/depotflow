package com.ivandyshliuk.depotflow.inventory;

public class StockConflictException extends IllegalStateException {
    public StockConflictException(String message) {
        super(message);
    }
}
