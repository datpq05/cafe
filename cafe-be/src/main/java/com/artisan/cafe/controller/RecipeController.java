package com.artisan.cafe.controller;

import com.artisan.cafe.dto.request.OptionValueRecipeRequest;
import com.artisan.cafe.dto.request.VariantRecipeRequest;
import com.artisan.cafe.dto.response.OptionValueRecipeResponse;
import com.artisan.cafe.dto.response.VariantRecipeResponse;
import com.artisan.cafe.service.RecipeService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class RecipeController {

    private final RecipeService service;

    @GetMapping("/variants/{id}/recipe")
    @Operation(summary = "Xem công thức và giá vốn tại chỗ, mang đi")
    public VariantRecipeResponse getVariantRecipe(@PathVariable long id) {
        return service.getVariantRecipe(id);
    }

    @PutMapping("/variants/{id}/recipe")
    @Operation(summary = "Thay công thức và tính lại giá vốn tại chỗ, mang đi")
    public VariantRecipeResponse replaceVariantRecipe(@PathVariable long id,
                                                      @Valid @RequestBody VariantRecipeRequest request) {
        return service.replaceVariantRecipe(id, request);
    }

    @GetMapping("/option-values/{id}/recipe")
    public OptionValueRecipeResponse getOptionValueRecipe(@PathVariable long id) {
        return service.getOptionValueRecipe(id);
    }

    @PutMapping("/option-values/{id}/recipe")
    public OptionValueRecipeResponse replaceOptionValueRecipe(@PathVariable long id,
                                                              @Valid @RequestBody OptionValueRecipeRequest request) {
        return service.replaceOptionValueRecipe(id, request);
    }
}
