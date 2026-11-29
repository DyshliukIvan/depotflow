package com.ivandyshliuk.depotflow.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/orders")
public class OrderController {
    private final OrderService orders;

    public OrderController(OrderService orders) {
        this.orders = orders;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public OrderService.Order reserve(@Valid @RequestBody ReserveRequest request) {
        return orders.reserve(request.reference(), request.stockItemId(), request.quantity());
    }

    @GetMapping("/{id}")
    public OrderService.Order get(@PathVariable long id) {
        return orders.get(id);
    }

    @GetMapping
    public OrderService.OrderPage list(@RequestParam(required = false) OrderService.Status status,
                                      @RequestParam(defaultValue = "0") int page,
                                      @RequestParam(defaultValue = "20") int size) {
        return orders.list(status, page, size);
    }

    @PostMapping("/{id}/pick")
    public OrderService.Order pick(@PathVariable long id) {
        return orders.transition(id, OrderService.Status.PICKED);
    }

    @PostMapping("/{id}/cancel")
    public OrderService.Order cancel(@PathVariable long id) {
        return orders.transition(id, OrderService.Status.CANCELLED);
    }

    @PostMapping("/{id}/ship")
    public OrderService.Order ship(@PathVariable long id) {
        return orders.transition(id, OrderService.Status.SHIPPED);
    }

    public record ReserveRequest(@NotBlank @Size(max = 128) String reference,
                                 @NotNull @Positive Long stockItemId,
                                 @NotNull @Positive Integer quantity) {}
}
