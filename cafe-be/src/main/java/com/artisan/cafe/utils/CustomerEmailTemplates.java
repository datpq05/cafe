package com.artisan.cafe.utils;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Nội dung email không bao giờ chứa mật khẩu. */
public final class CustomerEmailTemplates {
    private CustomerEmailTemplates() {
    }

    public static String subject(String purpose) {
        return switch (purpose) {
            case "REGISTER" -> "Artisan Cafe - Mã xác nhận đăng ký";
            case "ACTIVATE" -> "Artisan Cafe - Kích hoạt tài khoản";
            case "ACTIVATE_LINK" -> "Artisan Cafe - Đặt mật khẩu";
            case "RESET_PASSWORD" -> "Artisan Cafe - Mã đặt lại mật khẩu";
            default -> "Artisan Cafe - Mã đăng nhập";
        };
    }

    public static String text(String purpose, String code, String phone, String feUrl) {
        if ("ACTIVATE_LINK".equals(purpose)) {
            return "Artisan Cafe\nBạn đã xác minh email tại quầy. Đặt mật khẩu tại: "
                    + activationLink(phone, code, feUrl)
                    + "\nLiên kết chỉ sử dụng một lần và có hiệu lực trong 10 phút. Không chia sẻ liên kết.";
        }
        return "Artisan Cafe\nMã xác thực của bạn là: " + code
                + "\nMã có hiệu lực trong 10 phút. Vui lòng không chia sẻ mã với người khác.";
    }

    public static String html(String purpose, String code, String phone, String feUrl) {
        if ("ACTIVATE_LINK".equals(purpose)) {
            return "<p>Artisan Cafe</p><p>Bạn đã xác minh email tại quầy.</p><p><a href=\""
                    + escape(activationLink(phone, code, feUrl))
                    + "\">Đặt mật khẩu và kích hoạt tài khoản</a></p><p>Liên kết chỉ sử dụng một lần và có hiệu lực trong 10 phút. Không chia sẻ liên kết.</p>";
        }
        return "<p>Artisan Cafe</p><p>Mã xác thực của bạn là: <strong>" + escape(code)
                + "</strong></p><p>Mã có hiệu lực trong 10 phút. Vui lòng không chia sẻ mã với người khác.</p>";
    }

    private static String activationLink(String phone, String token, String feUrl) {
        return feUrl.replaceAll("/+$", "") + "/activate#phone="
                + URLEncoder.encode(phone, StandardCharsets.UTF_8) + "&token=" + URLEncoder.encode(token, StandardCharsets.UTF_8);
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
}
