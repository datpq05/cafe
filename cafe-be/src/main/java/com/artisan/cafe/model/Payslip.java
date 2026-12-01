package com.artisan.cafe.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

/** gross_pay và net_pay do PostgreSQL tính; confirmed_at cập nhật qua confirm_payslip(). */
@Getter
@Setter
@Entity
@Table(name = "payslips")
public class Payslip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private Long periodId;
    private Long employeeId;
    private BigDecimal workedDays;
    private BigDecimal workedHours;
    private long basePay;
    private long overtimePay;
    private long allowance;
    private long bonus;
    private long shortTime;
    private long insurance;
    private long incomeTax;
    private long advance;
    private long employerInsurance;
    @Column(insertable = false, updatable = false)
    private long grossPay;
    @Column(insertable = false, updatable = false)
    private long netPay;
    @Column(insertable = false, updatable = false)
    private OffsetDateTime confirmedAt;
}
