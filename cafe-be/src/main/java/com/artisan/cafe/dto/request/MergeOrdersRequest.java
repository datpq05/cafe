package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MergeOrdersRequest {

    @NotNull(message = "Chọn đơn cần gộp")
    private Long fromOrderId;
}
