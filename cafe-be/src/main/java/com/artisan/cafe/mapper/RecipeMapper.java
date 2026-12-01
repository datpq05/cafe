package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.OptionRecipeItemResponse;
import com.artisan.cafe.dto.response.OptionScaleResponse;
import com.artisan.cafe.repository.ProductAdminReader.OptionRecipeRow;
import com.artisan.cafe.repository.ProductAdminReader.OptionScaleRow;
import java.util.List;
import org.mapstruct.Mapper;

@Mapper
public interface RecipeMapper {

    OptionRecipeItemResponse toOptionRecipe(OptionRecipeRow row);

    List<OptionRecipeItemResponse> toOptionRecipes(List<OptionRecipeRow> rows);

    OptionScaleResponse toOptionScale(OptionScaleRow row);

    List<OptionScaleResponse> toOptionScales(List<OptionScaleRow> rows);
}
