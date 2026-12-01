package com.artisan.cafe.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(name = "cafe_tables")
public class CafeTable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String code;
    private int seats;
    @Column(insertable = false, updatable = false)
    private UUID qrToken;
    @Column(name = "is_dirty", insertable = false, updatable = false)
    private boolean dirty;
    @Column(name = "is_active")
    private boolean active;
}
