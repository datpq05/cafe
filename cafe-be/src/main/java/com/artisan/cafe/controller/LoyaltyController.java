package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.CurrentUser;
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
import com.artisan.cafe.service.LoyaltyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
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
@Tag(name = "Điểm thưởng, Hạng & Quà")
public class LoyaltyController {

    private final LoyaltyService service;

    @GetMapping("/api/customer/loyalty")
    @Operation(summary = "Điểm, hạng hiện tại và tiến độ lên hạng kế tiếp")
    public CustomerLoyaltyResponse myLoyalty() {
        return service.myLoyalty(CurrentUser.customerIdRequired());
    }

    @GetMapping("/api/customer/loyalty/history")
    @Operation(summary = "Lịch sử cộng và đổi điểm")
    public List<PointsHistoryResponse> myPointsHistory() {
        return service.myPointsHistory(CurrentUser.customerIdRequired());
    }

    @GetMapping("/api/customer/rewards")
    @Operation(summary = "Danh sách quà có thể đổi bằng điểm")
    public List<RewardResponse> activeRewards() {
        return service.activeRewards();
    }

    @PostMapping("/api/customer/rewards/{id}/redeem")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Đổi điểm lấy phiếu quà")
    public VoucherResponse redeemReward(@PathVariable long id) {
        return service.redeemReward(CurrentUser.customerIdRequired(), id);
    }

    @GetMapping("/api/customer/vouchers")
    @Operation(summary = "Danh sách phiếu quà đã đổi của khách")
    public List<VoucherResponse> myVouchers() {
        return service.myVouchers(CurrentUser.customerIdRequired());
    }

    @GetMapping("/api/admin/customers")
    @Operation(summary = "Danh sách khách hàng quản trị")
    public List<CustomerProfileResponse> adminListCustomers(@RequestParam(required = false) String q) {
        return service.adminListCustomers(q);
    }

    @GetMapping("/api/admin/customers/{id}")
    @Operation(summary = "Chi tiết khách hàng, sổ điểm và đơn hàng")
    public AdminCustomerDetailResponse adminCustomerDetail(@PathVariable long id) {
        return service.adminCustomerDetail(id);
    }

    @PostMapping("/api/admin/customers/{id}/points")
    @Operation(summary = "Điều chỉnh điểm khách hàng kèm lý do")
    public CustomerProfileResponse adminAdjustPoints(@PathVariable long id,
                                                     @Valid @RequestBody AdjustPointsRequest request) {
        return service.adminAdjustPoints(id, request, CurrentUser.staffId());
    }

    @GetMapping("/api/admin/rewards")
    @Operation(summary = "Quản trị danh sách phần thưởng")
    public List<RewardResponse> adminListRewards() {
        return service.adminListRewards();
    }

    @PostMapping("/api/admin/rewards")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Tạo phần thưởng mới")
    public RewardResponse adminCreateReward(@Valid @RequestBody RewardRequest request) {
        return service.adminCreateReward(request);
    }

    @PutMapping("/api/admin/rewards/{id}")
    @Operation(summary = "Cập nhật phần thưởng")
    public RewardResponse adminUpdateReward(@PathVariable long id, @Valid @RequestBody RewardRequest request) {
        return service.adminUpdateReward(id, request);
    }

    @DeleteMapping("/api/admin/rewards/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @Operation(summary = "Xóa hoặc ngừng phần thưởng")
    public void adminDeleteReward(@PathVariable long id) {
        service.adminDeleteReward(id);
    }

    @GetMapping("/api/admin/tiers")
    @Operation(summary = "Danh sách hạng thành viên")
    public List<MembershipTierResponse> adminListTiers() {
        return service.adminListTiers();
    }

    @PutMapping("/api/admin/tiers")
    @Operation(summary = "Cập nhật ngưỡng và phần trăm giảm hạng thành viên")
    public List<MembershipTierResponse> adminUpdateTiers(@Valid @RequestBody UpdateTiersRequest request) {
        return service.adminUpdateTiers(request);
    }
}
