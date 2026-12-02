package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.ProductStatus;
import com.artisan.cafe.dto.response.CategoryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ProductResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.MenuMapper;
import com.artisan.cafe.model.Product;
import com.artisan.cafe.repository.CategoryRepository;
import com.artisan.cafe.repository.OrderCatalogReader;
import com.artisan.cafe.repository.ProductRepository;
import com.artisan.cafe.repository.ProductVariantRepository;
import com.artisan.cafe.service.MenuService;
import java.util.List;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MenuServiceImpl implements MenuService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final OrderCatalogReader catalog;
    private final MenuMapper mapper;

    @Override
    public List<CategoryResponse> categories() {
        return mapper.toCategories(categories.findByActiveTrueOrderByDisplayOrder());
    }

    @Override
    public PageResponse<ProductResponse> products(Long categoryId, String keyword, int page, int size) {
        String escaped = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT)
                .replace("!", "!!").replace("%", "!%").replace("_", "!_");
        Page<Product> found = products.findForMenu(categoryId == null ? 0 : categoryId, "%" + escaped + "%",
                PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE)));
        List<ProductResponse> result = mapper.toProducts(found.getContent());
        var groups = catalog.optionGroups(result.stream().map(ProductResponse::getId).toList());
        result.forEach(product -> product.setOptionGroups(groups.getOrDefault(product.getId(), List.of())));
        return new PageResponse<>(found, result);
    }

    @Override
    public ProductResponse product(long id) {
        ProductResponse result = products.findById(id)
                .filter(p -> p.getStatus() != ProductStatus.INACTIVE && p.getCategory().isActive())
                .map(mapper::toProduct).orElseThrow(() -> new NotFoundException("Không tìm thấy món"));
        result.setOptionGroups(catalog.optionGroups(List.of(id)).getOrDefault(id, List.of()));
        return result;
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public ProductResponse changeStatus(long id, ProductStatus status) {
        Product product = products.findById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy món"));
        if (status == ProductStatus.ACTIVE && !variants.existsByProductIdAndActiveTrue(id)) {
            throw new AppException(ErrorCode.PRODUCT_NO_ACTIVE_VARIANT,
                    "Món đang bán phải có ít nhất một size đang mở");
        }
        product.setStatus(status);
        return mapper.toProduct(product);
    }
}
