package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
public class CreateCashTransactionRequest {

    @NotNull
    private CashFund fund;

    @NotNull
    private CashDirection direction;

    @NotBlank
    private String categoryCode;

    @Positive
    private long amount;

    private String register;

    private Long supplierId;

    @NotBlank
    private String note;

    private String attachmentUrl;
}
