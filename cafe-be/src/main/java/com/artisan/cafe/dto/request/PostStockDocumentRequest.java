package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.CashFund;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PostStockDocumentRequest {

    private Boolean payNow;

    @Min(value = 1, message = "Số tiền thanh toán phải lớn hơn 0")
    private Long amount;

    private CashFund fund = CashFund.CASH;
    private Long cashShiftId;
    private String register;
    private String note;
}
