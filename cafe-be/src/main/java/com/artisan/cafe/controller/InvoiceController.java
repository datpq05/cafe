package com.artisan.cafe.controller;

import com.artisan.cafe.dto.response.InvoiceResponse;
import com.artisan.cafe.dto.response.InvoiceSummaryResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.service.InvoiceService;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/pos")
@RequiredArgsConstructor
public class InvoiceController {

    private final InvoiceService service;

    @GetMapping("/orders/{id}/invoice")
    public InvoiceResponse getByOrder(@PathVariable long id) {
        return service.getByOrder(id);
    }

    @GetMapping("/invoices")
    public PageResponse<InvoiceSummaryResponse> list(@RequestParam(required = false) String q,
                                                     @RequestParam(required = false)
                                                     @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
                                                     @RequestParam(defaultValue = "0") int page,
                                                     @RequestParam(defaultValue = "20") int size) {
        return service.list(q, date, page, size);
    }
}
