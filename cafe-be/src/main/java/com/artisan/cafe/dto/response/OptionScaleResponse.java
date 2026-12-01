package com.artisan.cafe.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class OptionScaleResponse {

    private long ingredientId;
    private String ingredientCode;
    private String ingredientName;
    private String unit;
    private int percent;
}
