package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.RecipeAppliesTo;
import com.artisan.cafe.dto.request.OptionRecipeLineRequest;
import com.artisan.cafe.dto.request.OptionScaleRequest;
import com.artisan.cafe.dto.request.OptionValueRecipeRequest;
import com.artisan.cafe.dto.request.RecipeLineRequest;
import com.artisan.cafe.dto.request.VariantRecipeRequest;
import com.artisan.cafe.dto.response.OptionValueRecipeResponse;
import com.artisan.cafe.dto.response.RecipeItemResponse;
import com.artisan.cafe.dto.response.VariantRecipeResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.RecipeMapper;
import com.artisan.cafe.model.OptionValue;
import com.artisan.cafe.model.ProductVariant;
import com.artisan.cafe.model.RecipeItem;
import com.artisan.cafe.repository.OptionValueRepository;
import com.artisan.cafe.repository.ProductAdminReader;
import com.artisan.cafe.repository.ProductAdminReader.IngredientCostRow;
import com.artisan.cafe.repository.ProductAdminReader.OptionRecipeInput;
import com.artisan.cafe.repository.ProductAdminReader.OptionScaleInput;
import com.artisan.cafe.repository.ProductVariantRepository;
import com.artisan.cafe.repository.RecipeItemRepository;
import com.artisan.cafe.service.RecipeService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
public class RecipeServiceImpl implements RecipeService {

    private final ProductVariantRepository variants;
    private final OptionValueRepository optionValues;
    private final RecipeItemRepository recipes;
    private final ProductAdminReader reader;
    private final RecipeMapper mapper;

