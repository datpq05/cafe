package com.artisan.cafe.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class MySwapRequestResponse extends SwapRequestResponse {

    @Schema(description = "Người nhận có thể đồng ý khi yêu cầu đang REQUESTED")
    private boolean canAccept;
    @Schema(description = "Người nhận có thể từ chối khi yêu cầu đang REQUESTED hoặc ACCEPTED")
    private boolean canDecline;
    @Schema(description = "Người gửi có thể hủy khi yêu cầu đang REQUESTED hoặc ACCEPTED")
    private boolean canCancel;
}
