package com.artisan.cafe.service;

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
import java.util.List;

public interface LoyaltyService {

    CustomerLoyaltyResponse myLoyalty(long customerId);

    List<PointsHistoryResponse> myPointsHistory(long customerId);

    List<RewardResponse> activeRewards();

    VoucherResponse redeemReward(long customerId, long rewardId);

    List<VoucherResponse> myVouchers(long customerId);

    List<CustomerProfileResponse> adminListCustomers(String q);

    AdminCustomerDetailResponse adminCustomerDetail(long customerId);

    CustomerProfileResponse adminAdjustPoints(long customerId, AdjustPointsRequest request, long staffId);

    List<RewardResponse> adminListRewards();

    RewardResponse adminCreateReward(RewardRequest request);

    RewardResponse adminUpdateReward(long id, RewardRequest request);

    void adminDeleteReward(long id);

    List<MembershipTierResponse> adminListTiers();

    List<MembershipTierResponse> adminUpdateTiers(UpdateTiersRequest request);
}
