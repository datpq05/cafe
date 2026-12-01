package com.artisan.cafe.dto.request;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class PurchaseUnitsRequest {

    @NotNull(message = "Danh sách đơn vị nhập không được null")
    private List<@Valid @NotNull PurchaseUnitItemRequest> units = new ArrayList<>();
}
