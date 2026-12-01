package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.IngredientKind;
import com.artisan.cafe.common.enums.StockState;
import com.artisan.cafe.dto.request.IngredientRequest;
import com.artisan.cafe.dto.request.PurchaseUnitsRequest;
import com.artisan.cafe.dto.response.IngredientMovementHistoryResponse;
import com.artisan.cafe.dto.response.IngredientResponse;
import com.artisan.cafe.dto.response.IngredientSuggestionResponse;
import com.artisan.cafe.dto.response.PageResponse;
import java.util.List;

public interface IngredientService {

    PageResponse<IngredientResponse> list(StockState state, IngredientKind kind, String q, int page, int size);

    IngredientResponse get(long id);

    IngredientMovementHistoryResponse movements(long id, int page, int size);

    IngredientResponse create(IngredientRequest request);

    IngredientResponse update(long id, IngredientRequest request);

    IngredientResponse replacePurchaseUnits(long id, PurchaseUnitsRequest request);

    List<IngredientSuggestionResponse> suggestions();
}
