package com.artisan.cafe.menu;

import com.artisan.cafe.menu.dto.CategoryResponse;
import com.artisan.cafe.menu.dto.ProductResponse;
import com.artisan.cafe.menu.dto.VariantResponse;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.Named;

@Mapper
public interface MenuMapper {

    CategoryResponse toCategory(Category category);

    List<CategoryResponse> toCategories(List<Category> categories);

    @Mapping(target = "categoryId", source = "category.id")
    @Mapping(target = "categoryName", source = "category.name")
    @Mapping(target = "variants", source = "variants", qualifiedByName = "activeVariants")
    ProductResponse toProduct(Product product);

    List<ProductResponse> toProducts(List<Product> products);

    VariantResponse toVariant(ProductVariant variant);

    @Named("activeVariants")
    default List<VariantResponse> activeVariants(List<ProductVariant> variants) {
        return variants.stream().filter(ProductVariant::isActive).map(this::toVariant).toList();
    }
}
