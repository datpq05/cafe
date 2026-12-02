package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.OrderChannel;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.JsonNode;

@Getter
@Setter
public class PublicCreateOrderRequest {

    @NotNull(message = "Chọn kênh bán")
    private OrderChannel channel;
    private UUID qrToken;
    private OffsetDateTime pickupAt;
    @Size(max = 100)
    private String cupName;
    @Size(max = 200, message = "Tên khách quá dài")
    private String guestName;
    @Size(max = 30, message = "Số điện thoại quá dài")
    private String guestPhone;
    @Size(max = 500, message = "Ghi chú quá dài")
    private String note;
    /** Tổng khách đang thấy; khác tổng trong database thì báo giá đã đổi. */
    @PositiveOrZero(message = "Tổng tiền không hợp lệ")
    private Long expectedTotal;
    @Size(max = 100)
    private String promotionCode;
    @Positive
    private Long points;

    @NotEmpty(message = "Đơn chưa có món")
    @Size(max = 20, message = "Tối đa 20 dòng món")
    private List<@Valid @NotNull(message = "Dòng món không hợp lệ") OrderItemRequest> items;

    @JsonSetter("points")
    public void readPoints(JsonNode value) {
        points = JsonInteger.nullable(value);
    }

    @JsonSetter("expectedTotal")
    public void readExpectedTotal(JsonNode value) {
        expectedTotal = JsonInteger.nullable(value);
    }
}
