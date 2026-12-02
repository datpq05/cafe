package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.ProductStatus;
import com.artisan.cafe.common.enums.Station;
import com.artisan.cafe.dto.request.CategoryOrderRequest;
import com.artisan.cafe.dto.request.CategoryRequest;
import com.artisan.cafe.dto.request.OptionGroupRequest;
import com.artisan.cafe.dto.request.OptionValueRequest;
import com.artisan.cafe.dto.request.ProductAdminRequest;
import com.artisan.cafe.dto.request.VariantRequest;
import com.artisan.cafe.dto.response.AdminProductResponse;
import com.artisan.cafe.dto.response.AdminVariantResponse;
import com.artisan.cafe.dto.response.CategoryResponse;
import com.artisan.cafe.dto.response.OptionGroupResponse;
import com.artisan.cafe.dto.response.OptionValueResponse;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.MenuMapper;
import com.artisan.cafe.mapper.ProductAdminMapper;
import com.artisan.cafe.model.Category;
import com.artisan.cafe.model.OptionGroup;
import com.artisan.cafe.model.OptionValue;
import com.artisan.cafe.model.Product;
import com.artisan.cafe.model.ProductVariant;
import com.artisan.cafe.repository.CategoryRepository;
import com.artisan.cafe.repository.OptionGroupRepository;
import com.artisan.cafe.repository.OptionValueRepository;
import com.artisan.cafe.repository.ProductAdminReader;
import com.artisan.cafe.repository.ProductAdminReader.VariantCostRow;
import com.artisan.cafe.repository.ProductRepository;
import com.artisan.cafe.repository.ProductVariantRepository;
import com.artisan.cafe.service.ProductAdminService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
public class ProductAdminServiceImpl implements ProductAdminService {

    private static final int MAX_PAGE_SIZE = 100;
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final OptionGroupRepository optionGroups;
    private final OptionValueRepository optionValues;
    private final ProductAdminReader reader;
    private final ProductAdminMapper adminMapper;
    private final MenuMapper menuMapper;
    private final EntityManager em;

    @Override
    public List<CategoryResponse> listCategories() {
        return menuMapper.toCategories(categories.findAllByOrderByDisplayOrderAscIdAsc());
    }

    @Override
    @Transactional
    public CategoryResponse createCategory(CategoryRequest request) {
        Category cat = new Category();
        applyCategory(cat, request);
        categories.saveAndFlush(cat);
        return menuMapper.toCategory(cat);
    }

    @Override
    @Transactional
    public CategoryResponse updateCategory(long id, CategoryRequest request) {
        Category cat = categories.findById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy danh mục"));
        applyCategory(cat, request);
        categories.saveAndFlush(cat);
        return menuMapper.toCategory(cat);
    }

    @Override
    @Transactional
    public List<CategoryResponse> reorderCategories(CategoryOrderRequest request) {
        Map<Long, Category> byId = new LinkedHashMap<>();
        categories.findAllById(request.getCategoryIds()).forEach(c -> byId.put(c.getId(), c));
        int order = 1;
        for (Long id : request.getCategoryIds()) {
            Category cat = byId.get(id);
            if (cat == null) {
                throw new NotFoundException("Không tìm thấy danh mục " + id);
            }
            cat.setDisplayOrder(order++);
        }
        categories.flush();
        return listCategories();
    }

