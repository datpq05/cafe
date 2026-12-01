package com.artisan.cafe.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VariantRecipeRequest {

    @NotNull(message = "Danh sách nguyên liệu không được null")
    private List<@Valid @NotNull RecipeLineRequest> items = new ArrayList<>();
}
