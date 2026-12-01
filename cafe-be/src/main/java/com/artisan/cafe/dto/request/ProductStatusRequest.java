package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.ProductStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductStatusRequest {

    @NotNull(message = "Chọn trạng thái")
    private ProductStatus status;
}
