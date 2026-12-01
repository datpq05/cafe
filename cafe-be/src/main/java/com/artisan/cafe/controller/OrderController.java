package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.AddOrderItemsRequest;
import com.artisan.cafe.dto.request.CreateOrderRequest;
import com.artisan.cafe.dto.request.UpdateOrderItemRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.OrderSummaryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.service.IdempotencyService;
import com.artisan.cafe.service.OrderService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pos/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService service;
    private final IdempotencyService idempotency;

    /** Bắt buộc header Idempotency-Key. */
    @PostMapping
    public ResponseEntity<?> create(IdempotencyRequest key, @Valid @RequestBody CreateOrderRequest request)
            throws Throwable {
        return idempotency.execute(key, service::requireCreate,
                () -> ResponseEntity.status(HttpStatus.CREATED).body(service.create(request)));
    }

    @GetMapping
    public PageResponse<OrderSummaryResponse> list(@RequestParam(required = false) OrderStatus status,
                                                   @RequestParam(required = false) OrderChannel channel,
                                                   @RequestParam(required = false)
                                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                   @RequestParam(required = false) String q,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return service.list(status, channel, date, q, page, size);
    }

    @GetMapping("/{id}")
    public OrderResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/items")
    @ResponseStatus(HttpStatus.CREATED)
    public OrderResponse addItems(@PathVariable long id, @Valid @RequestBody AddOrderItemsRequest request) {
        return service.addItems(id, request);
    }

    @PatchMapping("/{id}/items/{itemId}")
    public OrderResponse updateItem(@PathVariable long id, @PathVariable long itemId,
                                    @Valid @RequestBody UpdateOrderItemRequest request) {
        return service.updateItem(id, itemId, request);
    }

    @DeleteMapping("/{id}/items/{itemId}")
    public OrderResponse removeItem(@PathVariable long id, @PathVariable long itemId) {
        return service.removeItem(id, itemId);
    }

    @PostMapping("/{id}/confirm")
    public OrderResponse confirm(@PathVariable long id) {
        return service.confirm(id);
    }

    @PostMapping("/{id}/complete")
    public OrderResponse complete(@PathVariable long id) {
        return service.complete(id);
    }
}
