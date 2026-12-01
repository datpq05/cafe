package com.artisan.cafe.dto.response;

import java.util.List;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class AdminCustomerDetailResponse {

    private CustomerProfileResponse customer;
    private List<PointsHistoryResponse> pointsHistory;
    private List<OrderSummaryResponse> recentOrders;
}
