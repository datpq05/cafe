package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.OptionGroupKind;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.dto.request.OrderItemRequest;
import com.artisan.cafe.dto.response.MenuOptionGroupResponse;
import com.artisan.cafe.dto.response.OptionValueResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.model.OrderItemOption;
import com.artisan.cafe.repository.OrderCatalogReader;
import com.artisan.cafe.repository.OrderCatalogReader.SaleVariant;
import com.artisan.cafe.utils.DiscountCalculator.OrderLineInput;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Kiểm tra dòng món theo luật nhóm tùy chọn rồi dựng entity. Chỉ nhận mã món và mã tùy chọn:
 * tên, giá do database điền khi ghi.
 */
@Component
@RequiredArgsConstructor
public class OrderItemAssembler {

    private final OrderCatalogReader catalog;

    public List<OrderItem> build(List<OrderItemRequest> lines, OrderChannel channel) {
        resolve(lines, channel);

        List<OrderItem> built = new ArrayList<>();
        for (OrderItemRequest line : lines) {
            OrderItem item = new OrderItem();
            item.setVariantId(line.getVariantId());
            item.setQuantity(line.getQuantity());
            item.setNote(blankToNull(line.getNote()));
            for (Long valueId : line.getOptionValueIds()) {
                OrderItemOption option = new OrderItemOption();
                option.setItem(item);
                option.setOptionValueId(valueId);
                item.getOptions().add(option);
            }
            built.add(item);
        }
        return built;
    }

    public List<OrderLineInput> resolve(List<OrderItemRequest> lines, OrderChannel channel) {
        var variants = catalog.saleVariants(variantIds(lines), channel);
        var groups = catalog.optionGroups(variants.values().stream().map(SaleVariant::getProductId).distinct().toList());
        try {
        List<OrderLineInput> resolved = lines.stream().map(line -> {
            SaleVariant variant = variants.get(line.getVariantId());
            if (variant == null) {
                throw invalid("Món không tồn tại");
            }
            if (!variant.isActive()) {
                throw new AppException(ErrorCode.PRODUCT_UNAVAILABLE, variant.getName() + " không còn bán");
            }
            if (!variant.isSellsInChannel()) {
                throw new AppException(ErrorCode.PRODUCT_UNAVAILABLE, variant.getName() + " không bán ở kênh này");
            }
            if (!variant.isWindowOpen()) {
                throw new AppException(ErrorCode.PRODUCT_OUTSIDE_SALE_WINDOW,
                        variant.getName() + " không bán ngoài khung giờ đã đặt");
            }
            return priceLine(line, variant, groups.getOrDefault(variant.getProductId(), List.of()));
        }).toList();
        long subtotal = 0;
        for (OrderLineInput line : resolved) {
            subtotal = Math.addExact(subtotal, line.lineTotal());
        }
        return resolved;
        } catch (ArithmeticException e) {
            throw invalid("Tổng tiền vượt giới hạn hỗ trợ");
        }
    }

    public void requireInStock(List<OrderItemRequest> lines, OrderChannel channel) {
        List<String> unavailable = catalog.productsOutOfStock(lines, channel.name());
        if (!unavailable.isEmpty()) {
            throw new AppException(ErrorCode.PRODUCT_UNAVAILABLE, "Hết hàng: " + String.join(", ", unavailable));
        }
    }

    public List<String> stockWarnings(List<OrderItemRequest> lines, OrderChannel channel) {
        return catalog.productsOutOfStock(lines, channel.name());
    }

    private static List<Long> variantIds(List<OrderItemRequest> lines) {
        return lines.stream().map(OrderItemRequest::getVariantId).distinct().toList();
    }

    private static OrderLineInput priceLine(OrderItemRequest line, SaleVariant variant,
                                            List<MenuOptionGroupResponse> groups) {
        Set<Long> chosen = new HashSet<>(line.getOptionValueIds());
        if (chosen.size() != line.getOptionValueIds().size()) {
            throw invalid("Tùy chọn bị chọn trùng");
        }
        long optionsPrice = 0L;
        List<Long> toppings = new ArrayList<>();
        Map<Long, Integer> perGroup = new HashMap<>();
        for (MenuOptionGroupResponse group : groups) {
            for (OptionValueResponse value : group.getValues()) {
                if (!chosen.remove(value.getId())) {
                    continue;
                }
                if (!value.isAvailable()) {
                    throw new AppException(ErrorCode.OPTION_UNAVAILABLE, value.getName() + " đã hết");
                }
                perGroup.merge(group.getId(), 1, Integer::sum);
                optionsPrice = Math.addExact(optionsPrice, value.getPrice());
                if (group.getKind() == OptionGroupKind.TOPPING) {
                    toppings.add(value.getPrice());
                }
            }
        }
        if (!chosen.isEmpty()) {
            throw invalid("Tùy chọn không tồn tại hoặc không dùng cho món này");
        }
        for (MenuOptionGroupResponse rule : groups) {
            int count = perGroup.getOrDefault(rule.getId(), 0);
            if (count < rule.getMinSelect()) {
                throw invalid("Chọn tối thiểu " + rule.getMinSelect() + " cho " + rule.getName());
            }
            if (count > rule.getMaxSelect()) {
                throw invalid("Chọn tối đa " + rule.getMaxSelect() + " cho " + rule.getName());
            }
        }
        return new OrderLineInput(line.getVariantId(), variant.getProductId(), variant.getCategoryId(),
                line.getQuantity(), variant.getPrice(), optionsPrice, toppings);
    }

    private static AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_INPUT, message);
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
