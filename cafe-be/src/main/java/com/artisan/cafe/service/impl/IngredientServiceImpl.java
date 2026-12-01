package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.IngredientKind;
import com.artisan.cafe.common.enums.StockState;
import com.artisan.cafe.dto.request.IngredientRequest;
import com.artisan.cafe.dto.request.PurchaseUnitItemRequest;
import com.artisan.cafe.dto.request.PurchaseUnitsRequest;
import com.artisan.cafe.dto.response.IngredientMovementHistoryResponse;
import com.artisan.cafe.dto.response.IngredientResponse;
import com.artisan.cafe.dto.response.IngredientSuggestionResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.InventoryMapper;
import com.artisan.cafe.model.Ingredient;
import com.artisan.cafe.model.PurchaseUnit;
import com.artisan.cafe.repository.IngredientRepository;
import com.artisan.cafe.repository.InventoryReader;
import com.artisan.cafe.repository.InventoryReader.IngredientStatusRow;
import com.artisan.cafe.repository.PurchaseUnitRepository;
import com.artisan.cafe.service.IngredientService;
import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
@PreAuthorize("hasAuthority('STOCK_MANAGE')")
public class IngredientServiceImpl implements IngredientService {

    private final IngredientRepository ingredients;
    private final PurchaseUnitRepository purchaseUnits;
    private final InventoryReader reader;
    private final InventoryMapper mapper;
    private final EntityManager em;

    @Override
    public PageResponse<IngredientResponse> list(StockState state, IngredientKind kind, String q, int page, int size) {
        PageResponse<IngredientStatusRow> found = reader.searchIngredients(state, kind, q, page, size);
        List<Long> ids = found.getItems().stream().map(IngredientStatusRow::getId).toList();
        Map<Long, List<PurchaseUnit>> unitsByIng = ids.isEmpty() ? Map.of()
                : purchaseUnits.findByIngredientIdInOrderByIngredientIdAscFactorAscIdAsc(ids).stream()
                .collect(Collectors.groupingBy(PurchaseUnit::getIngredientId));
        List<IngredientResponse> items = found.getItems().stream().map(row -> {
            IngredientResponse res = mapper.toIngredient(row);
            res.setPurchaseUnits(mapper.toPurchaseUnits(unitsByIng.getOrDefault(row.getId(), List.of())));
            return res;
        }).toList();
        return new PageResponse<>(items, found.getPage(), found.getSize(), found.getTotal());
    }

    @Override
    public IngredientResponse get(long id) {
        IngredientStatusRow row = reader.findIngredientStatus(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nguyên liệu"));
        IngredientResponse res = mapper.toIngredient(row);
        res.setPurchaseUnits(mapper.toPurchaseUnits(purchaseUnits.findByIngredientIdOrderByFactorAscIdAsc(id)));
        return res;
    }

    @Override
    public IngredientMovementHistoryResponse movements(long id, int page, int size) {
        Ingredient ing = ingredients.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nguyên liệu"));
        var history = reader.findMovements(id, page, size);
        var p = history.getPage();
        return new IngredientMovementHistoryResponse(
                new PageResponse<>(mapper.toMovements(p.getItems()), p.getPage(), p.getSize(), p.getTotal()),
                history.getTotalQuantity(),
                history.getTotalValue(),
                ing.getOnHand(),
                ing.getStockValue());
    }

    @Override
    @Transactional
    public IngredientResponse create(IngredientRequest request) {
        if ((request.getOnHand() != null && request.getOnHand().compareTo(BigDecimal.ZERO) != 0)
                || (request.getStockValue() != null && request.getStockValue() != 0)) {
            throw new AppException(ErrorCode.STOCK_DIRECT_EDIT, "Tồn đầu phải nhập bằng phiếu kho");
        }
        Ingredient ing = new Ingredient();
        apply(ing, request);
        ingredients.saveAndFlush(ing);
        em.refresh(ing);
        return get(ing.getId());
    }

    @Override
    @Transactional
    public IngredientResponse update(long id, IngredientRequest request) {
        Ingredient ing = ingredients.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nguyên liệu"));
        if (ing.getUnit() != request.getUnit() && reader.hasMovements(id)) {
            throw new AppException(ErrorCode.INGREDIENT_UNIT_LOCKED,
                    "Nguyên liệu đã có biến động kho, không thể đổi đơn vị");
        }
        apply(ing, request);
        ingredients.saveAndFlush(ing);
        return get(id);
    }

    @Override
    @Transactional
    public IngredientResponse replacePurchaseUnits(long id, PurchaseUnitsRequest request) {
        if (!ingredients.existsById(id)) {
            throw new NotFoundException("Không tìm thấy nguyên liệu");
        }
        Set<String> names = new HashSet<>();
        for (PurchaseUnitItemRequest u : request.getUnits()) {
            if (!names.add(u.getName().trim().toLowerCase(Locale.ROOT))) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Trùng tên đơn vị nhập: " + u.getName());
            }
        }
        List<PurchaseUnit> existing = purchaseUnits.findByIngredientIdOrderByFactorAscIdAsc(id);
        Map<Long, PurchaseUnit> byId = new LinkedHashMap<>();
        Map<String, PurchaseUnit> byName = new LinkedHashMap<>();
        for (PurchaseUnit pu : existing) {
            byId.put(pu.getId(), pu);
            byName.put(pu.getName().trim().toLowerCase(Locale.ROOT), pu);
        }
        Set<Long> kept = new HashSet<>();
        for (PurchaseUnitItemRequest req : request.getUnits()) {
            PurchaseUnit target = req.getId() != null ? byId.get(req.getId())
                    : byName.get(req.getName().trim().toLowerCase(Locale.ROOT));
            if (target == null) {
                target = new PurchaseUnit();
                target.setIngredientId(id);
            } else {
                kept.add(target.getId());
            }
            target.setName(req.getName().trim());
            target.setFactor(req.getFactor());
            purchaseUnits.save(target);
        }
        List<PurchaseUnit> toDelete = new ArrayList<>();
        for (PurchaseUnit pu : existing) {
            if (!kept.contains(pu.getId())) {
                toDelete.add(pu);
            }
        }
        if (!toDelete.isEmpty()) {
            purchaseUnits.deleteAll(toDelete);
        }
        purchaseUnits.flush();
        return get(id);
    }

    @Override
    public List<IngredientSuggestionResponse> suggestions() {
        return mapper.toSuggestions(reader.findReorderSuggestions());
    }

    private static void apply(Ingredient ing, IngredientRequest request) {
        ing.setCode(request.getCode().trim());
        ing.setName(request.getName().trim());
        ing.setKind(request.getKind());
        ing.setUnit(request.getUnit());
        ing.setMinStock(request.getMinStock() == null ? BigDecimal.ZERO : request.getMinStock());
        ing.setWasteLimitPercent(request.getWasteLimitPercent() == null ? BigDecimal.ZERO : request.getWasteLimitPercent());
        ing.setActive(!Boolean.FALSE.equals(request.getActive()));
    }
}
