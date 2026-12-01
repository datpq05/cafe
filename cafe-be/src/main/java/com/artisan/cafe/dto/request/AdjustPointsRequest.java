package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdjustPointsRequest {

    @NotNull
    private Long points;
    @NotBlank(message = "Điều chỉnh điểm bắt buộc có lý do")
    private String reason;
}
