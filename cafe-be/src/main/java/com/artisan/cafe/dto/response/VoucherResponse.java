package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class VoucherResponse {

    private Long id;
    private Long rewardId;
    private String rewardName;
    private String rewardKind;
    private Long rewardValue;
    private UUID code;
    private OffsetDateTime expiresAt;
    private Long usedOrderId;
    private OffsetDateTime usedAt;
    private OffsetDateTime createdAt;
}
