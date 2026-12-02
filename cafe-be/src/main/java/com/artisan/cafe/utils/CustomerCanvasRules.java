package com.artisan.cafe.utils;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.exception.AppException;
import java.math.BigInteger;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;

public final class CustomerCanvasRules {
    private CustomerCanvasRules() {
    }

    /** Mốc mở cửa được nhận, mốc đóng cửa không nhận; hỗ trợ quán mở qua nửa đêm. */
    public static void validatePickup(OffsetDateTime pickup, OffsetDateTime now,
                                      LocalTime open, LocalTime close) {
        LocalTime time = pickup.atZoneSameInstant(ZoneId.of("Asia/Ho_Chi_Minh")).toLocalTime();
        boolean within = open.equals(close) || (open.isBefore(close)
                ? !time.isBefore(open) && time.isBefore(close)
                : !time.isBefore(open) || time.isBefore(close));
        if (!pickup.isAfter(now) || !within) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Giờ lấy món phải ở tương lai và trong giờ mở cửa");
        }
    }

    /** Cùng award_points ở V7: chia số nguyên VND, bỏ phần dư, không làm tròn lên. */
    public static long estimatedPoints(long total, long vndPerPoint) {
        if (vndPerPoint <= 0) {
            throw new AppException(ErrorCode.SETTING_MISSING, "Chưa cấu hình số tiền cho một điểm");
        }
        return Math.max(0L, total) / vndPerPoint;
    }

    /** Tiến độ từ ngưỡng hạng hiện tại đến hạng kế; % nguyên làm tròn xuống, chặn [0,100]. */
    public static int progress(long spent, long currentThreshold, Long nextThreshold) {
        if (nextThreshold == null) {
            return 100;
        }
        long range = nextThreshold - currentThreshold;
        if (range <= 0) {
            return 100;
        }
        return BigInteger.valueOf(Math.max(0L, spent - currentThreshold))
                .multiply(BigInteger.valueOf(100)).divide(BigInteger.valueOf(range))
                .min(BigInteger.valueOf(100)).intValueExact();
    }
}
