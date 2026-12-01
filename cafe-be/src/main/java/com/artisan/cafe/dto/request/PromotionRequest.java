package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.PromotionKind;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PromotionRequest {

    @Size(max = 100, message = "Mã khuyến mãi quá dài")
    private String code;

    @NotBlank(message = "Tên chương trình không được trống")
    @Size(max = 200, message = "Tên chương trình quá dài")
    private String name;

    @NotNull(message = "Cần chọn loại khuyến mãi")
    private PromotionKind kind;

    private Long value;

    private Map<String, Object> rule = new LinkedHashMap<>();

    @Min(value = 1, message = "Giảm tối đa phải lớn hơn 0")
    private Long maxDiscount;

    @Min(value = 0, message = "Đơn tối thiểu không được âm")
    private long minOrder;

    private Long minTierId;
    private Boolean forDineIn = Boolean.TRUE;
    private Boolean forTakeaway = Boolean.TRUE;
    private boolean stackable;

    @NotNull(message = "Cần chọn thời điểm bắt đầu")
    private OffsetDateTime startsAt;

    @NotNull(message = "Cần chọn thời điểm kết thúc")
    private OffsetDateTime endsAt;

    private List<Integer> weekdays;
    private LocalTime timeFrom;
    private LocalTime timeTo;

    @Min(value = 1, message = "Tổng lượt dùng phải lớn hơn 0")
    private Integer usageLimit;

    @Min(value = 1, message = "Lượt dùng mỗi khách phải lớn hơn 0")
    private Integer perCustomerLimit;

    private Boolean active = Boolean.TRUE;
    private List<Long> productIds;
    private List<Long> categoryIds;
}
