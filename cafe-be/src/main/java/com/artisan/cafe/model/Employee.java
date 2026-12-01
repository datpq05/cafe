package com.artisan.cafe.model;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDate;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "employees")
public class Employee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private String fullName;
    private String phone;
    private String email;
    private String position;
    private String employmentType;
    private String status;
    private String username;
    private String passwordHash;
    private String pinHash;
    private boolean hasInsurance;
    private LocalDate hiredOn;
    private LocalDate terminatedOn;
    private boolean mustChangePassword;
}
