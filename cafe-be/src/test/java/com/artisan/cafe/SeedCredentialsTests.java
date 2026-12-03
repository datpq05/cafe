package com.artisan.cafe;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class SeedCredentialsTests {

    @Test
    void seedContainsOneWorkingCredentialPerRole() throws Exception {
        String seed = Files.readString(Path.of("../database/seed/seed.sql"));
        var matcher = Pattern.compile("'(admin|manager|cashier|barista|server)', '(\\$2a\\$[^']+)'")
                .matcher(seed);
        Map<String, String> credentials = new HashMap<>();
        while (matcher.find()) {
            credentials.put(matcher.group(1), matcher.group(2));
        }
        assertEquals(Set.of("admin", "manager", "cashier", "barista", "server"), credentials.keySet());
        var encoder = new BCryptPasswordEncoder();
        credentials.forEach((username, hash) ->
                assertTrue(encoder.matches(username, hash), "Sai mật khẩu mẫu cho " + username));
    }
}
