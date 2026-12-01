package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Data;

@Data
public class AdminCashShiftResponse {

    private long id;
    private String register;
    private String openedByName;
    private String closedByName;
    private String approvedByName;
    private String status;
    private long openingCash;
    private long expectedCash;
    private Long countedCash;
    private Long difference;
    private String reason;
    private Long leftForNext;
    private OffsetDateTime openedAt;
    private OffsetDateTime closedAt;
    private OffsetDateTime approvedAt;
}
