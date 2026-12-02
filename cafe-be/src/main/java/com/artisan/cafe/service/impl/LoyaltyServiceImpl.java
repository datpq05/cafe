package com.artisan.cafe.service.impl;

import com.artisan.cafe.common.enums.ErrorCode;
import com.artisan.cafe.common.enums.RewardKind;
import com.artisan.cafe.dto.request.AdjustPointsRequest;
import com.artisan.cafe.dto.request.RewardRequest;
import com.artisan.cafe.dto.request.UpdateTiersRequest;
import com.artisan.cafe.dto.response.AdminCustomerDetailResponse;
import com.artisan.cafe.dto.response.CustomerLoyaltyResponse;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.dto.response.MembershipTierResponse;
import com.artisan.cafe.dto.response.PointsHistoryResponse;
import com.artisan.cafe.dto.response.RewardResponse;
import com.artisan.cafe.dto.response.VoucherResponse;
import com.artisan.cafe.exception.AppException;
import com.artisan.cafe.exception.NotFoundException;
import com.artisan.cafe.mapper.CustomerMapper;
import com.artisan.cafe.mapper.OrderMapper;
import com.artisan.cafe.model.Customer;
import com.artisan.cafe.model.Reward;
import com.artisan.cafe.repository.CustomerRepository;
import com.artisan.cafe.repository.LoyaltyReader;
import com.artisan.cafe.repository.OrderRepository;
import com.artisan.cafe.repository.OtpAttempts;
import com.artisan.cafe.repository.RewardRepository;
import com.artisan.cafe.service.LoyaltyService;
import com.artisan.cafe.utils.CustomerCanvasRules;
import jakarta.persistence.EntityManager;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoyaltyServiceImpl implements LoyaltyService {

    private final CustomerRepository customers;
    private final RewardRepository rewards;
    private final OrderRepository orders;
    private final LoyaltyReader reader;
    private final OtpAttempts otpAttempts;
    private final CustomerMapper customerMapper;
    private final OrderMapper orderMapper;
    private final EntityManager em;

    @Override
    public CustomerLoyaltyResponse myLoyalty(long customerId) {
        Customer c = customers.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        List<MembershipTierResponse> tiers = reader.allTiers();
        MembershipTierResponse current = null;
        MembershipTierResponse next = null;
        for (MembershipTierResponse t : tiers) {
            if (t.getMinSpent() <= c.getTotalSpent()) {
                current = t;
            } else if (next == null) {
                next = t;
            }
        }
        CustomerLoyaltyResponse res = new CustomerLoyaltyResponse();
        res.setPointsBalance(c.getPointsBalance());
        res.setTotalSpent(c.getTotalSpent());
        res.setCurrentTier(current);
        res.setNextTier(next);
        res.setAmountToNextTier(next == null ? 0L : Math.max(0L, next.getMinSpent() - c.getTotalSpent()));
        res.setTierProgressPercent(CustomerCanvasRules.progress(c.getTotalSpent(),
                current == null ? 0L : current.getMinSpent(), next == null ? null : next.getMinSpent()));
        rewards.findAllByIsActiveTrueOrderByPointsCostAscIdAsc().stream().findFirst().ifPresent(reward -> {
            res.setCheapestRewardPoints(reward.getPointsCost());
            res.setPointsToCheapestReward(Math.max(0L, reward.getPointsCost() - c.getPointsBalance()));
        });
        return res;
    }

    @Override
    public List<PointsHistoryResponse> myPointsHistory(long customerId) {
        return reader.pointsHistory(customerId);
    }

    @Override
    public List<RewardResponse> activeRewards() {
        return rewards.findAllByIsActiveTrueOrderByPointsCostAscIdAsc().stream()
                .map(LoyaltyServiceImpl::toRewardResponse).toList();
    }

    @Override
    @Transactional
    public VoucherResponse redeemReward(long customerId, long rewardId) {
        if (!rewards.existsById(rewardId)) {
            throw new NotFoundException("Không tìm thấy phần thưởng");
        }
        return reader.redeemReward(customerId, rewardId);
    }

    @Override
    public List<VoucherResponse> myVouchers(long customerId) {
        return reader.vouchers(customerId);
    }

    @Override
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public List<CustomerProfileResponse> adminListCustomers(String q) {
        String needle = q == null ? "" : q.trim();
        return customers.search(needle).stream()
                .map(this::toProfileWithTier).toList();
    }

    @Override
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public AdminCustomerDetailResponse adminCustomerDetail(long customerId) {
        Customer c = customers.findById(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        AdminCustomerDetailResponse detail = new AdminCustomerDetailResponse();
        detail.setCustomer(toProfileWithTier(c));
        detail.setPointsHistory(reader.pointsHistory(customerId));
        detail.setRecentOrders(orderMapper.toSummaries(orders.findByCustomerIdOrderByCreatedAtDescIdDesc(customerId)));
        return detail;
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public CustomerProfileResponse adminAdjustPoints(long customerId, AdjustPointsRequest request, long staffId) {
        if (request.getPoints() == 0L) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Số điểm điều chỉnh phải khác 0");
        }
        Customer c = customers.findForUpdate(customerId)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy khách hàng"));
        reader.adjustPoints(customerId, request.getPoints(), request.getReason().trim(), staffId);
        em.refresh(c);
        return toProfileWithTier(c);
    }

    @Override
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public List<RewardResponse> adminListRewards() {
        return rewards.findAllByOrderByPointsCostAscIdAsc().stream()
                .map(LoyaltyServiceImpl::toRewardResponse).toList();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public RewardResponse adminCreateReward(RewardRequest request) {
        validateRewardValue(request);
        Reward r = new Reward();
        applyReward(r, request);
        rewards.saveAndFlush(r);
        return toRewardResponse(r);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public RewardResponse adminUpdateReward(long id, RewardRequest request) {
        validateRewardValue(request);
        Reward r = rewards.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phần thưởng"));
        applyReward(r, request);
        rewards.saveAndFlush(r);
        return toRewardResponse(r);
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public void adminDeleteReward(long id) {
        Reward r = rewards.findById(id)
                .orElseThrow(() -> new NotFoundException("Không tìm thấy phần thưởng"));
        if (reader.rewardHasRedemptions(id)) {
            r.setActive(false);
            rewards.saveAndFlush(r);
        } else {
            rewards.delete(r);
            rewards.flush();
        }
    }

    @Override
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public List<MembershipTierResponse> adminListTiers() {
        return reader.allTiers();
    }

    @Override
    @Transactional
    @PreAuthorize("hasAuthority('PRODUCT_MANAGE')")
    public List<MembershipTierResponse> adminUpdateTiers(UpdateTiersRequest request) {
        reader.updateTiers(request.getTiers());
        return reader.allTiers();
    }

    private CustomerProfileResponse toProfileWithTier(Customer c) {
        CustomerProfileResponse profile = customerMapper.toProfile(c);
        otpAttempts.enrichProfileTier(profile);
        return profile;
    }

    private static void validateRewardValue(RewardRequest req) {
        if ((req.getKind() == RewardKind.VOUCHER || req.getKind() == RewardKind.DISCOUNT)
                && (req.getValue() == null || req.getValue() <= 0)) {
            throw new AppException(ErrorCode.INVALID_INPUT, "Phiếu giảm giá phải có giá trị > 0");
        }
    }

    private static void applyReward(Reward r, RewardRequest req) {
        r.setName(req.getName().trim());
        r.setKind(req.getKind().name());
        r.setPointsCost(req.getPointsCost());
        r.setValue(req.getValue());
        r.setValidDays(req.getValidDays());
        r.setActive(!Boolean.FALSE.equals(req.getActive()));
    }

    private static RewardResponse toRewardResponse(Reward r) {
        RewardResponse res = new RewardResponse();
        res.setId(r.getId());
        res.setName(r.getName());
        res.setKind(r.getKind());
        res.setPointsCost(r.getPointsCost());
        res.setValue(r.getValue());
        res.setValidDays(r.getValidDays());
        res.setActive(r.isActive());
        return res;
    }
}
