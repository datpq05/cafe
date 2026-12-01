package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MembershipTierResponse {

    private Long id;
    private String code;
    private String name;
    private long minSpent;
    private int discountPercent;
}
