package com.artisan.cafe.utils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Nội dung email không bao giờ chứa mật khẩu hoặc mã trong đường dẫn. */
public final class CustomerEmailTemplates {
    private CustomerEmailTemplates() {
    }

    public static String subject(String purpose) {
        return switch (purpose) {
            case "REGISTER" -> "Artisan Cafe - Mã xác nhận đăng ký";
            case "ACTIVATE" -> "Artisan Cafe - Kích hoạt tài khoản";
            case "RESET_PASSWORD" -> "Artisan Cafe - Mã đặt lại mật khẩu";
            default -> "Artisan Cafe - Mã đăng nhập";
        };
    }

    public static String text(String purpose, String code, String phone, String feUrl) {
        String link = "ACTIVATE".equals(purpose)
                ? "\nKích hoạt tại: " + activationLink(phone, feUrl) : "";
        return "Artisan Cafe\nMã xác thực của bạn là: " + code
                + "\nMã có hiệu lực trong 10 phút. Vui lòng không chia sẻ mã với người khác." + link;
    }

    public static String html(String purpose, String code, String phone, String feUrl) {
        String link = "ACTIVATE".equals(purpose)
                ? "<p>Kích hoạt tại: <a href=\"" + escape(activationLink(phone, feUrl)) + "\">"
                    + "Kích hoạt tài khoản</a></p>" : "";
        return "<p>Artisan Cafe</p><p>Mã xác thực của bạn là: <strong>" + escape(code)
                + "</strong></p><p>Mã có hiệu lực trong 10 phút. Vui lòng không chia sẻ mã với người khác.</p>"
                + link;
    }

    private static String activationLink(String phone, String feUrl) {
        return feUrl.replaceAll("/+$", "") + "/activate?phone="
                + URLEncoder.encode(phone, StandardCharsets.UTF_8);
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
