package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.RewardKind;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RewardRequest {

    @NotBlank
    private String name;
    @NotNull
    private RewardKind kind;
    @Positive
    private long pointsCost;
    private Long value;
    @Positive
    private int validDays = 30;
    private Boolean active;
}
