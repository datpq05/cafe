package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MoveOrderRequest {

    @NotNull(message = "Chọn bàn mới")
    private Long tableId;
}
