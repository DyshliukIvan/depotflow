package com.ivandyshliuk.depotflow.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record ReceiveStockRequest(
        @NotNull @Positive Integer quantity
        )
{

}
