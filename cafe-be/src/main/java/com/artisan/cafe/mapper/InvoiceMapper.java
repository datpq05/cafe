package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.InvoiceDiscountResponse;
import com.artisan.cafe.dto.response.InvoiceResponse;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderDiscount;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface InvoiceMapper {

    @Mapping(target = "orderId", source = "id")
    @Mapping(target = "orderCode", source = "code")
    @Mapping(target = "tableCode", source = "table.code")
    @Mapping(target = "paidTotal", ignore = true)
    @Mapping(target = "refundedTotal", ignore = true)
    @Mapping(target = "netPaidTotal", ignore = true)
    @Mapping(target = "remainingAmount", ignore = true)
    @Mapping(target = "items", ignore = true)
    @Mapping(target = "discounts", ignore = true)
    @Mapping(target = "payments", ignore = true)
    InvoiceResponse toInvoice(Order order);

    InvoiceDiscountResponse toDiscount(OrderDiscount discount);

    List<InvoiceDiscountResponse> toDiscounts(List<OrderDiscount> discounts);
}
