package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class EditAttendanceRequest {

    private OffsetDateTime checkIn;
    private OffsetDateTime checkOut;
    @NotBlank(message = "Sửa công bắt buộc nhập lý do")
    private String editReason;
}
