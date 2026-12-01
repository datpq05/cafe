package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.PublicCreateOrderRequest;
import com.artisan.cafe.dto.response.PublicOrderResponse;
import com.artisan.cafe.dto.response.PublicTableResponse;
import java.util.UUID;

public interface PublicOrderService {

    PublicTableResponse table(UUID qrToken);

    /** {@code ip} dùng để giới hạn số đơn; đơn đặt qua đây không cần đăng nhập. */
    PublicOrderResponse create(PublicCreateOrderRequest request, String ip);

    /** Mã sai trả 404, không phân biệt đơn có tồn tại hay không. */
    PublicOrderResponse track(UUID guestToken);
}
