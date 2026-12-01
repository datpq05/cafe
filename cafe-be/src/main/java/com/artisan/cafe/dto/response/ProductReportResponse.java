package com.artisan.cafe.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.Data;

@Data
public class ProductReportResponse {

    private LocalDate from;
    private LocalDate to;
    private BigDecimal medianQty;
    private BigDecimal medianMarginPercent;
    private List<ProductReportRowResponse> rows;
}
