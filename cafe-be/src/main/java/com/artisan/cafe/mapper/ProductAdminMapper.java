package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.AdminProductResponse;
import com.artisan.cafe.dto.response.AdminVariantResponse;
import com.artisan.cafe.dto.response.OptionGroupResponse;
import com.artisan.cafe.dto.response.OptionValueResponse;
import com.artisan.cafe.model.OptionGroup;
import com.artisan.cafe.model.OptionValue;
import com.artisan.cafe.model.Product;
import com.artisan.cafe.model.ProductVariant;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface ProductAdminMapper {

    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "categoryName", source = "category.name")
    @Mapping(target = "variants", ignore = true)
    @Mapping(target = "optionGroupIds", ignore = true)
    AdminProductResponse toProduct(Product product);

    @Mapping(target = "dineInCost", ignore = true)
    @Mapping(target = "takeawayCost", ignore = true)
    @Mapping(target = "dineInCostPercent", ignore = true)
    @Mapping(target = "takeawayCostPercent", ignore = true)
    AdminVariantResponse toVariant(ProductVariant variant);

    OptionGroupResponse toOptionGroup(OptionGroup group);

    List<OptionGroupResponse> toOptionGroups(List<OptionGroup> groups);

    OptionValueResponse toOptionValue(OptionValue value);

    List<OptionValueResponse> toOptionValues(List<OptionValue> values);
}
