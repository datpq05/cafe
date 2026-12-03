package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.common.enums.OrderStatus;
import com.artisan.cafe.common.enums.PaymentStatus;
import com.artisan.cafe.common.enums.PromotionKind;
import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.ApplyPromotionRequest;
import com.artisan.cafe.dto.request.ApplyVoucherRequest;
import com.artisan.cafe.dto.request.PosCustomerCreateRequest;
import com.artisan.cafe.dto.request.RedeemPointsRequest;
import com.artisan.cafe.dto.response.AvailablePromotionResponse;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.PublicOrderResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.CustomerMapper;
import com.artisan.cafe.mapper.OrderMapper;
import com.artisan.cafe.model.Customer;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.repository.CustomerRepository;
import com.artisan.cafe.repository.OrderDiscountReader;
import com.artisan.cafe.repository.OrderDiscountReader.AppliedRulePromo;
import com.artisan.cafe.repository.OrderDiscountReader.PromoRow;
import com.artisan.cafe.repository.OrderItemRepository;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.OtpAttempts;
import com.artisan.cafe.repository.PublicOrderReader;
import com.artisan.cafe.service.OrderDiscountService;
import com.artisan.cafe.service.CustomerAuthService;
import com.artisan.cafe.dto.response.CodeSentResponse;
import com.artisan.cafe.utils.DiscountCalculator;
import com.artisan.cafe.utils.DiscountCalculator.OrderLineInput;
import jakarta.persistence.EntityManager;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.support.TransactionTemplate;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrderDiscountServiceImpl implements OrderDiscountService {

    private static final ZoneId STORE_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final OrderRepository orders;
    private final OrderItemRepository items;
    private final CustomerRepository customers;
    private final OrderDiscountReader reader;
    private final PublicOrderReader publicReader;
    private final OtpAttempts otpAttempts;
    private final CustomerMapper customerMapper;
    private final OrderMapper orderMapper;
    private final EntityManager em;
    private final JdbcClient jdbc;
    private final CustomerAuthService customerAuth;
    private final TransactionTemplate transactions;

    @Override
    public long quotePromotion(String code, OrderChannel channel, Long customerId, List<OrderLineInput> lines) {
        if (code == null || code.isBlank()) {
            return 0L;
        }
        return pricePromotion(findPromotion(code, reader.allPromotions()), channel, customerId, lines);
    }

    @Override
    public long quotePoints(Long customerId, long points, long remaining) {
        if (customerId == null) {
            throw new AppException(ErrorCode.PROMO_TIER, "Cần gắn khách hàng trước khi đổi điểm");
        }
        long vndPerPoint = reader.vndPerPointRedeemed();
        if (vndPerPoint <= 0) {
            throw new AppException(ErrorCode.SETTING_MISSING, "Giá trị đổi điểm phải lớn hơn 0");
        }
        // Chia nguyên trước khi nhân: giới hạn số điểm không vượt tiền còn lại, kể cả với Long.MAX_VALUE.
        if (points > remaining / vndPerPoint) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Số điểm đổi vượt quá số tiền còn lại của đơn");
        }
        long balance = customers.findById(customerId).orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"))
                .getPointsBalance();
        if (points > balance) {
            throw new AppException(ErrorCode.POINTS_INSUFFICIENT, "Khách chỉ còn " + balance + " điểm");
        }
        return points * vndPerPoint;
    }

    @Override
    @Transactional
    public void applyCheckoutDiscounts(Order order, String promotionCode, Long points) {
        if (promotionCode != null && !promotionCode.isBlank()) {
            ApplyPromotionRequest promo = new ApplyPromotionRequest();
            promo.setCode(promotionCode);
            applyPromoInternal(order, promo);
            em.refresh(order);
        }
        if (points != null) {
            redeemPointsInternal(order, points);
            em.refresh(order);
        }
    }

    @Override
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public List<CustomerProfileResponse> searchPosCustomers(String q) {
        String needle = q == null ? "" : q.trim();
        return customers.search(needle).stream()
                .limit(30)
                .map(c -> {
                    CustomerProfileResponse res = customerMapper.toProfile(c);
                    otpAttempts.enrichProfileTier(res);
                    return res;
                }).toList();
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public CustomerProfileResponse createPosCustomer(PosCustomerCreateRequest request) {
        boolean[] created = {false};
        CustomerProfileResponse res = transactions.execute(status -> {
            String phone = request.getPhone().trim();
            Customer existing = customers.findByPhone(phone).orElse(null);
            if (existing != null) return posProfile(existing);
            String email = normalizePosEmail(request.getEmail());
            ensureEmailAvailable(email, null);
            Customer c = new Customer();
            c.setFullName(request.getFullName().trim());
            c.setPhone(phone);
            c.setEmail(email);
            c.setRegisteredBy(CurrentUser.staffId());
            c.setActive(true);
            customers.saveAndFlush(c);
            created[0] = true;
            return posProfile(c);
        });
        if (created[0] && res.getEmail() != null) {
            try {
                customerAuth.sendActivationCode(res.getPhone(), res.getEmail());
                res.setActivationEmailSent(true);
            } catch (AppException ex) {
                if (ex.getCode() != ErrorCode.EMAIL_SEND_FAILED) throw ex;
                res.setActivationEmailSent(false);
            }
        }
        return res;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public CustomerProfileResponse updatePosCustomerEmail(long id, String email) {
        CustomerAuthService.PendingActivation[] pending = new CustomerAuthService.PendingActivation[1];
        CustomerProfileResponse res = transactions.execute(status -> {
            Customer c = customers.findForUpdate(id)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
            ensureUnactivated(c);
            String normalized = normalizePosEmail(email);
            ensureEmailAvailable(normalized, id);
            c.setEmail(normalized);
            customers.saveAndFlush(c);
            pending[0] = customerAuth.prepareActivationCode(c.getPhone(), c.getEmail());
            return posProfile(c);
        });
        customerAuth.deliverActivationCode(pending[0]);
        return res;
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public CodeSentResponse resendPosActivation(long id) {
        CustomerAuthService.PendingActivation pending = transactions.execute(status -> {
            Customer c = customers.findForUpdate(id)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
            ensureUnactivated(c);
            if (c.getEmail() == null || c.getEmail().isBlank())
                throw new AppException(ErrorCode.EMAIL_REQUIRED, "Khách chưa có email");
            return customerAuth.prepareActivationCode(c.getPhone(), c.getEmail());
        });
        return customerAuth.deliverActivationCode(pending);
    }

    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public CodeSentResponse verifyPosActivation(long id, String code) {
        Customer customer = customers.findById(id).orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        return customerAuth.verifyAtCounterAndSendActivation(customer.getPhone(), code);
    }

    private CustomerProfileResponse posProfile(Customer c) {
        CustomerProfileResponse res = customerMapper.toProfile(c);
        otpAttempts.enrichProfileTier(res);
        return res;
    }

    private void ensureUnactivated(Customer c) {
        if (c.getActivatedAt() != null || c.getPasswordHash() != null || c.getEmailVerifiedAt() != null)
            throw new AppException(ErrorCode.CUSTOMER_ALREADY_REGISTERED, "Khách đã kích hoạt tài khoản");
    }

    private void ensureEmailAvailable(String email, Long id) {
        if (email != null) customers.findByEmailIgnoreCase(email).ifPresent(c -> {
            if (!c.getId().equals(id)) throw new AppException(ErrorCode.EMAIL_IN_USE, "Email đã được sử dụng");
        });
    }

    private static String normalizePosEmail(String email) {
        return email == null || email.isBlank() ? null : email.trim().toLowerCase(Locale.ROOT);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse attachCustomer(long orderId, Long customerId) {
        Order order = lockOrder(orderId);
        ensureEditable(order);
        if (customerId == null) {
            reader.deleteTierDiscount(orderId);
            order.setCustomerId(null);
            orders.saveAndFlush(order);
        } else {
            Customer customer = customers.findById(customerId)
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
            reader.deleteTierDiscount(orderId);
            order.setCustomerId(customer.getId());
            orders.saveAndFlush(order);
            applyTierIfEligible(orderId, customer.getTotalSpent());
        }
        em.refresh(order);
        return toOrderResponse(order, List.of());
    }

    @Override
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public List<AvailablePromotionResponse> availablePromotions(long orderId) {
        Order order = orders.findById(orderId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
        List<OrderLineInput> lines = reader.orderLines(orderId);
        Customer customer = order.getCustomerId() != null ? customers.findById(order.getCustomerId()).orElse(null) : null;
        ZonedDateTime nowVn = ZonedDateTime.now(STORE_ZONE);

        List<AvailablePromotionResponse> list = new ArrayList<>();
        for (PromoRow promo : reader.allPromotions()) {
            if (!isEligibleForPreview(promo, order, customer, nowVn)) {
                continue;
            }
            long discount = DiscountCalculator.calculate(reader.toSpec(promo), lines);
            if (discount <= 0L) {
                continue;
            }
            AvailablePromotionResponse item = new AvailablePromotionResponse();
            item.setId(promo.id());
            item.setCode(promo.code());
            item.setName(promo.name());
            item.setKind(promo.kind().name());
            item.setStackable(promo.stackable());
            item.setEstimatedDiscount(discount);
            list.add(item);
        }
        list.sort(Comparator.comparingLong(AvailablePromotionResponse::getEstimatedDiscount).reversed()
                .thenComparingLong(AvailablePromotionResponse::getId));
        if (!list.isEmpty()) {
            list.get(0).setBest(true);
        }
        return list;
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse applyPosPromotion(long orderId, ApplyPromotionRequest request) {
        Order order = lockOrder(orderId);
        applyPromoInternal(order, request);
        em.refresh(order);
        return toOrderResponse(order, List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse applyPosBenefits(long orderId, com.artisan.cafe.dto.request.ApplyBenefitsRequest request) {
        boolean hasCode = request.getPromotionCode() != null && !request.getPromotionCode().isBlank();
        int choices = (hasCode ? 1 : 0) + (request.getPromotionId() != null ? 1 : 0)
                + (request.isAutomaticPromotion() ? 1 : 0);
        if (choices > 1 || (choices == 0 && request.getPoints() == null && request.getVoucherCode() == null)) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Chọn ít nhất một ưu đãi và tối đa một khuyến mãi");
        }
        Order order = lockOrder(orderId);
        if (choices == 1) {
            ApplyPromotionRequest promotion = new ApplyPromotionRequest();
            if (hasCode) promotion.setCode(request.getPromotionCode().trim());
            promotion.setPromotionId(request.getPromotionId());
            applyPromoInternal(order, promotion);
            em.refresh(order);
        }
        if (request.getVoucherCode() != null) {
            applyVoucherInternal(order, request.getVoucherCode());
            em.refresh(order);
        }
        if (request.getPoints() != null) {
            redeemPointsInternal(order, request.getPoints());
            em.refresh(order);
        }
        return toOrderResponse(order, List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse removePosPromotion(long orderId, Long promotionId) {
        Order order = lockOrder(orderId);
        removePromoInternal(order, promotionId);
        em.refresh(order);
        return toOrderResponse(order, List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse redeemPosPoints(long orderId, RedeemPointsRequest request) {
        Order order = lockOrder(orderId);
        redeemPointsInternal(order, request.getPoints());
        em.refresh(order);
        return toOrderResponse(order, List.of());
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('ORDER_CREATE')")
    public OrderResponse applyPosVoucher(long orderId, ApplyVoucherRequest request) {
        Order order = lockOrder(orderId);
        applyVoucherInternal(order, request.getCode());
        em.refresh(order);
        return toOrderResponse(order, List.of());
    }

    @Override
    @Transactional
    public PublicOrderResponse applyPublicPromotion(UUID guestToken, ApplyPromotionRequest request) {
        Order order = lockPublicOrder(guestToken);
        applyPromoInternal(order, request);
        em.refresh(order);
        return toPublicOrderResponse(order);
    }

    @Override
    @Transactional
    public PublicOrderResponse removePublicPromotion(UUID guestToken, Long promotionId) {
        Order order = lockPublicOrder(guestToken);
        removePromoInternal(order, promotionId);
        em.refresh(order);
        return toPublicOrderResponse(order);
    }

    @Override
    @Transactional
    public PublicOrderResponse redeemPublicPoints(UUID guestToken, RedeemPointsRequest request) {
        Order order = lockPublicOrder(guestToken);
        if (order.getCustomerId() == null
                || !CurrentUser.customerId().filter(order.getCustomerId()::equals).isPresent()) {
            throw new AccessDeniedException("Cần đăng nhập đúng khách hàng của đơn");
        }
        redeemPointsInternal(order, request.getPoints());
        em.refresh(order);
        return toPublicOrderResponse(order);
    }

    @Override
    @Transactional
    public PublicOrderResponse applyPublicVoucher(UUID guestToken, ApplyVoucherRequest request) {
        Order order = lockPublicOrder(guestToken);
        applyVoucherInternal(order, request.getCode());
        em.refresh(order);
        return toPublicOrderResponse(order);
    }

    @Override
    @Transactional
    public List<String> refreshRulePromotions(long orderId) {
        List<AppliedRulePromo> applied = reader.findAppliedRulePromotions(orderId);
        if (applied.isEmpty()) {
            return List.of();
        }
        Order order = orders.findById(orderId).orElseThrow();
        Map<Long, PromoRow> promoMap = new LinkedHashMap<>();
        reader.allPromotions().forEach(p -> promoMap.put(p.id(), p));
        List<OrderLineInput> lines = reader.orderLines(orderId);
        List<String> warnings = new ArrayList<>();

        for (AppliedRulePromo rulePromo : applied) {
            reader.deletePromotionDiscounts(orderId, rulePromo.promotionId());
            PromoRow promo = promoMap.get(rulePromo.promotionId());
            long nextAmount = promo == null ? 0L : DiscountCalculator.calculate(reader.toSpec(promo), lines);
            if (nextAmount > 0L) {
                reader.insertPromotionDiscount(orderId, rulePromo.promotionId(), nextAmount);
            } else {
                warnings.add("Đã gỡ ưu đãi " + rulePromo.name() + " do đơn không còn đủ điều kiện");
            }
        }
        if (order.getCustomerId() != null) {
            customers.findById(order.getCustomerId())
                    .ifPresent(c -> applyTierIfEligible(orderId, c.getTotalSpent()));
        }
        return warnings;
    }

    private void applyPromoInternal(Order order, ApplyPromotionRequest request) {
        ensureEditable(order);
        List<OrderLineInput> lines = reader.orderLines(order.getId());
        if (lines.isEmpty()) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Đơn chưa có món");
        }
        PromoRow target = resolvePromo(order, request, lines);
        long calculated = pricePromotion(target, order.getChannel(), order.getCustomerId(), lines);
        if (!target.stackable()) {
            reader.deleteTierDiscount(order.getId());
        }
        reader.insertPromotionDiscount(order.getId(), target.id(), calculated);
    }

    private long pricePromotion(PromoRow promo, OrderChannel channel, Long customerId, List<OrderLineInput> lines) {
        var spec = reader.toSpec(promo);
        long subtotal = lines.stream().mapToLong(OrderLineInput::lineTotal).sum();
        long applicable = lines.stream().filter(i -> spec.matches(i.productId(), i.categoryId()))
                .mapToLong(OrderLineInput::lineTotal).sum();
        boolean ruleBased = promo.kind() != PromotionKind.PERCENT && promo.kind() != PromotionKind.FIXED;
        long requested = ruleBased ? DiscountCalculator.calculate(spec, lines) : 0L;
        long amount = reader.quotePromotionAmount(promo.id(), channel, customerId, subtotal, applicable, requested);
        if (ruleBased && amount <= 0L) {
            throw new AppException(ErrorCode.PROMO_NOT_APPLICABLE, "Đơn chưa đủ điều kiện áp dụng " + promo.name());
        }
        return amount;
    }

    private void removePromoInternal(Order order, Long promotionId) {
        ensureEditable(order);
        reader.deletePromotionDiscounts(order.getId(), promotionId);
        if (order.getCustomerId() != null) {
            customers.findById(order.getCustomerId())
                    .ifPresent(c -> applyTierIfEligible(order.getId(), c.getTotalSpent()));
        }
    }

    private void redeemPointsInternal(Order order, long points) {
        ensureEditable(order);
        long remaining = Math.max(0L, order.getSubtotal() - order.getDiscountAmount());
        quotePoints(order.getCustomerId(), points, remaining);
        reader.redeemOrderPoints(order.getCustomerId(), order.getId(), points);
    }

    private void applyVoucherInternal(Order order, UUID code) {
        ensureEditable(order);
        var voucher = reader.findVoucherByCode(code)
                .orElseThrow(() -> new AppException(ErrorCode.REWARD_INVALID, "Mã phiếu quà không tồn tại"));
        if (order.getCustomerId() == null || voucher.customerId() != order.getCustomerId()) {
            throw new AppException(ErrorCode.REWARD_INVALID, "Phiếu quà không thuộc khách hàng của đơn này");
        }
        if (voucher.usedAt() != null || OffsetDateTime.now().isAfter(voucher.expiresAt())) {
            throw new AppException(ErrorCode.REWARD_INVALID, "Phiếu quà đã dùng hoặc đã hết hạn");
        }
        long amount;
        if ("FREE_TOPPING".equals(voucher.rewardKind())) {
            amount = DiscountCalculator.calculate(
                    new DiscountCalculator.PromotionSpec(PromotionKind.FREE_TOPPING, null, Map.of("max", 1),
                            null, 0L, null, null),
                    reader.orderLines(order.getId()));
        } else if ("FREE_DRINK".equals(voucher.rewardKind())) {
            amount = DiscountCalculator.calculate(
                    new DiscountCalculator.PromotionSpec(PromotionKind.FREE_DRINK, null, Map.of("max", 1),
                            null, 0L, null, null),
                    reader.orderLines(order.getId()));
        } else {
            amount = voucher.rewardValue() == null ? 0L : voucher.rewardValue();
        }
        if (amount <= 0L) {
            throw new AppException(ErrorCode.PROMO_NOT_APPLICABLE, "Đơn chưa có món hoặc topping phù hợp cho phiếu quà");
        }
        reader.insertRewardDiscount(order.getId(), voucher.redemptionId(), amount);
    }

    private PromoRow resolvePromo(Order order, ApplyPromotionRequest request, List<OrderLineInput> lines) {
        List<PromoRow> all = reader.allPromotions();
        if (request != null && request.getPromotionId() != null) {
            return all.stream().filter(p -> p.id() == request.getPromotionId()).findFirst()
                    .orElseThrow(() -> new NotFoundException("Không tìm thấy khuyến mãi"));
        }
        if (request != null && request.getCode() != null && !request.getCode().isBlank()) {
            return findPromotion(request.getCode(), all);
        }

        // Tự động chọn chương trình tự áp (code == null) giảm nhiều nhất
        Customer customer = order.getCustomerId() != null ? customers.findById(order.getCustomerId()).orElse(null) : null;
        ZonedDateTime nowVn = ZonedDateTime.now(STORE_ZONE);
        PromoRow best = null;
        long bestAmount = 0L;
        for (PromoRow p : all) {
            if (p.code() != null && !p.code().isBlank()) {
                continue;
            }
            if (!isEligibleForPreview(p, order, customer, nowVn)) {
                continue;
            }
            long amt = DiscountCalculator.calculate(reader.toSpec(p), lines);
            if (amt > bestAmount) {
                bestAmount = amt;
                best = p;
            }
        }
        if (best == null) {
            throw new AppException(ErrorCode.PROMO_NOT_APPLICABLE, "Không có chương trình khuyến mãi tự động phù hợp");
        }
        return best;
    }

    private static PromoRow findPromotion(String code, List<PromoRow> all) {
        String normalized = code.trim();
        return all.stream().filter(p -> p.code() != null && p.code().equalsIgnoreCase(normalized)).findFirst()
                .orElseThrow(() -> new NotFoundException("Không tìm thấy mã khuyến mãi " + normalized));
    }

    private boolean isEligibleForPreview(PromoRow p, Order order, Customer customer, ZonedDateTime nowVn) {
        OffsetDateTime now = nowVn.toOffsetDateTime();
        if (!p.active() || now.isBefore(p.startsAt()) || !now.isBefore(p.endsAt())) {
            return false;
        }
        if ((order.getChannel() == OrderChannel.DINE_IN && !p.forDineIn())
                || (order.getChannel() == OrderChannel.TAKEAWAY && !p.forTakeaway())) {
            return false;
        }
        if (!p.weekdays().isEmpty() && !p.weekdays().contains(nowVn.getDayOfWeek().getValue())) {
            return false;
        }
        if (p.timeFrom() != null) {
            var t = nowVn.toLocalTime();
            if (t.isBefore(p.timeFrom()) || !t.isBefore(p.timeTo())) {
                return false;
            }
        }
        if (p.usageLimit() != null && p.usedCount() >= p.usageLimit()) {
            return false;
        }
        if (p.minTierId() != null) {
            if (customer == null) {
                return false;
            }
            Long reqSpent = jdbc.sql("SELECT min_spent FROM membership_tiers WHERE id = :id")
                    .param("id", p.minTierId()).query(Long.class).optional().orElse(Long.MAX_VALUE);
            if (customer.getTotalSpent() < reqSpent) {
                return false;
            }
        }
        if (p.perCustomerLimit() != null) {
            if (customer == null || reader.countCustomerPromoUsage(p.id(), customer.getId()) >= p.perCustomerLimit()) {
                return false;
            }
        }
        return true;
    }

    private void applyTierIfEligible(long orderId, long totalSpent) {
        var tier = otpAttempts.tierForSpent(totalSpent);
        if (tier.discountPercent() > 0 && !reader.hasNonStackablePromo(orderId) && !reader.hasTierDiscount(orderId)) {
            reader.insertTierDiscount(orderId);
        }
    }

    private Order lockOrder(long id) {
        return orders.findForUpdate(id).orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
    }

    private Order lockPublicOrder(UUID guestToken) {
        return orders.findForUpdateByGuestToken(guestToken)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy đơn hàng"));
    }

    private static void ensureEditable(Order order) {
        if (order.getStatus() == OrderStatus.COMPLETED
                || order.getStatus() == OrderStatus.CANCELLED
                || order.getPaymentStatus() == PaymentStatus.PAID
                || order.getPaymentStatus() == PaymentStatus.PENDING
                || order.getPaymentStatus() == PaymentStatus.REFUNDED) {
            throw new AppException(ErrorCode.ORDER_LOCKED, order.getCode() + " đã thanh toán hoặc kết thúc");
        }
    }

    private OrderResponse toOrderResponse(Order order, List<String> warnings) {
        OrderResponse res = orderMapper.toResponse(order);
        res.setItems(orderMapper.toItems(items.findByOrder(order.getId())));
        res.setWarnings(warnings);
        return res;
    }

    private PublicOrderResponse toPublicOrderResponse(Order order) {
        PublicOrderResponse res = orderMapper.toPublic(order);
        res.setItems(orderMapper.toPublicItems(items.findByOrder(order.getId())));
        res.setOrdersAhead(publicReader.ordersAhead(order.getId(), order.getBusinessDate()));
        return res;
    }
}
