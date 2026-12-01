package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.PromotionResponse;
import com.artisan.cafe.model.Promotion;
import java.util.Arrays;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface PromotionMapper {

    @Mapping(target = "productIds", ignore = true)
    @Mapping(target = "categoryIds", ignore = true)
    PromotionResponse toResponse(Promotion promotion);

    default List<Integer> mapWeekdays(Integer[] weekdays) {
        return weekdays == null ? null : Arrays.asList(weekdays);
    }
}
