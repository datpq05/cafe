package com.artisan.cafe.service.impl;

import com.artisan.cafe.service.EInvoiceService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Tác vụ mô phỏng phát hành hóa đơn điện tử đang ở trạng thái PENDING. */
@Slf4j
@Component
@RequiredArgsConstructor
public class EInvoiceIssueJob {

    private final EInvoiceService service;

    @Scheduled(fixedDelay = 15000)
    public void run() {
        try {
            int count = service.processPending();
            if (count > 0) {
                log.info("Đã xử lý {} hóa đơn điện tử mô phỏng", count);
            }
        } catch (Exception e) {
            log.warn("Lỗi tác vụ phát hành hóa đơn mô phỏng: {}", e.getMessage());
        }
    }
}
