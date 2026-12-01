package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotEmpty;
import java.util.Map;
import lombok.Data;

@Data
public class UpdateSettingsRequest {

    @NotEmpty
    private Map<String, Object> settings;
}
