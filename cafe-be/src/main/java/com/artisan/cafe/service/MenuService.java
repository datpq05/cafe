package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.ProductStatus;
import com.artisan.cafe.dto.response.CategoryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ProductResponse;
import java.util.List;

public interface MenuService {

    List<CategoryResponse> categories();

    PageResponse<ProductResponse> products(Long categoryId, String keyword, int page, int size);

    ProductResponse product(long id);

    ProductResponse changeStatus(long id, ProductStatus status);
}
