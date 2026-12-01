package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SupplierResponse {

    private long id;
    private String name;
    private String phone;
    private String taxCode;
    private String supplies;
    private int paymentTermDays;
    private boolean active;
}
