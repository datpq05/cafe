package com.artisan.cafe.dto.response;

import com.artisan.cafe.common.enums.ProductStatus;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class ProductResponse {

    private Long id;
    private String sku;
    private String name;
    private String description;
    private String imageUrl;
    private String badge;
    private ProductStatus status;
    @Schema(description = "Đang bán theo trạng thái, khung giờ và size; có thể còn giới hạn theo kênh hoặc tồn kho")
    private boolean availableForSale;
    private Long categoryId;
    private String categoryName;
    private List<VariantResponse> variants;
    private List<MenuOptionGroupResponse> optionGroups = List.of();
}
