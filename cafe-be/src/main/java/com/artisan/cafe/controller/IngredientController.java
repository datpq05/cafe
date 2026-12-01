package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.IngredientKind;
import com.artisan.cafe.common.enums.StockState;
import com.artisan.cafe.dto.request.IngredientRequest;
import com.artisan.cafe.dto.request.PurchaseUnitsRequest;
import com.artisan.cafe.dto.response.IngredientMovementHistoryResponse;
import com.artisan.cafe.dto.response.IngredientResponse;
import com.artisan.cafe.dto.response.IngredientSuggestionResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.service.IngredientService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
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
@RequestMapping("/api/admin/ingredients")
@RequiredArgsConstructor
public class IngredientController {

    private final IngredientService service;

    @GetMapping
    public PageResponse<IngredientResponse> list(@RequestParam(required = false) StockState state,
                                                 @RequestParam(required = false) IngredientKind kind,
                                                 @RequestParam(required = false) String q,
                                                 @RequestParam(defaultValue = "0") int page,
                                                 @RequestParam(defaultValue = "20") int size) {
        return service.list(state, kind, q, page, size);
    }

    @GetMapping("/suggestions")
    public List<IngredientSuggestionResponse> suggestions() {
        return service.suggestions();
    }

    @GetMapping("/{id}")
    public IngredientResponse get(@PathVariable long id) {
        return service.get(id);
    }

    @GetMapping("/{id}/movements")
    public IngredientMovementHistoryResponse movements(@PathVariable long id,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "20") int size) {
        return service.movements(id, page, size);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public IngredientResponse create(@Valid @RequestBody IngredientRequest request) {
        return service.create(request);
    }

    @PutMapping("/{id}")
    public IngredientResponse update(@PathVariable long id, @Valid @RequestBody IngredientRequest request) {
        return service.update(id, request);
    }

    @PutMapping("/{id}/purchase-units")
    public IngredientResponse replacePurchaseUnits(@PathVariable long id,
                                                   @Valid @RequestBody PurchaseUnitsRequest request) {
        return service.replacePurchaseUnits(id, request);
    }
}
