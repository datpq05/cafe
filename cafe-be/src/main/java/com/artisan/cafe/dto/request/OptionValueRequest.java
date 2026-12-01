package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OptionValueRequest {

    @NotNull(message = "Cần chọn nhóm tùy chọn")
    private Long groupId;

    @NotBlank(message = "Tên giá trị tùy chọn không được trống")
    @Size(max = 200, message = "Tên tùy chọn quá dài")
    private String name;

    @Min(value = 0, message = "Giá thêm không được âm")
    private long price;

    private boolean isDefault;
    private Boolean available = Boolean.TRUE;
    private int displayOrder;
}
