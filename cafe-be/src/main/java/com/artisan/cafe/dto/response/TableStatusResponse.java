package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class TableStatusResponse {

    private long id;
    private String code;
    private String area;
    private int seats;
    /** AVAILABLE, OCCUPIED, CLEANING hoặc RESERVED. */
    private String state;
    private long orderCount;
    private long openTotal;
    private OffsetDateTime since;
    private List<TableOrderResponse> orders = new ArrayList<>();
}
