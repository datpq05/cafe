package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PromotionActiveRequest {

    @NotNull(message = "Cần chọn trạng thái kích hoạt")
    private Boolean active;
}
