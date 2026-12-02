package com.artisan.cafe.controller;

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
import com.artisan.cafe.service.ProductAdminService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
public class ProductAdminController {

    private final ProductAdminService service;

    @GetMapping("/categories")
    public List<CategoryResponse> listCategories() {
        return service.listCategories();
    }

    @PostMapping("/categories")
    @ResponseStatus(HttpStatus.CREATED)
    public CategoryResponse createCategory(@Valid @RequestBody CategoryRequest request) {
        return service.createCategory(request);
    }

    @PutMapping("/categories/{id}")
    public CategoryResponse updateCategory(@PathVariable long id, @Valid @RequestBody CategoryRequest request) {
        return service.updateCategory(id, request);
    }

    @PutMapping("/categories/order")
    public List<CategoryResponse> reorderCategories(@Valid @RequestBody CategoryOrderRequest request) {
        return service.reorderCategories(request);
    }

    @GetMapping("/products")
    public PageResponse<AdminProductResponse> listProducts(@RequestParam(required = false) ProductStatus status,
                                                           @RequestParam(required = false) Long categoryId,
                                                           @RequestParam(required = false) String q,
                                                           @RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return service.listProducts(status, categoryId, q, page, size);
    }

    @GetMapping("/products/{id}")
    @Operation(summary = "Chi tiết món và khung giờ bán")
    public AdminProductResponse getProduct(@PathVariable long id) {
        return service.getProduct(id);
    }

    @PostMapping("/products")
    @Operation(summary = "Tạo món và khung giờ bán")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminProductResponse createProduct(@Valid @RequestBody ProductAdminRequest request) {
        return service.createProduct(request);
    }

    @PutMapping("/products/{id}")
    @Operation(summary = "Cập nhật món và khung giờ bán")
    public AdminProductResponse updateProduct(@PathVariable long id, @Valid @RequestBody ProductAdminRequest request) {
        return service.updateProduct(id, request);
    }

    @PostMapping("/products/{id}/duplicate")
    @ResponseStatus(HttpStatus.CREATED)
    public AdminProductResponse duplicateProduct(@PathVariable long id) {
        return service.duplicateProduct(id);
    }

    @DeleteMapping("/products/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteProduct(@PathVariable long id) {
        service.deleteProduct(id);
    }

    @GetMapping("/option-groups")
    public List<OptionGroupResponse> listOptionGroups() {
        return service.listOptionGroups();
    }

    @PostMapping("/option-groups")
    @ResponseStatus(HttpStatus.CREATED)
    public OptionGroupResponse createOptionGroup(@Valid @RequestBody OptionGroupRequest request) {
        return service.createOptionGroup(request);
    }

    @PutMapping("/option-groups/{id}")
    public OptionGroupResponse updateOptionGroup(@PathVariable long id,
                                                 @Valid @RequestBody OptionGroupRequest request) {
        return service.updateOptionGroup(id, request);
    }

    @GetMapping("/option-values")
    public List<OptionValueResponse> listOptionValues(@RequestParam(required = false) Long groupId) {
        return service.listOptionValues(groupId);
    }

    @PostMapping("/option-values")
    @ResponseStatus(HttpStatus.CREATED)
    public OptionValueResponse createOptionValue(@Valid @RequestBody OptionValueRequest request) {
        return service.createOptionValue(request);
    }

    @PutMapping("/option-values/{id}")
    public OptionValueResponse updateOptionValue(@PathVariable long id,
                                                 @Valid @RequestBody OptionValueRequest request) {
        return service.updateOptionValue(id, request);
    }
}
