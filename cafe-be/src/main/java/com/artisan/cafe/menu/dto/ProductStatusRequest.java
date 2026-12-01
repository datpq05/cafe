package com.artisan.cafe.menu.dto;

import com.artisan.cafe.menu.ProductStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductStatusRequest {

    @NotNull(message = "Chọn trạng thái")
    private ProductStatus status;
}
