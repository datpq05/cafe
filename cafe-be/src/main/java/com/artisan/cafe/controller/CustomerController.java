package com.artisan.cafe.controller;

import com.artisan.cafe.configuration.CurrentUser;
import com.artisan.cafe.dto.request.ClaimOrderRequest;
import com.artisan.cafe.dto.request.CustomerPasswordChangeRequest;
import com.artisan.cafe.dto.request.CustomerProfileUpdateRequest;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import com.artisan.cafe.service.CustomerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/customer")
@RequiredArgsConstructor
@Tag(name = "Tài khoản & Đơn hàng khách")
public class CustomerController {

    private final CustomerService service;

    @GetMapping("/me")
    @Operation(summary = "Hồ sơ khách hàng hiện tại")
    public CustomerProfileResponse me() {
        return service.me(CurrentUser.customerIdRequired());
    }

    @PatchMapping("/me")
    @Operation(summary = "Cập nhật hồ sơ khách hàng")
    public CustomerProfileResponse updateMe(@Valid @RequestBody CustomerProfileUpdateRequest request) {
        return service.updateMe(CurrentUser.customerIdRequired(), request);
    }

    @PutMapping("/me/password")
    @Operation(summary = "Đặt hoặc đổi mật khẩu khách hàng")
    public void changePassword(@Valid @RequestBody CustomerPasswordChangeRequest request) {
        service.changePassword(CurrentUser.customerIdRequired(), request);
    }

    @GetMapping("/orders")
    @Operation(summary = "Danh sách đơn hàng của khách")
    public List<OrderResponse> myOrders() {
        return service.myOrders(CurrentUser.customerIdRequired());
    }

    @GetMapping("/orders/{id}")
    @Operation(summary = "Chi tiết một đơn hàng của khách")
    public OrderResponse myOrder(@PathVariable long id) {
        return service.myOrder(CurrentUser.customerIdRequired(), id);
    }

    @PostMapping("/orders/claim")
    @Operation(summary = "Nhận đơn đặt trước khi đăng nhập bằng guestToken")
    public OrderResponse claimOrder(@Valid @RequestBody ClaimOrderRequest request) {
        return service.claimOrder(CurrentUser.customerIdRequired(), request.getGuestToken());
    }

    @PostMapping("/orders/{id}/reorder")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Đặt lại các món từ đơn hàng cũ")
    public OrderResponse reorder(@PathVariable long id) {
        return service.reorder(CurrentUser.customerIdRequired(), id);
    }
}
