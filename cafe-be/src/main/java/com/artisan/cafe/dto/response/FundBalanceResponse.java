package com.artisan.cafe.dto.response;

import lombok.Data;

@Data
public class FundBalanceResponse {

    private String fund;
    private long salesIn;
    private long salesRefund;
    private long cashIn;
    private long cashOut;
    private long balance;
}
