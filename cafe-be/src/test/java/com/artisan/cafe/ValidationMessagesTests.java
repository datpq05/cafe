package com.artisan.cafe;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

/** Thông báo validation mặc định phải là tiếng Việt (src/main/resources/ValidationMessages.properties). */
class ValidationMessagesTests {

    static class Sample {
        @NotBlank String name = " ";
        @Positive long amount = 0;
        @Max(10) int quantity = 11;
        @Size(min = 2, max = 5) String code = "x";
    }

    @Test
    void thongBaoMacDinhLaTiengViet() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            Set<String> messages = validator.validate(new Sample()).stream()
                    .map(v -> v.getMessage()).collect(Collectors.toSet());
            assertThat(messages).containsExactlyInAnyOrder(
                    "không được để trống", "phải lớn hơn 0", "phải nhỏ hơn hoặc bằng 10", "độ dài phải từ 2 đến 5");
        }
    }
}
