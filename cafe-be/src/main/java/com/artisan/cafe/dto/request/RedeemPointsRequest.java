package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Positive;
import com.fasterxml.jackson.annotation.JsonSetter;
import lombok.Getter;
import lombok.Setter;
import tools.jackson.databind.JsonNode;

@Getter
@Setter
public class RedeemPointsRequest {

    @Positive
    private long points;

    @JsonSetter("points")
    public void readPoints(JsonNode value) {
        Long parsed = JsonInteger.nullable(value);
        if (parsed == null) {
            throw new IllegalArgumentException("Điểm phải là số nguyên");
        }
        points = parsed;
    }
}
