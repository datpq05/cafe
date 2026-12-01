package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VariantResponse {

    private Long id;
    private String name;
    /** Giá VND, số nguyên. */
    private long price;
}
