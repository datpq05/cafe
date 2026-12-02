package com.artisan.cafe.dto.request;

import com.artisan.cafe.common.enums.ProductBadge;
import com.artisan.cafe.common.enums.ProductStatus;
import com.artisan.cafe.common.enums.Station;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductAdminRequest {

    @NotNull(message = "Cần chọn danh mục")
    private Long categoryId;

    @NotBlank(message = "Mã món (SKU) không được trống")
    @Size(max = 100, message = "Mã món quá dài")
    private String sku;

    @NotBlank(message = "Tên món không được trống")
    @Size(max = 200, message = "Tên món quá dài")
    private String name;

    private String description;
    private String imageUrl;

    @Min(value = 0, message = "Calo không được âm")
    private Integer calories;

    private ProductBadge badge;
    private Station station = Station.BAR;
    private ProductStatus status = ProductStatus.ACTIVE;
    private Boolean sellDineIn = Boolean.TRUE;
    private Boolean sellTakeaway = Boolean.TRUE;
    private Boolean autoSoldOut = Boolean.TRUE;
    @Schema(type = "string", example = "08:00:00", description = "Giờ bắt đầu tại quán, bao gồm; bỏ cả hai đầu để bán cả ngày")
    private LocalTime availableFrom;
    @Schema(type = "string", example = "12:00:00", description = "Giờ kết thúc tại quán, bao gồm và không trước giờ bắt đầu")
    private LocalTime availableTo;
    private OffsetDateTime updatedAt;

    @NotEmpty(message = "Món phải có ít nhất một size")
    private List<@Valid @NotNull VariantRequest> variants;

    private List<@NotNull Long> optionGroupIds;
}
