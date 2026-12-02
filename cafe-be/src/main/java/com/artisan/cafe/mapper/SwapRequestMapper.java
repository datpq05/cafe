package com.artisan.cafe.mapper;

import com.artisan.cafe.common.enums.SwapRequestStatus;
import com.artisan.cafe.dto.response.MySwapRequestResponse;
import com.artisan.cafe.dto.response.SwapRequestResponse;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface SwapRequestMapper {

    @Mapping(target = "canAccept", expression = "java(source.getSwapWith() == employeeId && \"REQUESTED\".equals(source.getStatus()))")
    @Mapping(target = "canDecline", expression = "java(source.getSwapWith() == employeeId && isOpen(source))")
    @Mapping(target = "canCancel", expression = "java(source.getRequestedBy() == employeeId && isOpen(source))")
    MySwapRequestResponse toMyResponse(SwapRequestResponse source, long employeeId);

    // Mirror the existing accept/decline/cancel services and swap_guard terminal-state guard.
    default boolean isOpen(SwapRequestResponse source) {
        return SwapRequestStatus.REQUESTED.name().equals(source.getStatus())
                || SwapRequestStatus.ACCEPTED.name().equals(source.getStatus());
    }
}
