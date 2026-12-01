package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderItemRequest {

    @NotNull(message = "Chọn món")
    private Long variantId;

    @NotNull(message = "Nhập số lượng")
    @Min(value = 1, message = "Số lượng tối thiểu là 1")
    @Max(value = 999, message = "Số lượng quá lớn")
    private Integer quantity;

    @Size(max = 500, message = "Ghi chú quá dài")
    private String note;

    @NotNull(message = "Danh sách tùy chọn không hợp lệ")
    @Size(max = 50, message = "Quá nhiều tùy chọn")
    private List<@NotNull(message = "Tùy chọn không hợp lệ") Long> optionValueIds = new ArrayList<>();
}
