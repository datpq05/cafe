package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.AdvanceRequestStatus;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdvanceRequestResponse {

    private long id;
    private long employeeId;
    private long amount;
    private String reason;
    private AdvanceRequestStatus status;
    private OffsetDateTime createdAt;
    private Long reviewedBy;
    private OffsetDateTime reviewedAt;
    private String rejectionReason;
    private Long cashTransactionId;
}
