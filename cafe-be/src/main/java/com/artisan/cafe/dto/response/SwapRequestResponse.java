package com.artisan.cafe.dto.response;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class SwapRequestResponse {

    private Long id;
    private Long assignmentId;
    private LocalDate workDate;
    private String templateCode;
    private OffsetDateTime startsAt;
    private OffsetDateTime endsAt;
    private Long requestedBy;
    private String requestedByName;
    private Long swapWith;
    private String swapWithName;
    private String status;
    private Long decidedBy;
    private OffsetDateTime createdAt;
}
