package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.StockDocumentKind;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class StockDocumentRequest {

    @NotNull(message = "Cần chọn loại phiếu")
    private StockDocumentKind kind;

    private Long supplierId;
    private String invoiceNo;
    private String reason;
    private String attachmentUrl;
    private LocalDate dueOn;
    private UUID approvalToken;

    @NotEmpty(message = "Phiếu phải có ít nhất một dòng")
    private List<@Valid @NotNull StockDocumentLineRequest> lines;
}
