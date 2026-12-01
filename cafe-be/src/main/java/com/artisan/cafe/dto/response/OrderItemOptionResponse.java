package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class OrderItemOptionResponse {

    private Long optionValueId;
    private String name;
    private long price;
}
