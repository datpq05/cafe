package com.artisan.cafe.mapper;

import com.artisan.cafe.common.enums.ProductStatus;
import com.artisan.cafe.dto.response.CategoryResponse;
import com.artisan.cafe.dto.response.ProductResponse;
import com.artisan.cafe.dto.response.VariantResponse;
import com.artisan.cafe.model.Category;
import com.artisan.cafe.model.Product;
import com.artisan.cafe.model.ProductVariant;
import java.util.List;
import org.mapstruct.AfterMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.Named;

@Mapper
public interface MenuMapper {

    CategoryResponse toCategory(Category category);

    List<CategoryResponse> toCategories(List<Category> categories);

    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "categoryName", source = "category.name")
    @Mapping(target = "variants", source = "variants", qualifiedByName = "activeVariants")
    @Mapping(target = "availableForSale", ignore = true)
    @Mapping(target = "optionGroups", ignore = true)
    ProductResponse toProduct(Product product);

    @AfterMapping
    default void setAvailability(Product product, @MappingTarget ProductResponse response) {
        response.setAvailableForSale(product.getStatus() == ProductStatus.ACTIVE
                && product.isSaleWindowOpen() && (product.isSellDineIn() || product.isSellTakeaway())
                && !response.getVariants().isEmpty());
    }

    List<ProductResponse> toProducts(List<Product> products);

    VariantResponse toVariant(ProductVariant variant);

    @Named("activeVariants")
    default List<VariantResponse> activeVariants(List<ProductVariant> variants) {
        return variants.stream().filter(ProductVariant::isActive).map(this::toVariant).toList();
    }
}
