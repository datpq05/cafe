package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.PromotionKind;
import com.artisan.cafe.dto.request.PromotionRequest;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.PromotionResponse;

public interface PromotionService {

    PageResponse<PromotionResponse> list(PromotionKind kind, Boolean active, String q, int page, int size);

    PromotionResponse get(long id);

    PromotionResponse create(PromotionRequest request);

    PromotionResponse update(long id, PromotionRequest request);

    PromotionResponse setActive(long id, boolean active);
}
