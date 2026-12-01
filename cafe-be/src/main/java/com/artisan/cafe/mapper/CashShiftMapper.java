package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.CashShiftResponse;
import com.artisan.cafe.dto.response.UnpaidOrderWarningResponse;
import com.artisan.cafe.model.CashShift;
import com.artisan.cafe.repository.CashShiftReader.UnpaidOrderRow;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface CashShiftMapper {

    @Mapping(target = "cashSales", ignore = true)
    @Mapping(target = "cashRefunds", ignore = true)
    @Mapping(target = "cashIn", ignore = true)
    @Mapping(target = "cashOut", ignore = true)
    @Mapping(target = "unpaidDineInOrders", ignore = true)
    CashShiftResponse toResponse(CashShift shift);

    UnpaidOrderWarningResponse toWarning(UnpaidOrderRow row);

    List<UnpaidOrderWarningResponse> toWarnings(List<UnpaidOrderRow> rows);
}
