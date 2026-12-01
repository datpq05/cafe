package com.artisan.cafe.model;

import com.artisan.cafe.common.enums.ReservationStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

@Getter
@Setter
@Entity
@DynamicUpdate
@Table(name = "table_reservations")
public class TableReservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "table_id")
    private CafeTable table;
    private Long customerId;
    private String guestName;
    private String guestPhone;
    private int guests;
    private OffsetDateTime startsAt;
    private OffsetDateTime endsAt;
    @Enumerated(EnumType.STRING)
    private ReservationStatus status = ReservationStatus.BOOKED;
    @Column(updatable = false)
    private Long createdBy;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
}
