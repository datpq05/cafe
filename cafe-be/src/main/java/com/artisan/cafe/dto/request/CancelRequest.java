package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

/** Hủy món hoặc hủy đơn; món đã pha yêu cầu quyền ORDER_CANCEL trực tiếp. */
@Getter
@Setter
public class CancelRequest {

    @NotBlank(message = "Nhập lý do hủy")
    @Size(max = 500, message = "Lý do quá dài")
    private String reason;

    private UUID approvalToken;
}
