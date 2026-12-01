package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.GatewayEventOutcome;
import com.artisan.cafe.common.enums.PaymentProvider;
import java.time.OffsetDateTime;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PaymentReviewEventResponse {

    private long id;
    private PaymentProvider provider;
    private GatewayEventKind kind;
    private String txnRef;
    private Long paymentId;
    private boolean signatureValid;
    private String responseCode;
    private GatewayEventOutcome outcome;
    private Map<String, Object> payload;
    private OffsetDateTime createdAt;
}
