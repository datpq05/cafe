package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.AddOrderItemsRequest;
import com.artisan.cafe.dto.request.CancelRequest;
import com.artisan.cafe.dto.request.CreateOrderRequest;
import com.artisan.cafe.dto.request.MergeOrdersRequest;
import com.artisan.cafe.dto.request.MoveOrderRequest;
import com.artisan.cafe.dto.request.SplitOrderRequest;
import com.artisan.cafe.dto.request.UpdateOrderItemRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.OrderSummaryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.SplitOrderResponse;
import com.artisan.cafe.service.IdempotencyService;
import com.artisan.cafe.service.OrderService;
import com.artisan.cafe.service.OrderSplitService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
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
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pos/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderService service;
    private final OrderSplitService splitService;
    private final IdempotencyService idempotency;

    /** Bắt buộc header Idempotency-Key. */
    @PostMapping
    @Operation(summary = "Tạo đơn POS; có thể áp mã ưu đãi và đổi điểm ngay khi tạo")
    public ResponseEntity<?> create(IdempotencyRequest key, @Valid @RequestBody CreateOrderRequest request)
            throws Throwable {
        return idempotency.execute(key, service::requireCreate,
                () -> ResponseEntity.status(HttpStatus.CREATED).body(service.create(request)));
    }

    @GetMapping
    @Operation(summary = "Danh sách đơn POS; cần ORDER_CREATE")
    public PageResponse<OrderSummaryResponse> list(@RequestParam(required = false) OrderStatus status,
                                                   @RequestParam(required = false) OrderChannel channel,
                                                   @RequestParam(required = false)
                                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                   @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
                                                   @RequestParam(required = false) String q,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "20") int size) {
        return service.list(status, channel, date, from, to, q, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Chi tiết đơn POS; cần ORDER_CREATE")
    public OrderResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping("/{id}/items")
    @Operation(summary = "Gọi thêm món POS; cần ORDER_CREATE và Idempotency-Key")
    @Parameter(name = "Idempotency-Key", in = ParameterIn.HEADER, required = true, description = "UUID duy nhất cho lần gọi thêm")
    public ResponseEntity<?> addItems(IdempotencyRequest key, @PathVariable long id,
                                      @Valid @RequestBody AddOrderItemsRequest request) throws Throwable {
        return idempotency.execute(key, service::requireCreate,
                () -> ResponseEntity.status(HttpStatus.CREATED).body(service.addItems(id, request)));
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

    @PostMapping("/{id}/items/{itemId}/cancel")
    public OrderResponse cancelItem(@PathVariable long id, @PathVariable long itemId,
                                    @Valid @RequestBody CancelRequest request) {
        return splitService.cancelItem(id, itemId, request);
    }

    @PostMapping("/{id}/cancel")
    public OrderResponse cancel(@PathVariable long id, @Valid @RequestBody CancelRequest request) {
        return splitService.cancelOrder(id, request);
    }

    @PostMapping("/{id}/move")
    public OrderResponse move(@PathVariable long id, @Valid @RequestBody MoveOrderRequest request) {
        return splitService.move(id, request);
    }

    @PostMapping("/{id}/split")
    @Operation(summary = "Tách đơn theo món",
            description = "itemIds tách nguyên dòng; parts[{itemId, quantity}] tách một phần số lượng. Cần ít nhất một trong hai. "
                    + "Chỉ đơn PENDING hoặc CONFIRMED chưa thu, món còn QUEUED.")
    public SplitOrderResponse split(@PathVariable long id, @Valid @RequestBody SplitOrderRequest request) {
        return splitService.split(id, request);
    }

    @PostMapping("/{id}/merge")
    public OrderResponse merge(@PathVariable long id, @Valid @RequestBody MergeOrdersRequest request) {
        return splitService.merge(id, request);
    }
}
