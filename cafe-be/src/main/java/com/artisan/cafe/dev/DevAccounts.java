package com.artisan.cafe.dev;

import com.artisan.cafe.configuration.AppProperties;
import com.artisan.cafe.repository.EmployeeRepository;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Chỉ ở profile dev: đặt tài khoản thử cho nhân viên mẫu chưa có mật khẩu, ví dụ nv02. */
@Slf4j
@Component
@Profile("dev")
@RequiredArgsConstructor
public class DevAccounts implements ApplicationRunner {

    private final EmployeeRepository employees;
    private final PasswordEncoder encoder;
    private final AppProperties props;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String password = props.getDevPassword();
        if (password == null || password.isBlank()) {
            log.warn("Chưa đặt CAFE_DEV_PASSWORD, bỏ qua tài khoản thử");
            return;
        }
        employees.findAll().stream().filter(e -> e.getPasswordHash() == null).forEach(e -> {
            e.setUsername(e.getCode().toLowerCase(Locale.ROOT));
            e.setPasswordHash(encoder.encode(password));
        });
    }
}
