package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SupplierDebtResponse {

    private long id;
    private String name;
    private String phone;
    private String taxCode;
    private String supplies;
    private int paymentTermDays;
    private boolean active;
    private long debt;
    private LocalDate nextDue;
}
