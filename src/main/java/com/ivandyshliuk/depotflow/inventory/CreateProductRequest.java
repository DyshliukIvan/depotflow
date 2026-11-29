package com.ivandyshliuk.depotflow.inventory;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CreateProductRequest(
        @NotBlank(message = "must not be blank") @Size(max = 64) String sku,
        @NotBlank String name
) {
}
