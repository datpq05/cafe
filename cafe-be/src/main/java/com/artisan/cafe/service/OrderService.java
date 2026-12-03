package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.dto.request.AddOrderItemsRequest;
import com.artisan.cafe.dto.request.CreateOrderRequest;
import com.artisan.cafe.dto.request.UpdateOrderItemRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.OrderSummaryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import java.time.LocalDate;

public interface OrderService {

    /** Bước kiểm quyền tạo đơn, dùng lại cho idempotency ở lần đầu và khi phát lại. */
    void requireCreate();

    OrderResponse create(CreateOrderRequest request);

    PageResponse<OrderSummaryResponse> list(OrderStatus status, OrderChannel channel, LocalDate date, LocalDate from, LocalDate to, String keyword,
                                            int page, int size);

    OrderResponse get(long id);

    /** Chỉ dùng nội bộ cho kết quả cập nhật pha chế; không ánh xạ endpoint đọc POS. */
    OrderResponse getForKitchen(long id);

    /** Gọi thêm món (D03): vào chính đơn nếu còn sửa được, ngược lại tạo đơn mới cùng bàn trỏ về đơn cũ. */
    OrderResponse addItems(long orderId, AddOrderItemsRequest request);

    OrderResponse updateItem(long orderId, long itemId, UpdateOrderItemRequest request);

    OrderResponse removeItem(long orderId, long itemId);

    OrderResponse confirm(long orderId);

    OrderResponse complete(long orderId);
}
