package com.artisan.cafe.dto.response;

import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

/** Không chứa danh tính nhân viên hoặc khách xử lý trạng thái. */
@Getter
@Setter
public class TrackingStepResponse {
    private String status;
    private OffsetDateTime changedAt;
}
