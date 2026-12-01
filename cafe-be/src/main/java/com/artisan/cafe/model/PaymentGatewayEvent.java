package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.GatewayEventKind;
import com.artisan.cafe.common.enums.GatewayEventOutcome;
import com.artisan.cafe.common.enums.PaymentProvider;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Getter
@Setter
@Entity
@Table(name = "payment_gateway_events")
public class PaymentGatewayEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private PaymentProvider provider;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private GatewayEventKind kind;

    @Column(updatable = false)
    private String txnRef;

    @Column(updatable = false)
    private Long paymentId;

    @Column(updatable = false)
    private boolean signatureValid;

    @Column(updatable = false)
    private String responseCode;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false)
    private GatewayEventOutcome outcome;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(updatable = false, columnDefinition = "jsonb")
    private Map<String, Object> payload;

    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
}
