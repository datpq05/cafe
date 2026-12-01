package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.PromotionKind;
import com.artisan.cafe.dto.request.PromotionRequest;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.PromotionResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.PromotionMapper;
import com.artisan.cafe.model.Promotion;
import com.artisan.cafe.repository.ProductAdminReader;
import com.artisan.cafe.repository.PromotionRepository;
import com.artisan.cafe.service.PromotionService;
import com.artisan.cafe.utils.PromotionRuleValidator;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
public class PromotionServiceImpl implements PromotionService {

    private static final int MAX_PAGE_SIZE = 100;

    private final PromotionRepository promotions;
    private final ProductAdminReader reader;
    private final PromotionMapper mapper;
    private final EntityManager em;

    @Override
    public PageResponse<PromotionResponse> list(PromotionKind kind, Boolean active, String q, int page, int size) {
        Specification<Promotion> spec = (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (kind != null) {
                all.add(cb.equal(root.get("kind"), kind));
            }
            if (active != null) {
                all.add(cb.equal(root.get("active"), active));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT)
                        .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
                all.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '!'),
                        cb.like(cb.lower(cb.coalesce(root.get("code"), "")), pattern, '!')));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
        Page<Promotion> found = promotions.findAll(spec, PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by(Sort.Order.desc("id"))));
        List<PromotionResponse> mapped = found.getContent().stream().map(this::enrich).toList();
        return new PageResponse<>(found, mapped);
    }

    @Override
    public PromotionResponse get(long id) {
        Promotion promo = promotions.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khuyến mãi"));
        return enrich(promo);
    }

    @Override
    @Transactional
    public PromotionResponse create(PromotionRequest request) {
        validateRequest(request);
        Promotion promo = new Promotion();
        apply(promo, request);
        promotions.saveAndFlush(promo);
        reader.replacePromotionTargets(promo.getId(), request.getProductIds(), request.getCategoryIds());
        em.refresh(promo);
        return enrich(promo);
    }

    @Override
    @Transactional
    public PromotionResponse update(long id, PromotionRequest request) {
        validateRequest(request);
        Promotion promo = promotions.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khuyến mãi"));
        Map<String, Object> incomingRule = request.getRule() == null ? Map.of() : request.getRule();
        Map<String, Object> existingRule = promo.getRule() == null ? Map.of() : promo.getRule();
        if (promo.getUsedCount() > 0 && (promo.getKind() != request.getKind()
                || !Objects.equals(promo.getValue(), request.getValue())
                || !Objects.equals(existingRule, incomingRule))) {
            throw new AppException(ErrorCode.PROMOTION_IN_USE,
                    "Khuyến mãi đã có lượt sử dụng, không thể đổi loại, giá trị hoặc điều kiện");
        }
        apply(promo, request);
        promotions.saveAndFlush(promo);
        reader.replacePromotionTargets(promo.getId(), request.getProductIds(), request.getCategoryIds());
        em.refresh(promo);
        return enrich(promo);
    }

    @Override
    @Transactional
    public PromotionResponse setActive(long id, boolean active) {
        Promotion promo = promotions.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khuyến mãi"));
        promo.setActive(active);
        promotions.saveAndFlush(promo);
        em.refresh(promo);
        return enrich(promo);
    }

    private PromotionResponse enrich(Promotion promo) {
        PromotionResponse res = mapper.toResponse(promo);
        res.setProductIds(reader.findPromotionProductIds(promo.getId()));
        res.setCategoryIds(reader.findPromotionCategoryIds(promo.getId()));
        return res;
    }

    private static void validateRequest(PromotionRequest request) {
        Map<String, String> errors = PromotionRuleValidator.validate(
                request.getKind(), request.getValue(), request.getRule(),
                request.getStartsAt(), request.getEndsAt(),
                request.getTimeFrom(), request.getTimeTo(), request.getWeekdays());
        if (!errors.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Tham số khuyến mãi chưa hợp lệ", errors);
        }
    }

    private static void apply(Promotion promo, PromotionRequest request) {
        promo.setCode(OrderItemAssembler.blankToNull(request.getCode()));
        promo.setName(request.getName().trim());
        promo.setKind(request.getKind());
        promo.setValue(request.getValue());
        promo.setRule(request.getRule() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(request.getRule()));
        promo.setMaxDiscount(request.getMaxDiscount());
        promo.setMinOrder(request.getMinOrder());
        promo.setMinTierId(request.getMinTierId());
        promo.setForDineIn(!Boolean.FALSE.equals(request.getForDineIn()));
        promo.setForTakeaway(!Boolean.FALSE.equals(request.getForTakeaway()));
        promo.setStackable(request.isStackable());
        promo.setStartsAt(request.getStartsAt());
        promo.setEndsAt(request.getEndsAt());
        promo.setWeekdays(request.getWeekdays() == null || request.getWeekdays().isEmpty()
                ? null : request.getWeekdays().toArray(Integer[]::new));
        promo.setTimeFrom(request.getTimeFrom());
        promo.setTimeTo(request.getTimeTo());
        promo.setUsageLimit(request.getUsageLimit());
        promo.setPerCustomerLimit(request.getPerCustomerLimit());
        promo.setActive(!Boolean.FALSE.equals(request.getActive()));
    }
}
