package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CreateReservationRequest {

    @NotNull(message = "Chọn bàn")
    private Long tableId;

    private Long customerId;

    @NotBlank(message = "Nhập tên khách")
    @Size(max = 200, message = "Tên khách quá dài")
    private String guestName;

    @Size(max = 30, message = "Số điện thoại quá dài")
    private String guestPhone;

    @NotNull(message = "Nhập số khách")
    @Min(value = 1, message = "Số khách tối thiểu là 1")
    @Max(value = 100, message = "Số khách quá lớn")
    private Integer guests;

    @NotNull(message = "Nhập giờ bắt đầu")
    private OffsetDateTime startsAt;

    @NotNull(message = "Nhập giờ kết thúc")
    private OffsetDateTime endsAt;
}
