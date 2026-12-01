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
public class PublicAddItemsRequest {

    @NotEmpty(message = "Chưa có món")
    @Size(max = 20, message = "Tối đa 20 dòng món")
    private List<@Valid @NotNull(message = "Dòng món không hợp lệ") OrderItemRequest> items;
}
