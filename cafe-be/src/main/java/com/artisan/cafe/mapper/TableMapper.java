package com.artisan.cafe.mapper;

import com.artisan.cafe.dto.response.ReservationResponse;
import com.artisan.cafe.dto.response.TableOrderResponse;
import com.artisan.cafe.dto.response.TableStatusResponse;
import com.artisan.cafe.model.TableReservation;
import com.artisan.cafe.repository.TableStatusReader.OpenOrderRow;
import com.artisan.cafe.repository.TableStatusReader.TableRow;
import java.util.List;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper
public interface TableMapper {

    @Mapping(target = "orders", ignore = true)
    TableStatusResponse toStatus(TableRow row);

    TableOrderResponse toOrder(OpenOrderRow row);

    List<TableOrderResponse> toOrders(List<OpenOrderRow> rows);

    @Mapping(target = "tableId", source = "table.id")
    @Mapping(target = "tableCode", source = "table.code")
    ReservationResponse toReservation(TableReservation reservation);

    List<ReservationResponse> toReservations(List<TableReservation> reservations);
}
