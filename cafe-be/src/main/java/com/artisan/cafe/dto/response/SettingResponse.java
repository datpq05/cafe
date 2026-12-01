package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Data;

@Data
public class SettingResponse {

    private String key;
    private Object value;
    private String description;
    private String type;
    private Long min;
    private Long max;
    private OffsetDateTime updatedAt;
}
