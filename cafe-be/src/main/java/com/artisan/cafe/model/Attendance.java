package com.artisan.cafe.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "attendances")
public class Attendance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long employeeId;
    private Long assignmentId;
    private LocalDate workDate;
    private OffsetDateTime checkIn;
    private OffsetDateTime checkOut;
    @Column(insertable = false, updatable = false)
    private Integer workedMinutes;
    private int overtimeMinutes;
    private Long overtimeApprovedBy;
    private String method;
    private String editReason;
    private String status;
    private Long approvedBy;
    private int missingMinutes;
    private boolean outsideShift;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime createdAt;
}
