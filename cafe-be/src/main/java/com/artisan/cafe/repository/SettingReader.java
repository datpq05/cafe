package com.artisan.cafe.repository;

import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class SettingReader {

    private final JdbcClient jdbc;

    public Optional<String> text(String key) {
        return jdbc.sql("SELECT value #>> '{}' FROM settings WHERE key = :key")
                .param("key", key).query(String.class).optional();
    }

    /** Cài đặt jsonb dạng true/false; thiếu hoặc null thì dùng giá trị mặc định. */
    public boolean bool(String key, boolean fallback) {
        return jdbc.sql("SELECT value #>> '{}' FROM settings WHERE key = :key").param("key", key)
                .query(String.class).optional().map(Boolean::parseBoolean).orElse(fallback);
    }

    public int integer(String key, int fallback) {
        return jdbc.sql("SELECT value #>> '{}' FROM settings WHERE key = :key").param("key", key)
                .query(String.class).optional().map(v -> {
                    try {
                        return Integer.parseInt(v);
                    } catch (NumberFormatException e) {
                        return fallback;
                    }
                }).orElse(fallback);
    }

    /** Cài đặt số nguyên bigint; không làm tròn hoặc thay bằng giá trị ghi cứng nếu thiếu. */
    public Optional<Long> longValue(String key) {
        return jdbc.sql("SELECT value #>> '{}' FROM settings WHERE key = :key").param("key", key)
                .query(Long.class).optional();
    }
}
