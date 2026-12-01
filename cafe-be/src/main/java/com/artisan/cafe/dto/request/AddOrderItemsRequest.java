package com.artisan.cafe.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AddOrderItemsRequest {

    @NotEmpty(message = "Chưa có món để thêm")
    @Size(max = 100, message = "Quá nhiều dòng món")
    private List<@Valid @NotNull(message = "Dòng món không hợp lệ") OrderItemRequest> items;
}
