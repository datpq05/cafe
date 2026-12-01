package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.CancelRequest;
import com.artisan.cafe.dto.request.MergeOrdersRequest;
import com.artisan.cafe.dto.request.MoveOrderRequest;
import com.artisan.cafe.dto.request.SplitOrderRequest;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.SplitOrderResponse;

/** Tách, gộp, chuyển bàn và hủy có duyệt (D10, D12). */
public interface OrderSplitService {

    /** Tách theo món hoặc một phần số lượng thành đơn con (D10); chia đều hóa đơn thuộc thanh toán. */
    SplitOrderResponse split(long orderId, SplitOrderRequest request);

    /** Gộp đơn {@code fromOrderId} vào đơn này khi cả hai chưa thu (D10); đơn nguồn bị hủy kèm lý do. */
    OrderResponse merge(long orderId, MergeOrdersRequest request);

    OrderResponse move(long orderId, MoveOrderRequest request);

    OrderResponse cancelItem(long orderId, long itemId, CancelRequest request);

    OrderResponse cancelOrder(long orderId, CancelRequest request);
}
