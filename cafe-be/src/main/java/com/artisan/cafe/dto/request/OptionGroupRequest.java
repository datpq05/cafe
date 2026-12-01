package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.OptionGroupKind;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OptionGroupRequest {

    @NotBlank(message = "Tên nhóm tùy chọn không được trống")
    @Size(max = 200, message = "Tên nhóm quá dài")
    private String name;

    @NotNull(message = "Cần chọn loại nhóm tùy chọn")
    private OptionGroupKind kind;

    @Min(value = 0, message = "Số chọn tối thiểu không được âm")
    private int minSelect;

    @Min(value = 1, message = "Số chọn tối đa phải ít nhất là 1")
    private int maxSelect = 1;
}
