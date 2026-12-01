package com.artisan.cafe.dto.response;

import java.time.LocalTime;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ShiftTemplateResponse {

    private Long id;
    private String code;
    private String name;
    private LocalTime startTime;
    private LocalTime endTime;
    private Map<String, Integer> minStaff;
}
