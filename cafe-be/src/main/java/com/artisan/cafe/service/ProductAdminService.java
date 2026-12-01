package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.ProductStatus;
import com.artisan.cafe.dto.request.CategoryOrderRequest;
import com.artisan.cafe.dto.request.CategoryRequest;
import com.artisan.cafe.dto.request.OptionGroupRequest;
import com.artisan.cafe.dto.request.OptionValueRequest;
import com.artisan.cafe.dto.request.ProductAdminRequest;
import com.artisan.cafe.dto.response.AdminProductResponse;
import com.artisan.cafe.dto.response.CategoryResponse;
import com.artisan.cafe.dto.response.OptionGroupResponse;
import com.artisan.cafe.dto.response.OptionValueResponse;
import com.artisan.cafe.dto.response.PageResponse;
import java.util.List;

public interface ProductAdminService {

    List<CategoryResponse> listCategories();

    CategoryResponse createCategory(CategoryRequest request);

    CategoryResponse updateCategory(long id, CategoryRequest request);

    List<CategoryResponse> reorderCategories(CategoryOrderRequest request);

    PageResponse<AdminProductResponse> listProducts(ProductStatus status, Long categoryId, String q, int page, int size);

    AdminProductResponse getProduct(long id);

    AdminProductResponse createProduct(ProductAdminRequest request);

    AdminProductResponse updateProduct(long id, ProductAdminRequest request);

    AdminProductResponse duplicateProduct(long id);

    void deleteProduct(long id);

    List<OptionGroupResponse> listOptionGroups();

    OptionGroupResponse createOptionGroup(OptionGroupRequest request);

    OptionGroupResponse updateOptionGroup(long id, OptionGroupRequest request);

    List<OptionValueResponse> listOptionValues(Long groupId);

    OptionValueResponse createOptionValue(OptionValueRequest request);

    OptionValueResponse updateOptionValue(long id, OptionValueRequest request);
}
