package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.EInvoiceStatus;
import com.artisan.cafe.dto.request.AdjustEInvoiceRequest;
import com.artisan.cafe.dto.request.CreateEInvoiceRequest;
import com.artisan.cafe.dto.request.RetryEInvoiceRequest;
import com.artisan.cafe.dto.response.EInvoiceResponse;
import com.artisan.cafe.dto.response.PageResponse;

public interface EInvoiceService {

    PageResponse<EInvoiceResponse> list(EInvoiceStatus status, Long orderId, int page, int size);

    EInvoiceResponse requestForOrder(long orderId, CreateEInvoiceRequest request);

    EInvoiceResponse retry(long id, RetryEInvoiceRequest request);

    EInvoiceResponse adjust(long id, AdjustEInvoiceRequest request);

    int processPending();
}
