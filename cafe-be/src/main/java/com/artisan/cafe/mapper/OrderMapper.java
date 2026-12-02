package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.OrderItemOptionResponse;
import com.artisan.cafe.dto.response.OrderItemResponse;
import com.artisan.cafe.dto.response.OrderPaymentResponse;
import com.artisan.cafe.dto.response.OrderQuoteResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.OrderStatusHistoryResponse;
import com.artisan.cafe.dto.response.PublicOrderItemOptionResponse;
import com.artisan.cafe.dto.response.PublicOrderItemResponse;
import com.artisan.cafe.dto.response.PublicOrderResponse;
import com.artisan.cafe.dto.response.OrderSummaryResponse;
import com.artisan.cafe.dto.response.TrackingStepResponse;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.model.OrderItemOption;
import com.artisan.cafe.model.OrderStatusHistory;
import com.artisan.cafe.repository.OrderPaymentReader.PaymentRow;
import com.artisan.cafe.utils.DiscountCalculator.OrderLineInput;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface OrderMapper {

    @Mapping(target = "variantId", expression = "java(line.variantId())")
    @Mapping(target = "quantity", expression = "java(line.quantity())")
    @Mapping(target = "unitPrice", expression = "java(line.unitTotal())")
    @Mapping(target = "lineTotal", expression = "java(line.lineTotal())")
    OrderQuoteResponse.Line toQuoteLine(OrderLineInput line);

    List<OrderQuoteResponse.Line> toQuoteLines(List<OrderLineInput> lines);

    @Mapping(target = "status", source = "newStatus")
    TrackingStepResponse toTrackingStep(OrderStatusHistory history);

    List<TrackingStepResponse> toTrackingSteps(List<OrderStatusHistory> history);

    @Mapping(target = "tableId", source = "table.id")
    @Mapping(target = "tableCode", source = "table.code")
    OrderSummaryResponse toSummary(Order order);

    List<OrderSummaryResponse> toSummaries(List<Order> orders);

    @Mapping(target = "tableId", source = "table.id")
    @Mapping(target = "tableCode", source = "table.code")
    @Mapping(target = "items", ignore = true)
    @Mapping(target = "history", ignore = true)
    @Mapping(target = "payments", ignore = true)
    @Mapping(target = "warnings", ignore = true)
    @Mapping(target = "guestToken", ignore = true)
    OrderResponse toResponse(Order order);

    @Mapping(target = "tableCode", source = "table.code")
    @Mapping(target = "ordersAhead", ignore = true)
    @Mapping(target = "items", ignore = true)
    @Mapping(target = "timeline", ignore = true)
    @Mapping(target = "estimatedWaitMinutes", ignore = true)
    @Mapping(target = "estimatedPoints", ignore = true)
    PublicOrderResponse toPublic(Order order);

    PublicOrderItemResponse toPublicItem(OrderItem item);

    List<PublicOrderItemResponse> toPublicItems(List<OrderItem> items);

    PublicOrderItemOptionResponse toPublicOption(OrderItemOption option);

    OrderItemResponse toItem(OrderItem item);

    List<OrderItemResponse> toItems(List<OrderItem> items);

    OrderItemOptionResponse toOption(OrderItemOption option);

    @Mapping(target = "changedById", source = "changedBy.id")
    @Mapping(target = "changedByName", source = "changedBy.fullName")
    OrderStatusHistoryResponse toHistory(OrderStatusHistory history);

    List<OrderStatusHistoryResponse> toHistories(List<OrderStatusHistory> history);

    OrderPaymentResponse toPayment(PaymentRow payment);

    List<OrderPaymentResponse> toPayments(List<PaymentRow> payments);
}
