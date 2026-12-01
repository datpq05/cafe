package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Email;
import lombok.Data;

@Data
public class AdjustEInvoiceRequest {

    private String buyerName;
    private String buyerTaxCode;

    @Email
    private String buyerEmail;
}
