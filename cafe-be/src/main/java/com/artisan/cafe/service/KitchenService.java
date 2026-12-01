package com.artisan.cafe.service;

import com.artisan.cafe.dto.response.KitchenOrderResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import java.util.List;

public interface KitchenService {

    /** Bắt đầu pha cả đơn (D04): mọi món chưa pha vào PREPARING, kho trừ do trigger. */
    OrderResponse start(long orderId);

    OrderResponse ready(long orderId);

    /** Bắt đầu riêng một món gọi thêm khi đơn đang pha. */
    OrderResponse startItem(long orderId, long itemId);

    /** Quầy chỉ để lọc xem (D04). Đơn quá giờ đứng đầu. */
    List<KitchenOrderResponse> queue(String station);
}
