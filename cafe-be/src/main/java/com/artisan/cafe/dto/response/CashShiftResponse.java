package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.CashShiftStatus;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CashShiftResponse {

    private long id;
    private String register;
    private CashShiftStatus status;
    private long openedBy;
    private OffsetDateTime openedAt;
    private long openingCash;
    private Long closedBy;
    private OffsetDateTime closedAt;
    private Long expectedCash;
    private Long countedCash;
    private Long difference;
    private String reason;
    private Long leftForNext;
    private Long handedTo;
    private Long approvedBy;
    private OffsetDateTime approvedAt;
    private long cashSales;
    private long cashRefunds;
    private long cashIn;
    private long cashOut;
    private List<UnpaidOrderWarningResponse> unpaidDineInOrders;
}
