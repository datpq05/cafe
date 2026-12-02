package com.artisan.cafe.controller;

import com.artisan.cafe.dto.request.ProductStatusRequest;
import com.artisan.cafe.dto.response.CategoryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ProductResponse;
import com.artisan.cafe.service.MenuService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class MenuController {

    private final MenuService service;

    @GetMapping("/menu/categories")
    public List<CategoryResponse> categories() {
        return service.categories();
    }

    @GetMapping("/menu/products")
    @Operation(summary = "Danh sách món kèm tùy chọn và khả năng bán theo khung giờ")
    public PageResponse<ProductResponse> products(@RequestParam(required = false) Long categoryId,
                                                  @RequestParam(required = false) String q,
                                                  @RequestParam(defaultValue = "0") int page,
                                                  @RequestParam(defaultValue = "20") int size) {
        return service.products(categoryId, q, page, size);
    }

    @GetMapping("/menu/products/{id}")
    @Operation(summary = "Chi tiết món kèm nhóm tùy chọn và khả năng bán theo khung giờ")
    public ProductResponse product(@PathVariable long id) {
        return service.product(id);
    }

    @PatchMapping("/admin/products/{id}/status")
    public ProductResponse changeStatus(@PathVariable long id, @Valid @RequestBody ProductStatusRequest request) {
        return service.changeStatus(id, request.getStatus());
    }
}
