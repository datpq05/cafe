package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.CustomerProfileResponse;
import com.artisan.cafe.model.Customer;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface CustomerMapper {

    @Mapping(target = "tierCode", ignore = true)
    @Mapping(target = "tierName", ignore = true)
    @Mapping(target = "tierDiscountPercent", ignore = true)
    @Mapping(target = "hasPassword", expression = "java(customer.getPasswordHash() != null)")
    @Mapping(target = "unreadNotificationCount", ignore = true)
    CustomerProfileResponse toProfile(Customer customer);
}
