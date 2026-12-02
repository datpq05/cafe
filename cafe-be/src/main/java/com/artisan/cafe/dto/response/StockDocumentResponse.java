package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.StockDocumentKind;
import com.artisan.cafe.common.enums.StockDocumentStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockDocumentResponse {

    private long id;
    private String code;
    private StockDocumentKind kind;
    private StockDocumentStatus status;
    private Long supplierId;
    private String supplierName;
    private String invoiceNo;
    private String reason;
    private String attachmentUrl;
    private long totalAmount;
    private long createdBy;
    private Long approvedBy;
    private OffsetDateTime postedAt;
    private LocalDate dueOn;
    private OffsetDateTime createdAt;
    @Schema(description = "Tỷ lệ giá trị thiếu hụt, %, sau khi gửi phiếu kiểm; trống nếu không tính được", example = "2.01")
    private BigDecimal actualLossPercent;
    @Schema(description = "Định mức hao hụt từ cài đặt, %, dành cho phiếu kiểm kho", example = "2")
    private Long lossLimitPercent;
    @Schema(description = "Tỷ lệ chính xác vượt định mức; trống khi chưa thể tính tỷ lệ")
    private Boolean overLossLimit;
    private List<StockDocumentLineResponse> lines;
}