    @Override
    public VariantRecipeResponse getVariantRecipe(long variantId) {
        ProductVariant variant = variants.findById(variantId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy size món"));
        return buildVariantResponse(variant);
    }

    @Override
    @Transactional
    public VariantRecipeResponse replaceVariantRecipe(long variantId, VariantRecipeRequest request) {
        ProductVariant variant = variants.findById(variantId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy size món"));
        Set<String> uniqueKeys = new HashSet<>();
        Set<Long> ingredientIds = new HashSet<>();
        for (RecipeLineRequest line : request.getItems()) {
            RecipeAppliesTo applies = line.getAppliesTo() == null ? RecipeAppliesTo.ALL : line.getAppliesTo();
            String key = line.getIngredientId() + ":" + applies.name();
            if (!uniqueKeys.add(key)) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Trùng nguyên liệu trên cùng kênh áp dụng");
            }
            ingredientIds.add(line.getIngredientId());
        }
        Map<Long, IngredientCostRow> foundIngredients = reader.findIngredients(ingredientIds);
        if (foundIngredients.size() != ingredientIds.size()) {
            throw new NotFoundException("Không tìm thấy nguyên liệu trong công thức");
        }

        recipes.deleteByVariantId(variantId);
        List<RecipeItem> toSave = new ArrayList<>(request.getItems().size());
        for (RecipeLineRequest line : request.getItems()) {
            RecipeItem item = new RecipeItem();
            item.setVariantId(variantId);
            item.setIngredientId(line.getIngredientId());
            item.setQuantity(line.getQuantity());
            item.setAppliesTo(line.getAppliesTo() == null ? RecipeAppliesTo.ALL : line.getAppliesTo());
            toSave.add(item);
        }
        recipes.saveAllAndFlush(toSave);
        return buildVariantResponse(variant);
    }

    @Override
    public OptionValueRecipeResponse getOptionValueRecipe(long optionValueId) {
        OptionValue value = optionValues.findById(optionValueId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tùy chọn"));
        return buildOptionResponse(value);
    }

    @Override
    @Transactional
    public OptionValueRecipeResponse replaceOptionValueRecipe(long optionValueId, OptionValueRecipeRequest request) {
        OptionValue value = optionValues.findById(optionValueId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tùy chọn"));
        Set<Long> recipeIngs = new HashSet<>();
        Set<Long> allIngs = new HashSet<>();
        List<OptionRecipeInput> recipeInputs = new ArrayList<>();
        for (OptionRecipeLineRequest line : request.getItems()) {
            if (!recipeIngs.add(line.getIngredientId())) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Trùng nguyên liệu trong công thức tùy chọn");
            }
            allIngs.add(line.getIngredientId());
            recipeInputs.add(new OptionRecipeInput(line.getIngredientId(), line.getQuantity()));
        }
        Set<Long> scaleIngs = new HashSet<>();
        List<OptionScaleInput> scaleInputs = new ArrayList<>();
        for (OptionScaleRequest scale : request.getScales()) {
            if (!scaleIngs.add(scale.getIngredientId())) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Trùng nguyên liệu trong tỷ lệ tùy chọn");
            }
            allIngs.add(scale.getIngredientId());
            scaleInputs.add(new OptionScaleInput(scale.getIngredientId(), scale.getPercent()));
        }
        if (reader.findIngredients(allIngs).size() != allIngs.size()) {
            throw new NotFoundException("Không tìm thấy nguyên liệu");
        }
        reader.replaceOptionRecipes(optionValueId, recipeInputs);
        reader.replaceOptionScales(optionValueId, scaleInputs);
        return buildOptionResponse(value);
    }

    private VariantRecipeResponse buildVariantResponse(ProductVariant variant) {
        List<RecipeItem> rows = recipes.findByVariantIdOrderByIdAsc(variant.getId());
        Set<Long> ingIds = new HashSet<>();
        rows.forEach(r -> ingIds.add(r.getIngredientId()));
        Map<Long, IngredientCostRow> ings = reader.findIngredients(ingIds);
        VariantRecipeResponse res = new VariantRecipeResponse();
        res.setVariantId(variant.getId());
        res.setProductId(variant.getProduct().getId());
        res.setProductName(variant.getProduct().getName());
        res.setVariantName(variant.getName());
        res.setPrice(variant.getPrice());
        List<RecipeItemResponse> itemDtos = new ArrayList<>(rows.size());
        long dineInCost = 0;
        long takeawayCost = 0;
        for (RecipeItem r : rows) {
            IngredientCostRow ing = ings.get(r.getIngredientId());
            // Nhân ở độ chính xác gốc; làm tròn HALF_UP từng dòng về VND rồi cộng các dòng áp dụng.
            long lineCost = r.getQuantity().multiply(ing.getLastUnitCost())
                    .setScale(0, RoundingMode.HALF_UP).longValueExact();
            itemDtos.add(mapper.toRecipeItem(r, ing, lineCost));
            if (r.getAppliesTo() != RecipeAppliesTo.TAKEAWAY) {
                dineInCost = Math.addExact(dineInCost, lineCost);
            }
            if (r.getAppliesTo() != RecipeAppliesTo.DINE_IN) {
                takeawayCost = Math.addExact(takeawayCost, lineCost);
            }
        }
        res.setItems(itemDtos);
        res.setDineInCost(dineInCost);
        res.setTakeawayCost(takeawayCost);
        res.setDineInCostPercent(costPercent(dineInCost, variant.getPrice()));
        res.setTakeawayCostPercent(costPercent(takeawayCost, variant.getPrice()));
        res.setDineInGrossProfit(variant.getPrice() - dineInCost);
        res.setTakeawayGrossProfit(variant.getPrice() - takeawayCost);
        return res;
    }

    private static BigDecimal costPercent(long cost, long price) {
        // Một chữ số thập phân HALF_UP; giá bán 0 không có tỷ lệ vốn xác định.
        return price == 0 ? null : BigDecimal.valueOf(cost).movePointRight(2)
                .divide(BigDecimal.valueOf(price), 1, RoundingMode.HALF_UP);
    }

    private OptionValueRecipeResponse buildOptionResponse(OptionValue value) {
        OptionValueRecipeResponse res = new OptionValueRecipeResponse();
        res.setOptionValueId(value.getId());
        res.setOptionValueName(value.getName());
        res.setItems(mapper.toOptionRecipes(reader.findOptionRecipes(value.getId())));
        res.setScales(mapper.toOptionScales(reader.findOptionScales(value.getId())));
        return res;
    }
}
