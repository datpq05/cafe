package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.CustomerPasswordChangeRequest;
import com.artisan.cafe.dto.request.CustomerProfileUpdateRequest;
import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.dto.response.OrderResponse;
import java.util.List;
import java.util.UUID;

public interface CustomerService {

    CustomerProfileResponse me(long customerId);

    CustomerProfileResponse updateMe(long customerId, CustomerProfileUpdateRequest request);

    void changePassword(long customerId, CustomerPasswordChangeRequest request);

    List<OrderResponse> myOrders(long customerId);

    OrderResponse myOrder(long customerId, long orderId);

    OrderResponse claimOrder(long customerId, UUID guestToken);

    void claimPendingOrdersByPhone(long customerId, String phone);

    OrderResponse reorder(long customerId, long orderId);
}
