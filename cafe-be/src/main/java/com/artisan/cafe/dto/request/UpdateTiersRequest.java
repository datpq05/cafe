package com.artisan.cafe.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateTiersRequest {

    @NotEmpty
    private List<@Valid TierItemRequest> tiers;

    @Getter
    @Setter
    public static class TierItemRequest {
        @NotBlank
        private String code;
        @NotBlank
        private String name;
        @Min(0)
        private long minSpent;
        @Min(0)
        @Max(100)
        private int discountPercent;
    }
}
