package com.artisan.cafe;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.artisan.cafe.utils.CustomerEmailTemplates;
import org.junit.jupiter.api.Test;

class CustomerEmailTemplatesTests {
    @Test
    void activationLinkContainsPhoneButNotCode() {
        String text = CustomerEmailTemplates.text("ACTIVATE", "123456", "090 123", "https://example.com/");
        assertTrue(text.contains("https://example.com/activate?phone=090+123"));
        assertFalse(text.contains("phone=090+123&code="));
        assertTrue(text.contains("10 phút"));
    }

    @Test
    void htmlEscapesUntrustedValues() {
        String html = CustomerEmailTemplates.html("ACTIVATE", "<123>", "\"", "https://example.com/");
        assertTrue(html.contains("&lt;123&gt;"));
        assertFalse(html.contains("<123>"));
    }
}
