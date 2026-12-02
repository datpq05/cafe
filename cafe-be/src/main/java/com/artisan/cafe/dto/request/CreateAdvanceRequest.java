package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.CashFund;
import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.JsonNode;

@Getter
@Setter
public class CreateAdvanceRequest {

    @NotNull
    private CashFund fund;
    @Positive
    private long amount;
    private Long cashShiftId;
    private String register;
    @NotBlank
    private String note;

    @JsonSetter("amount")
    public void readAmount(JsonNode value) {
        Long parsed = JsonInteger.nullable(value);
        if (parsed == null) {
            throw new IllegalArgumentException("Số tiền phải là số nguyên VND");
        }
        amount = parsed;
    }
}
