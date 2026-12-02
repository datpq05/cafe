package com.artisan.cafe.dto.request;

import com.fasterxml.jackson.annotation.JsonSetter;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.JsonNode;

@Getter
@Setter
public class SubmitAdvanceRequest {

    @Positive
    @Setter(AccessLevel.NONE)
    private long amount;
    @NotBlank
    @Size(max = 500)
    private String reason;

    @JsonSetter("amount")
    public void readAmount(JsonNode value) {
        if (value == null || !value.isIntegralNumber() || !value.canConvertToLong()) {
            throw new IllegalArgumentException("Số tiền phải là số nguyên VND");
        }
        amount = value.asLong();
    }
}
