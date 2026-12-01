package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class RewardResponse {

    private Long id;
    private String name;
    private String kind;
    private long pointsCost;
    private Long value;
    private int validDays;
    private boolean active;
}
