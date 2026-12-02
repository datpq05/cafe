package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.IdempotencyRequest;
import com.artisan.cafe.dto.request.OrderQuoteRequest;
import com.artisan.cafe.dto.request.PublicAddItemsRequest;
import com.artisan.cafe.dto.request.PublicCreateOrderRequest;
import com.artisan.cafe.dto.response.PublicOrderResponse;
import com.artisan.cafe.dto.response.OrderQuoteResponse;
import com.artisan.cafe.dto.response.PublicQueueResponse;
import com.artisan.cafe.dto.response.PublicTableResponse;
import com.artisan.cafe.service.IdempotencyService;
import com.artisan.cafe.service.PublicOrderService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/public")
@RequiredArgsConstructor
public class PublicOrderController {

    private final PublicOrderService service;
    private final IdempotencyService idempotency;

    @PostMapping("/quote")
    @Operation(summary = "Báo giá giỏ món trước khi tạo đơn",
            description = "Công khai. Gửi JWT khách để đổi điểm, hoặc JWT có ORDER_CREATE khi pos=true.")
    @SecurityRequirements
    public OrderQuoteResponse quote(@Valid @RequestBody OrderQuoteRequest request) {
        return service.quote(request);
    }

    @GetMapping("/tables/{qrToken}")
    public PublicTableResponse table(@PathVariable UUID qrToken) {
        return service.table(qrToken);
    }

    /** Bắt buộc header Idempotency-Key; khách ẩn danh được xác định bằng IP. */
    @PostMapping("/orders")
    @Operation(summary = "Tạo đơn web/QR; có thể áp mã ưu đãi và đổi điểm ngay khi tạo")
    public ResponseEntity<?> create(IdempotencyRequest key, HttpServletRequest http,
                                    @Valid @RequestBody PublicCreateOrderRequest request) throws Throwable {
        return idempotency.execute(key, () -> { },
                () -> ResponseEntity.status(HttpStatus.CREATED).body(service.create(request, http.getRemoteAddr())));
    }

    @GetMapping("/orders/{guestToken}")
    public PublicOrderResponse track(@PathVariable UUID guestToken) {
        return service.track(guestToken);
    }

    /** Bắt buộc Idempotency-Key. Đơn đã trả hoặc READY thì tạo đơn mới, trả mã theo dõi mới. */
    @PostMapping("/orders/{guestToken}/items")
    public ResponseEntity<?> addItems(IdempotencyRequest key, HttpServletRequest http, @PathVariable UUID guestToken,
                                      @Valid @RequestBody PublicAddItemsRequest request) throws Throwable {
        return idempotency.execute(key, () -> service.requireGuestToken(guestToken),
                () -> ResponseEntity.status(HttpStatus.CREATED)
                        .body(service.addItems(guestToken, request, http.getRemoteAddr())));
    }

    @GetMapping("/queue")
    @Operation(summary = "Số chờ và tên món rút gọn của các số đang mời")
    public PublicQueueResponse queue() {
        return service.queue();
    }
}
