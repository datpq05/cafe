package com.artisan.cafe.dto.response;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class SplitOrderResponse {

    private final OrderResponse original;
    private final OrderResponse child;
}
