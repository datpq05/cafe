package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.OrderChannel;
import com.artisan.cafe.dto.request.ApplyPromotionRequest;
import com.artisan.cafe.dto.request.ApplyBenefitsRequest;
import com.artisan.cafe.dto.request.ApplyVoucherRequest;
import com.artisan.cafe.dto.request.PosCustomerCreateRequest;
import com.artisan.cafe.dto.request.RedeemPointsRequest;
import com.artisan.cafe.dto.response.AvailablePromotionResponse;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.PublicOrderResponse;
import com.artisan.cafe.model.Order;
import com.artisan.cafe.utils.DiscountCalculator.OrderLineInput;
import java.util.List;
import java.util.UUID;

public interface OrderDiscountService {

    long quotePromotion(String code, OrderChannel channel, Long customerId, List<OrderLineInput> lines);

    long quotePoints(Long customerId, long points, long remaining);

    void applyCheckoutDiscounts(Order order, String promotionCode, Long points);

    List<CustomerProfileResponse> searchPosCustomers(String q);

    CustomerProfileResponse createPosCustomer(PosCustomerCreateRequest request);

    CustomerProfileResponse updatePosCustomerEmail(long id, String email);

    com.artisan.cafe.dto.response.CodeSentResponse resendPosActivation(long id);

    com.artisan.cafe.dto.response.CodeSentResponse verifyPosActivation(long id, String code);

    OrderResponse attachCustomer(long orderId, Long customerId);

    List<AvailablePromotionResponse> availablePromotions(long orderId);

    OrderResponse applyPosPromotion(long orderId, ApplyPromotionRequest request);

    OrderResponse applyPosBenefits(long orderId, ApplyBenefitsRequest request);

    OrderResponse removePosPromotion(long orderId, Long promotionId);

    OrderResponse redeemPosPoints(long orderId, RedeemPointsRequest request);

    OrderResponse applyPosVoucher(long orderId, ApplyVoucherRequest request);

    PublicOrderResponse applyPublicPromotion(UUID guestToken, ApplyPromotionRequest request);

    PublicOrderResponse removePublicPromotion(UUID guestToken, Long promotionId);

    PublicOrderResponse redeemPublicPoints(UUID guestToken, RedeemPointsRequest request);

    PublicOrderResponse applyPublicVoucher(UUID guestToken, ApplyVoucherRequest request);

    List<String> refreshRulePromotions(long orderId);
}
