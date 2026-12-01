package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OptionValueRecipeResponse {

    private long optionValueId;
    private String optionValueName;
    private List<OptionRecipeItemResponse> items;
    private List<OptionScaleResponse> scales;
}
