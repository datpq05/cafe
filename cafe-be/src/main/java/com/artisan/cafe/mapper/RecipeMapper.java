package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.OptionRecipeItemResponse;
import com.artisan.cafe.dto.response.OptionScaleResponse;
import com.artisan.cafe.dto.response.RecipeItemResponse;
import com.artisan.cafe.model.RecipeItem;
import com.artisan.cafe.repository.ProductAdminReader.IngredientCostRow;
import com.artisan.cafe.repository.ProductAdminReader.OptionRecipeRow;
import com.artisan.cafe.repository.ProductAdminReader.OptionScaleRow;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface RecipeMapper {

    @Mapping(target = "id", source = "item.id")
    @Mapping(target = "ingredientCode", source = "ingredient.code")
    @Mapping(target = "ingredientName", source = "ingredient.name")
    RecipeItemResponse toRecipeItem(RecipeItem item, IngredientCostRow ingredient, long lineCost);

    OptionRecipeItemResponse toOptionRecipe(OptionRecipeRow row);

    List<OptionRecipeItemResponse> toOptionRecipes(List<OptionRecipeRow> rows);

    OptionScaleResponse toOptionScale(OptionScaleRow row);

    List<OptionScaleResponse> toOptionScales(List<OptionScaleRow> rows);
}
