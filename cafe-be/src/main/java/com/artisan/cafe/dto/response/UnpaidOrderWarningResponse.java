package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UnpaidOrderWarningResponse {

    private long id;
    private String code;
    private String tableCode;
    private String status;
    private String paymentStatus;
    private long total;
}
