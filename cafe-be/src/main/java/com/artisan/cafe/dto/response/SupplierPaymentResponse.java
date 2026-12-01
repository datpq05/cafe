package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.CashFund;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class SupplierPaymentResponse {

    private final long transactionId;
    private final String code;
    private final long supplierId;
    private final long amount;
    private final CashFund fund;
    private final long remainingDebt;
    private final LocalDate businessDate;
    private final OffsetDateTime createdAt;
}
