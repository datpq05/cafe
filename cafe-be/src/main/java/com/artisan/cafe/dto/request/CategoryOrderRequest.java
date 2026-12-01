package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CategoryOrderRequest {

    @NotEmpty(message = "Danh sách thứ tự danh mục không được trống")
    private List<@NotNull Long> categoryIds;
}
