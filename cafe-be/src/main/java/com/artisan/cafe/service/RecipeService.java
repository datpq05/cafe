package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.OptionValueRecipeRequest;
import com.artisan.cafe.dto.request.VariantRecipeRequest;
import com.artisan.cafe.dto.response.OptionValueRecipeResponse;
import com.artisan.cafe.dto.response.VariantRecipeResponse;

public interface RecipeService {

    VariantRecipeResponse getVariantRecipe(long variantId);

    VariantRecipeResponse replaceVariantRecipe(long variantId, VariantRecipeRequest request);

    OptionValueRecipeResponse getOptionValueRecipe(long optionValueId);

    OptionValueRecipeResponse replaceOptionValueRecipe(long optionValueId, OptionValueRecipeRequest request);
}
