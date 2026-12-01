package com.artisan.cafe.dto.response;

import java.math.BigDecimal;
import lombok.Data;

@Data
public class ProductReportRowResponse {

    private long productId;
    private String productName;
    private String categoryName;
    private long qtySold;
    private long grossRevenue;
    private long cost;
    private long profit;
    private BigDecimal marginPercent;
    private String quadrant;
}
