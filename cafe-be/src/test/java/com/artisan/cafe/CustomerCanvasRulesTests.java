package com.artisan.cafe;

import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.utils.CustomerCanvasRules;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class CustomerCanvasRulesTests {
    @Test
    void pickupMustBeFutureAndWithinVietnamOpeningHours() {
        var now = OffsetDateTime.parse("2026-12-01T06:00:00+07:00");
        var open = LocalTime.of(7, 0);
        var close = LocalTime.of(22, 0);
        assertThatCode(() -> CustomerCanvasRules.validatePickup(now.plusHours(1), now, open, close))
                .doesNotThrowAnyException();
        assertThatCode(() -> CustomerCanvasRules.validatePickup(
                OffsetDateTime.parse("2026-12-01T00:00:00Z"), now, open, close))
                .doesNotThrowAnyException();
        for (var invalid : new OffsetDateTime[]{now, now.minusSeconds(1), now.plusMinutes(59), now.plusHours(16)}) {
            assertThatThrownBy(() -> CustomerCanvasRules.validatePickup(invalid, now, open, close))
                    .isInstanceOf(AppException.class);
        }
        assertThatCode(() -> CustomerCanvasRules.validatePickup(now.plusHours(18), now,
                LocalTime.of(22, 0), LocalTime.of(2, 0))).doesNotThrowAnyException();
    }

    @Test
    void pointsUseIntegerDivisionExactlyLikeDatabaseIncludingBoundaries() {
        assertThat(CustomerCanvasRules.estimatedPoints(55_999, 10_000)).isEqualTo(5);
        assertThat(CustomerCanvasRules.estimatedPoints(10_000, 10_000)).isEqualTo(1);
        assertThat(CustomerCanvasRules.estimatedPoints(9_999, 10_000)).isZero();
        assertThat(CustomerCanvasRules.estimatedPoints(0, 10_000)).isZero();
        assertThat(CustomerCanvasRules.estimatedPoints(Long.MAX_VALUE, 100)).isEqualTo(Long.MAX_VALUE / 100);
        assertThatThrownBy(() -> CustomerCanvasRules.estimatedPoints(10_000, 0)).isInstanceOf(AppException.class);
        assertThatThrownBy(() -> CustomerCanvasRules.estimatedPoints(10_000, -1)).isInstanceOf(AppException.class);
    }

    @Test
    void tierProgressIsFlooredRelativeToCurrentTierAndCapped() {
        assertThat(CustomerCanvasRules.progress(150, 100, 300L)).isEqualTo(25);
        assertThat(CustomerCanvasRules.progress(199, 100, 300L)).isEqualTo(49);
        assertThat(CustomerCanvasRules.progress(99, 100, 300L)).isZero();
        assertThat(CustomerCanvasRules.progress(300, 100, 300L)).isEqualTo(100);
        assertThat(CustomerCanvasRules.progress(Long.MAX_VALUE - 1, 0, Long.MAX_VALUE)).isEqualTo(99);
        assertThat(CustomerCanvasRules.progress(500, 100, null)).isEqualTo(100);
    }
}
