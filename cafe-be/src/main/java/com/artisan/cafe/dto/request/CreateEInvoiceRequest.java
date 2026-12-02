package com.artisan.cafe.dto.request;

import jakarta.validation.constraints.Email;
import lombok.Data;

@Data
public class CreateEInvoiceRequest {

    private String buyerName;
    private String buyerTaxCode;

    @Email
    private String buyerEmail;
    private String buyerAddress;
}
