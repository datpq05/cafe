package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.ReservationStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

/** Trường để trống thì giữ nguyên. Chỉ sửa thông tin khi còn {@code BOOKED}. */
@Getter
@Setter
public class UpdateReservationRequest {

    private Long tableId;

    @Size(max = 200, message = "Tên khách quá dài")
    private String guestName;

    @Size(max = 30, message = "Số điện thoại quá dài")
    private String guestPhone;

    @Min(value = 1, message = "Số khách tối thiểu là 1")
    @Max(value = 100, message = "Số khách quá lớn")
    private Integer guests;

    private OffsetDateTime startsAt;
    private OffsetDateTime endsAt;
    private ReservationStatus status;
}
