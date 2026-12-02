package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.OrderQuoteRequest;
import com.artisan.cafe.dto.response.OrderQuoteResponse;
import com.artisan.cafe.dto.request.PublicCreateOrderRequest;
import com.artisan.cafe.dto.request.PublicAddItemsRequest;
import com.artisan.cafe.dto.response.PublicOrderResponse;
import com.artisan.cafe.dto.response.PublicQueueResponse;
import com.artisan.cafe.dto.response.PublicTableResponse;
import java.util.UUID;

public interface PublicOrderService {

    OrderQuoteResponse quote(OrderQuoteRequest request);

    PublicTableResponse table(UUID qrToken);

    /** {@code ip} dùng để giới hạn số đơn; đơn đặt qua đây không cần đăng nhập. */
    PublicOrderResponse create(PublicCreateOrderRequest request, String ip);

    /** Mã sai trả 404, không phân biệt đơn có tồn tại hay không. */
    PublicOrderResponse track(UUID guestToken);

    /** Kiểm tra lại mã theo dõi trong giao dịch trước cả khi phát lại kết quả ghi. */
    void requireGuestToken(UUID guestToken);

    /** D03 cho đơn QR: thêm vào đơn, hoặc mở đơn QR mới cùng bàn (trả mã theo dõi mới). Không phải đơn QR thì 404. */
    PublicOrderResponse addItems(UUID guestToken, PublicAddItemsRequest request, String ip);

    PublicQueueResponse queue();
}
