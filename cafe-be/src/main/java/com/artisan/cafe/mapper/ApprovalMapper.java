package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.ApprovalResponse;
import com.artisan.cafe.model.ApprovalToken;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface ApprovalMapper {

    @Mapping(source = "id", target = "approvalToken")
    ApprovalResponse toResponse(ApprovalToken approval);
}
