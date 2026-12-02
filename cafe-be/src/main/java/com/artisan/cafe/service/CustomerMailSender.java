package com.artisan.cafe.service;

/** Gửi email đồng bộ; bên gọi chịu trách nhiệm chỉ gọi sau khi giao dịch đã commit. */
public interface CustomerMailSender {
    void send(String recipient, String subject, String text, String html);
}
