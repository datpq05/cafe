package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.ReservationStatus;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ReservationResponse {

    private Long id;
    private Long tableId;
    private String tableCode;
    private Long customerId;
    private String guestName;
    private String guestPhone;
    private int guests;
    private OffsetDateTime startsAt;
    private OffsetDateTime endsAt;
    private ReservationStatus status;
    private OffsetDateTime createdAt;
}
