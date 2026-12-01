package com.artisan.cafe.service;

import com.artisan.cafe.dto.response.InvoiceResponse;
import com.artisan.cafe.dto.response.InvoiceSummaryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import java.time.LocalDate;

public interface InvoiceService {

    InvoiceResponse getByOrder(long orderId);

    PageResponse<InvoiceSummaryResponse> list(String q, LocalDate date, int page, int size);
}
