package com.artisan.cafe.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

/** {@code itemIds} tách nguyên dòng, {@code parts} tách một phần số lượng của dòng; cần ít nhất một trong hai. */
@Getter
@Setter
public class SplitOrderRequest {

    @Schema(description = "Mã các dòng món tách nguyên dòng")
    @Size(max = 100, message = "Quá nhiều dòng món")
    private List<@NotNull(message = "Dòng món không hợp lệ") Long> itemIds = new ArrayList<>();

    @Schema(description = "Tách một phần số lượng: giảm dòng cũ, thêm dòng mới cùng tùy chọn")
    @Size(max = 100, message = "Quá nhiều dòng món")
    private List<@Valid @NotNull(message = "Dòng món không hợp lệ") SplitPartRequest> parts = new ArrayList<>();
}
