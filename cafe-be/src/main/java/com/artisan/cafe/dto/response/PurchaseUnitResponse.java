package com.artisan.cafe.dto.response;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PurchaseUnitResponse {

    private long id;
    private String name;
    private BigDecimal factor;
}
