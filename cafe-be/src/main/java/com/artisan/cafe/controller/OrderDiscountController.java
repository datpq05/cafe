package com.artisan.cafe.controller;

import com.artisan.cafe.dto.request.ApplyPromotionRequest;
import com.artisan.cafe.dto.request.ApplyBenefitsRequest;
import com.artisan.cafe.dto.request.ApplyVoucherRequest;
import com.artisan.cafe.dto.request.AttachCustomerRequest;
import com.artisan.cafe.dto.request.PosCustomerCreateRequest;
import com.artisan.cafe.dto.request.PosCustomerEmailRequest;
import com.artisan.cafe.dto.request.VerifyCounterActivationRequest;
import com.artisan.cafe.dto.response.CodeSentResponse;
import com.artisan.cafe.dto.request.RedeemPointsRequest;
import com.artisan.cafe.dto.response.AvailablePromotionResponse;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.dto.response.PublicOrderResponse;
import com.artisan.cafe.service.OrderDiscountService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@Tag(name = "Ưu đãi & Khách hàng trên đơn")
public class OrderDiscountController {

    private final OrderDiscountService service;

    @GetMapping("/api/pos/customers")
    @Operation(summary = "Tìm nhanh khách hàng tại POS")
    public List<CustomerProfileResponse> searchPosCustomers(@RequestParam(required = false) String q) {
        return service.searchPosCustomers(q);
    }

    @PostMapping("/api/pos/customers")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo nhanh khách hàng tại POS")
    public CustomerProfileResponse createPosCustomer(@Valid @RequestBody PosCustomerCreateRequest request) {
        return service.createPosCustomer(request);
    }

    @PutMapping("/api/pos/customers/{id}/email")
    @Operation(summary = "Thêm hoặc sửa email kích hoạt khách tại POS", description = "Cần ORDER_CREATE")
    public CustomerProfileResponse updatePosCustomerEmail(@PathVariable long id, @Valid @RequestBody PosCustomerEmailRequest request) {
        return service.updatePosCustomerEmail(id, request.getEmail());
    }

    @PostMapping("/api/pos/customers/{id}/activation/resend")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Gửi lại mã kích hoạt khách tại POS", description = "Cần ORDER_CREATE")
    public CodeSentResponse resendPosActivation(@PathVariable long id) {
        return service.resendPosActivation(id);
    }

    @PostMapping("/api/pos/customers/{id}/activation/verify")
    @ResponseStatus(HttpStatus.ACCEPTED)
    @Operation(summary = "Xác minh mã tại quầy và gửi mã mới để khách tự đặt mật khẩu")
    public CodeSentResponse verifyPosActivation(@PathVariable long id, @Valid @RequestBody VerifyCounterActivationRequest request) {
        return service.verifyPosActivation(id, request.getCode());
    }

    @PutMapping("/api/pos/orders/{id}/customer")
    @Operation(summary = "Gắn hoặc gỡ khách hàng khỏi đơn và tính ưu đãi hạng",
            description = "Cần ORDER_CREATE. Khi chủ đơn thay đổi, guestToken cũ hết hiệu lực.")
    public OrderResponse attachCustomer(@PathVariable long id, @RequestBody(required = false) AttachCustomerRequest request) {
        return service.attachCustomer(id, request == null ? null : request.getCustomerId());
    }

    @GetMapping("/api/pos/orders/{id}/promotions/available")
    @Operation(summary = "Danh sách khuyến mãi khả dụng cho đơn")
    public List<AvailablePromotionResponse> availablePromotions(@PathVariable long id) {
        return service.availablePromotions(id);
    }

    @PostMapping("/api/pos/orders/{id}/promotion")
    @Operation(summary = "Áp mã hoặc chọn khuyến mãi tốt nhất trên đơn POS")
    public OrderResponse applyPosPromotion(@PathVariable long id,
                                           @RequestBody(required = false) ApplyPromotionRequest request) {
        return service.applyPosPromotion(id, request);
    }

    @PostMapping("/api/pos/orders/{id}/benefits")
    @Operation(summary = "Áp dụng đồng thời khuyến mãi, điểm và phiếu quà trong một giao dịch")
    public OrderResponse applyPosBenefits(@PathVariable long id, @Valid @RequestBody ApplyBenefitsRequest request) {
        return service.applyPosBenefits(id, request);
    }

    @DeleteMapping("/api/pos/orders/{id}/promotion")
    @Operation(summary = "Gỡ khuyến mãi trên đơn POS và khôi phục ưu đãi hạng")
    public OrderResponse removePosPromotion(@PathVariable long id,
                                            @RequestParam(required = false) Long promotionId) {
        return service.removePosPromotion(id, promotionId);
    }

    @PostMapping("/api/pos/orders/{id}/points")
    @Operation(summary = "Đổi điểm giảm tiền trên đơn POS")
    public OrderResponse redeemPosPoints(@PathVariable long id, @Valid @RequestBody RedeemPointsRequest request) {
        return service.redeemPosPoints(id, request);
    }

    @PostMapping("/api/pos/orders/{id}/voucher")
    @Operation(summary = "Áp phiếu quà đã đổi điểm trên đơn POS")
    public OrderResponse applyPosVoucher(@PathVariable long id, @Valid @RequestBody ApplyVoucherRequest request) {
        return service.applyPosVoucher(id, request);
    }

    @PostMapping("/api/public/orders/{guestToken}/promotion")
    @Operation(summary = "Khách áp mã khuyến mãi trên đơn web/QR")
    public PublicOrderResponse applyPublicPromotion(@PathVariable UUID guestToken,
                                                    @RequestBody(required = false) ApplyPromotionRequest request) {
        return service.applyPublicPromotion(guestToken, request);
    }

    @DeleteMapping("/api/public/orders/{guestToken}/promotion")
    @Operation(summary = "Khách gỡ mã khuyến mãi trên đơn web/QR")
    public PublicOrderResponse removePublicPromotion(@PathVariable UUID guestToken,
                                                     @RequestParam(required = false) Long promotionId) {
        return service.removePublicPromotion(guestToken, promotionId);
    }

    @PostMapping("/api/public/orders/{guestToken}/points")
    @Operation(summary = "Khách đổi điểm giảm tiền trên đơn web/QR",
            description = "Cần JWT khách hàng trùng với chủ đơn tại thời điểm ghi; điểm phải là số nguyên JSON.")
    public PublicOrderResponse redeemPublicPoints(@PathVariable UUID guestToken,
                                                  @Valid @RequestBody RedeemPointsRequest request) {
        return service.redeemPublicPoints(guestToken, request);
    }

    @PostMapping("/api/public/orders/{guestToken}/voucher")
    @Operation(summary = "Khách áp phiếu quà trên đơn web/QR")
    public PublicOrderResponse applyPublicVoucher(@PathVariable UUID guestToken,
                                                  @Valid @RequestBody ApplyVoucherRequest request) {
        return service.applyPublicVoucher(guestToken, request);
    }
}
