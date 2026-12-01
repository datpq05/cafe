package com.artisan.cafe.controller;

import com.artisan.cafe.common.enums.EInvoiceStatus;
import com.artisan.cafe.dto.request.AdjustEInvoiceRequest;
import com.artisan.cafe.dto.request.CreateEInvoiceRequest;
import com.artisan.cafe.dto.request.RetryEInvoiceRequest;
import com.artisan.cafe.dto.response.EInvoiceResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.service.EInvoiceService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class EInvoiceController {

    private final EInvoiceService service;

    @GetMapping("/api/admin/einvoices")
    public PageResponse<EInvoiceResponse> list(
            @RequestParam(required = false) EInvoiceStatus status,
            @RequestParam(required = false) Long orderId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(status, orderId, page, size);
    }

    @PostMapping("/api/admin/orders/{id}/einvoice")
    @ResponseStatus(HttpStatus.CREATED)
    public EInvoiceResponse requestAdmin(@PathVariable long id,
                                         @Valid @RequestBody(required = false) CreateEInvoiceRequest request) {
        return service.requestForOrder(id, request);
    }

    @PostMapping("/api/pos/orders/{id}/einvoice")
    @ResponseStatus(HttpStatus.CREATED)
    public EInvoiceResponse requestPos(@PathVariable long id,
                                       @Valid @RequestBody(required = false) CreateEInvoiceRequest request) {
        return service.requestForOrder(id, request);
    }

    @PostMapping("/api/admin/einvoices/{id}/retry")
    public EInvoiceResponse retry(@PathVariable long id,
                                  @Valid @RequestBody(required = false) RetryEInvoiceRequest request) {
        return service.retry(id, request);
    }

    @PostMapping("/api/admin/einvoices/{id}/adjust")
    @ResponseStatus(HttpStatus.CREATED)
    public EInvoiceResponse adjust(@PathVariable long id,
                                   @Valid @RequestBody(required = false) AdjustEInvoiceRequest request) {
        return service.adjust(id, request);
    }
}
