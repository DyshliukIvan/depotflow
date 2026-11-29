package com.ivandyshliuk.depotflow.inventory;

import jakarta.validation.constraints.NotNull;

public record CreateStockItemRequest (
    @NotNull Long productId,
    @NotNull Long warehouseId
) {

}
