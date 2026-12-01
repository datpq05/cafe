package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.dto.request.OrderItemRequest;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.model.OrderItem;
import com.artisan.cafe.model.OrderItemOption;
import com.artisan.cafe.repository.OrderCatalogReader;
import com.artisan.cafe.repository.OrderCatalogReader.OptionGroupRule;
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

    public List<OrderItem> build(List<OrderItemRequest> lines) {
        Set<Long> variantIds = new HashSet<>();
        Set<Long> valueIds = new HashSet<>();
        for (OrderItemRequest line : lines) {
            variantIds.add(line.getVariantId());
            valueIds.addAll(line.getOptionValueIds());
        }
        Map<Long, Long> products = catalog.productByVariant(variantIds);
        Map<Long, Long> groupByValue = valueIds.isEmpty() ? Map.of() : catalog.groupByValue(valueIds);
        Map<Long, List<OptionGroupRule>> rulesByProduct = new HashMap<>();

        List<OrderItem> built = new ArrayList<>();
        for (OrderItemRequest line : lines) {
            Long productId = products.get(line.getVariantId());
            if (productId == null) {
                throw invalid("Món không tồn tại");
            }
            List<OptionGroupRule> rules = rulesByProduct.computeIfAbsent(productId, catalog::groupsOfProduct);
            checkOptions(line.getOptionValueIds(), rules, groupByValue);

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

    private static void checkOptions(List<Long> chosen, List<OptionGroupRule> rules, Map<Long, Long> groupByValue) {
        if (new HashSet<>(chosen).size() != chosen.size()) {
            throw invalid("Tùy chọn bị chọn trùng");
        }
        Map<Long, Integer> perGroup = new HashMap<>();
        for (Long valueId : chosen) {
            Long group = groupByValue.get(valueId);
            if (group == null) {
                throw invalid("Tùy chọn không tồn tại");
            }
            if (rules.stream().noneMatch(r -> r.getId() == group)) {
                throw invalid("Tùy chọn không dùng cho món này");
            }
            perGroup.merge(group, 1, Integer::sum);
        }
        for (OptionGroupRule rule : rules) {
            int count = perGroup.getOrDefault(rule.getId(), 0);
            if (count < rule.getMinSelect()) {
                throw invalid("Chọn tối thiểu " + rule.getMinSelect() + " cho " + rule.getName());
            }
            if (count > rule.getMaxSelect()) {
                throw invalid("Chọn tối đa " + rule.getMaxSelect() + " cho " + rule.getName());
            }
        }
    }

    private static AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_INPUT, message);
    }

    static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
