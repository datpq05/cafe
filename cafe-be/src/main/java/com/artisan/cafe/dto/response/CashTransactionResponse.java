package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.CashDirection;
import com.artisan.cafe.common.enums.CashFund;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Data;

@Data
public class CashTransactionResponse {

    private long id;
    private String code;
    private LocalDate businessDate;
    private CashFund fund;
    private CashDirection direction;
    private String categoryCode;
    private String categoryName;
    private String reportGroup;
    private long amount;
    private Long cashShiftId;
    private Long supplierId;
    private Long employeeId;
    private Long reversesId;
    private boolean reversed;
    private String note;
    private String attachmentUrl;
    private String createdByName;
    private OffsetDateTime createdAt;
}
