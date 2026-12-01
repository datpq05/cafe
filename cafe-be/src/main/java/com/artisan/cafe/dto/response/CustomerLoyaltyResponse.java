package com.artisan.cafe.dto.response;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerLoyaltyResponse {

    private long pointsBalance;
    private long totalSpent;
    private MembershipTierResponse currentTier;
    private MembershipTierResponse nextTier;
    private long amountToNextTier;
}
