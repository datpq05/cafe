package com.artisan.cafe.controller;

import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.PaymentReviewEventResponse;
import com.artisan.cafe.service.GatewayResultService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/payments")
@RequiredArgsConstructor
public class PaymentReviewController {

    private final GatewayResultService service;

    @GetMapping("/review")
    public PageResponse<PaymentReviewEventResponse> review(@RequestParam(defaultValue = "0") int page,
                                                           @RequestParam(defaultValue = "20") int size) {
        return service.needsReview(page, size);
    }
}
