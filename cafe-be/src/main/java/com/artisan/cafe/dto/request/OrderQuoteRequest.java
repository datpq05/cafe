package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.OrderChannel;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderQuoteRequest {

    @NotNull
    private OrderChannel channel = OrderChannel.TAKEAWAY;
    private boolean pos;
    @Positive
    private Long customerId;
    @Size(max = 100)
    private String promotionCode;
    @Positive
    private Long points;

    @NotEmpty
    @Size(max = 100)
    private List<@Valid @NotNull OrderItemRequest> items;
}
