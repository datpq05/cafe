package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.PromotionKind;
import com.artisan.cafe.dto.request.PromotionActiveRequest;
import com.artisan.cafe.dto.request.PromotionRequest;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.PromotionResponse;
import com.artisan.cafe.service.PromotionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/promotions")
@RequiredArgsConstructor
public class PromotionController {

    private final PromotionService service;

    @GetMapping
    public PageResponse<PromotionResponse> list(@RequestParam(required = false) PromotionKind kind,
                                                @RequestParam(required = false) Boolean active,
                                                @RequestParam(required = false) String q,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return service.list(kind, active, q, page, size);
    }

    @GetMapping("/{id}")
    public PromotionResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public PromotionResponse create(@Valid @RequestBody PromotionRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public PromotionResponse update(@PathVariable long id, @Valid @RequestBody PromotionRequest request) {
        return service.update(id, request);
    }

    @PatchMapping("/{id}/active")
    public PromotionResponse setActive(@PathVariable long id, @Valid @RequestBody PromotionActiveRequest request) {
        return service.setActive(id, request.getActive());
    }
}
