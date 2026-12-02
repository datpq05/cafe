package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.AdvanceRequestResponse;
import com.artisan.cafe.model.AdvanceRequest;
import org.mapstruct.Mapper;

@Mapper
public interface AdvanceRequestMapper {

    AdvanceRequestResponse toResponse(AdvanceRequest request);
}