    @Override
    public PageResponse<AdminProductResponse> listProducts(ProductStatus status, Long categoryId, String q,
                                                           int page, int size) {
        Specification<Product> spec = (root, query, cb) -> {
            List<Predicate> all = new ArrayList<>();
            if (status != null) {
                all.add(cb.equal(root.get("status"), status));
            }
            if (categoryId != null) {
                all.add(cb.equal(root.get("category").get("id"), categoryId));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase(Locale.ROOT)
                        .replace("!", "!!").replace("%", "!%").replace("_", "!_") + "%";
                all.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern, '!'),
                        cb.like(cb.lower(root.get("sku")), pattern, '!')));
            }
            return cb.and(all.toArray(Predicate[]::new));
        };
        Page<Product> found = products.findAll(spec, PageRequest.of(
                Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE),
                Sort.by(Sort.Order.asc("id"))));
        List<Product> content = found.getContent();
        if (content.isEmpty()) {
            return new PageResponse<>(found, List.of());
        }
        List<Long> productIds = content.stream().map(Product::getId).toList();
        List<Long> variantIds = content.stream()
                .flatMap(p -> p.getVariants().stream())
                .map(ProductVariant::getId)
                .toList();
        Map<Long, VariantCostRow> costs = reader.findVariantCosts(variantIds);
        Map<Long, List<Long>> groupsByProduct = reader.findOptionGroupIdsByProducts(productIds);
        List<AdminProductResponse> mapped = content.stream()
                .map(p -> enrich(p, p.getVariants(), costs, groupsByProduct.getOrDefault(p.getId(), List.of())))
                .toList();
        return new PageResponse<>(found, mapped);
    }

    @Override
    public AdminProductResponse getProduct(long id) {
        Product product = products.findWithCategoryById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món"));
        return loadEnriched(product);
    }

    @Override
    @Transactional
    public AdminProductResponse createProduct(ProductAdminRequest request) {
        Category category = categories.findById(request.getCategoryId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy danh mục"));
        validateProductRules(request);
        Product product = new Product();
        applyProduct(product, category, request);
        products.saveAndFlush(product);

        for (VariantRequest vr : request.getVariants()) {
            ProductVariant v = new ProductVariant();
            v.setProduct(product);
            v.setName(vr.getName().trim());
            v.setPrice(vr.getPrice());
            v.setActive(!Boolean.FALSE.equals(vr.getActive()));
            variants.save(v);
        }
        variants.flush();
        reader.replaceOptionGroups(product.getId(), request.getOptionGroupIds());
        em.refresh(product);
        return loadEnriched(product);
    }

    @Override
    @Transactional
    public AdminProductResponse updateProduct(long id, ProductAdminRequest request) {
        if (request.getUpdatedAt() == null) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Cần gửi updatedAt để chống ghi đè");
        }
        Product product = products.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món"));
        if (!product.getUpdatedAt().toInstant().truncatedTo(ChronoUnit.MICROS)
                .equals(request.getUpdatedAt().toInstant().truncatedTo(ChronoUnit.MICROS))) {
            throw new AppException(ErrorCode.STALE_DATA, "Món đã bị người khác cập nhật, hãy tải lại");
        }
        Category category = categories.findById(request.getCategoryId())
                .orElseThrow(() -> new NotFoundException("Không tìm thấy danh mục"));
        validateProductRules(request);

        applyProduct(product, category, request);

        List<ProductVariant> existing = variants.findByProductIdOrderByIdAsc(id);
        Map<Long, ProductVariant> byId = new LinkedHashMap<>();
        Map<String, ProductVariant> byName = new LinkedHashMap<>();
        for (ProductVariant pv : existing) {
            byId.put(pv.getId(), pv);
            byName.put(pv.getName().toLowerCase(Locale.ROOT), pv);
        }
        Set<Long> keptIds = new HashSet<>();
        for (VariantRequest vr : request.getVariants()) {
            ProductVariant target = vr.getId() != null ? byId.get(vr.getId())
                    : byName.get(vr.getName().trim().toLowerCase(Locale.ROOT));
            if (target == null) {
                target = new ProductVariant();
                target.setProduct(product);
            } else {
                keptIds.add(target.getId());
            }
            target.setName(vr.getName().trim());
            target.setPrice(vr.getPrice());
            target.setActive(!Boolean.FALSE.equals(vr.getActive()));
            variants.save(target);
        }
        for (ProductVariant pv : existing) {
            if (!keptIds.contains(pv.getId())) {
                pv.setActive(false);
            }
        }
        variants.flush();
        reader.replaceOptionGroups(id, request.getOptionGroupIds());
        em.flush();
        products.touch(id);
        em.refresh(product);
        return loadEnriched(product);
    }

    @Override
    @Transactional
    public AdminProductResponse duplicateProduct(long id) {
        Product src = products.findWithCategoryById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món"));
        List<ProductVariant> srcVariants = variants.findByProductIdOrderByIdAsc(id);

        Product copy = new Product();
        copy.setCategory(src.getCategory());
        copy.setSku(nextCopySku(src.getSku()));
        copy.setName(src.getName() + " (Bản sao)");
        copy.setDescription(src.getDescription());
        copy.setImageUrl(src.getImageUrl());
        copy.setCalories(src.getCalories());
        copy.setBadge(src.getBadge());
        copy.setStation(src.getStation());
        copy.setStatus(ProductStatus.INACTIVE);
        copy.setSellDineIn(src.isSellDineIn());
        copy.setSellTakeaway(src.isSellTakeaway());
        copy.setAutoSoldOut(src.isAutoSoldOut());
        copy.setAvailableFrom(src.getAvailableFrom());
        copy.setAvailableTo(src.getAvailableTo());
        products.saveAndFlush(copy);

        for (ProductVariant sv : srcVariants) {
            ProductVariant nv = new ProductVariant();
            nv.setProduct(copy);
            nv.setName(sv.getName());
            nv.setPrice(sv.getPrice());
            nv.setActive(sv.isActive());
            variants.saveAndFlush(nv);
            reader.copyRecipes(sv.getId(), nv.getId());
        }
        reader.copyOptionGroups(src.getId(), copy.getId());
        em.refresh(copy);
        return loadEnriched(copy);
    }

    @Override
    @Transactional
    public void deleteProduct(long id) {
        Product product = products.findForUpdate(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy món"));
        if (reader.hasOrderItems(id)) {
            throw new AppException(ErrorCode.PRODUCT_HAS_ORDERS, "Món đã có đơn, hãy chuyển sang ngừng bán");
        }
        List<ProductVariant> pvs = variants.findByProductIdOrderByIdAsc(id);
        variants.deleteAll(pvs);
        variants.flush();
        products.delete(product);
        products.flush();
    }

    @Override
    public List<OptionGroupResponse> listOptionGroups() {
        return adminMapper.toOptionGroups(optionGroups.findAllByOrderByIdAsc());
    }

    @Override
    @Transactional
    public OptionGroupResponse createOptionGroup(OptionGroupRequest request) {
        validateOptionGroup(request);
        OptionGroup group = new OptionGroup();
        applyOptionGroup(group, request);
        optionGroups.saveAndFlush(group);
        return adminMapper.toOptionGroup(group);
    }

    @Override
    @Transactional
    public OptionGroupResponse updateOptionGroup(long id, OptionGroupRequest request) {
        validateOptionGroup(request);
        OptionGroup group = optionGroups.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy nhóm tùy chọn"));
        applyOptionGroup(group, request);
        optionGroups.saveAndFlush(group);
        return adminMapper.toOptionGroup(group);
    }

    @Override
    public List<OptionValueResponse> listOptionValues(Long groupId) {
        List<OptionValue> list = groupId == null
                ? optionValues.findAllByOrderByGroupIdAscDisplayOrderAscIdAsc()
                : optionValues.findByGroupIdOrderByDisplayOrderAscIdAsc(groupId);
        return adminMapper.toOptionValues(list);
    }

    @Override
    @Transactional
    public OptionValueResponse createOptionValue(OptionValueRequest request) {
        if (!optionGroups.existsById(request.getGroupId())) {
            throw new NotFoundException("Không tìm thấy nhóm tùy chọn");
        }
        OptionValue value = new OptionValue();
        applyOptionValue(value, request);
        optionValues.saveAndFlush(value);
        return adminMapper.toOptionValue(value);
    }

    @Override
    @Transactional
    public OptionValueResponse updateOptionValue(long id, OptionValueRequest request) {
        OptionValue value = optionValues.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy tùy chọn"));
        if (!optionGroups.existsById(request.getGroupId())) {
            throw new NotFoundException("Không tìm thấy nhóm tùy chọn");
        }
        applyOptionValue(value, request);
        optionValues.saveAndFlush(value);
        return adminMapper.toOptionValue(value);
    }

    private AdminProductResponse loadEnriched(Product product) {
        List<ProductVariant> pvs = variants.findByProductIdOrderByIdAsc(product.getId());
        List<Long> varIds = pvs.stream().map(ProductVariant::getId).toList();
        Map<Long, VariantCostRow> costs = reader.findVariantCosts(varIds);
        List<Long> groupIds = reader.findOptionGroupIds(product.getId());
        return enrich(product, pvs, costs, groupIds);
    }

    private AdminProductResponse enrich(Product product, List<ProductVariant> pvs,
                                        Map<Long, VariantCostRow> costs, List<Long> groupIds) {
        AdminProductResponse res = adminMapper.toProduct(product);
        List<AdminVariantResponse> varDtos = new ArrayList<>(pvs.size());
        for (ProductVariant pv : pvs) {
            AdminVariantResponse vr = adminMapper.toVariant(pv);
            VariantCostRow cost = costs.get(pv.getId());
            long dineInCost = cost == null ? 0 : cost.getDineInCost();
            long takeawayCost = cost == null ? 0 : cost.getTakeawayCost();
            vr.setDineInCost(dineInCost);
            vr.setTakeawayCost(takeawayCost);
            vr.setDineInCostPercent(costPercent(dineInCost, pv.getPrice()));
            vr.setTakeawayCostPercent(costPercent(takeawayCost, pv.getPrice()));
            varDtos.add(vr);
        }
        res.setVariants(varDtos);
        res.setOptionGroupIds(groupIds);
        return res;
    }

    private static BigDecimal costPercent(long cost, long price) {
        if (price <= 0) {
            return BigDecimal.ZERO;
        }
        return BigDecimal.valueOf(cost).multiply(HUNDRED)
                .divide(BigDecimal.valueOf(price), 1, RoundingMode.HALF_UP);
    }

    private static void validateProductRules(ProductAdminRequest request) {
        Set<String> names = new HashSet<>();
        boolean hasActive = false;
        for (VariantRequest vr : request.getVariants()) {
            String key = vr.getName().trim().toLowerCase(Locale.ROOT);
            if (!names.add(key)) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Tên size bị trùng: " + vr.getName());
            }
            if (!Boolean.FALSE.equals(vr.getActive())) {
                hasActive = true;
            }
        }
        ProductStatus status = request.getStatus() == null ? ProductStatus.ACTIVE : request.getStatus();
        if (status == ProductStatus.ACTIVE && !hasActive) {
            throw new AppException(ErrorCode.PRODUCT_NO_ACTIVE_VARIANT,
                    "Món đang bán phải có ít nhất một size đang mở");
        }
        if ((request.getAvailableFrom() == null) != (request.getAvailableTo() == null)) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Khung giờ bán phải có cả giờ bắt đầu và kết thúc");
        }
        if (request.getAvailableFrom() != null) {
            if (request.getAvailableFrom().isAfter(request.getAvailableTo())) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Giờ kết thúc phải từ giờ bắt đầu trở đi trong cùng ngày");
            }
            if (request.getAvailableFrom().getNano() % 1_000 != 0 || request.getAvailableTo().getNano() % 1_000 != 0) {
                throw new AppException(ErrorCode.INVALID_INPUT, "Khung giờ bán chỉ nhận tối đa 6 chữ số phần lẻ của giây");
            }
        }
    }

    private static void validateOptionGroup(OptionGroupRequest request) {
        if (request.getMaxSelect() < request.getMinSelect()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Số chọn tối đa phải lớn hơn hoặc bằng tối thiểu");
        }
    }

    private static void applyCategory(Category cat, CategoryRequest request) {
        cat.setName(request.getName().trim());
        cat.setDescription(OrderItemAssembler.blankToNull(request.getDescription()));
        cat.setImageUrl(OrderItemAssembler.blankToNull(request.getImageUrl()));
        cat.setDisplayOrder(request.getDisplayOrder());
        cat.setActive(!Boolean.FALSE.equals(request.getActive()));
    }

    private static void applyProduct(Product p, Category category, ProductAdminRequest request) {
        p.setCategory(category);
        p.setSku(request.getSku().trim());
        p.setName(request.getName().trim());
        p.setDescription(OrderItemAssembler.blankToNull(request.getDescription()));
        p.setImageUrl(OrderItemAssembler.blankToNull(request.getImageUrl()));
        p.setCalories(request.getCalories());
        p.setBadge(request.getBadge() == null ? null : request.getBadge().name());
        p.setStation(request.getStation() == null ? Station.BAR : request.getStation());
        p.setStatus(request.getStatus() == null ? ProductStatus.ACTIVE : request.getStatus());
        p.setSellDineIn(!Boolean.FALSE.equals(request.getSellDineIn()));
        p.setSellTakeaway(!Boolean.FALSE.equals(request.getSellTakeaway()));
        p.setAutoSoldOut(!Boolean.FALSE.equals(request.getAutoSoldOut()));
        p.setAvailableFrom(request.getAvailableFrom());
        p.setAvailableTo(request.getAvailableTo());
    }

    private static void applyOptionGroup(OptionGroup group, OptionGroupRequest request) {
        group.setName(request.getName().trim());
        group.setKind(request.getKind());
        group.setMinSelect(request.getMinSelect());
        group.setMaxSelect(request.getMaxSelect());
    }

    private static void applyOptionValue(OptionValue value, OptionValueRequest request) {
        value.setGroupId(request.getGroupId());
        value.setName(request.getName().trim());
        value.setPrice(request.getPrice());
        value.setDefault(request.isDefault());
        value.setAvailable(!Boolean.FALSE.equals(request.getAvailable()));
        value.setDisplayOrder(request.getDisplayOrder());
    }

    private String nextCopySku(String baseSku) {
        String candidate = baseSku + "-COPY";
        if (!products.existsBySku(candidate)) {
            return candidate;
        }
        return baseSku + "-COPY-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }
}
