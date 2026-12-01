package com.artisan.cafe.service;

import com.artisan.cafe.common.enums.ReservationStatus;
import com.artisan.cafe.dto.request.CreateReservationRequest;
import com.artisan.cafe.dto.request.UpdateReservationRequest;
import com.artisan.cafe.dto.response.PageResponse;
import com.artisan.cafe.dto.response.ReservationResponse;
import com.artisan.cafe.dto.response.TableStatusResponse;
import java.time.LocalDate;
import java.util.List;

public interface TableService {

    /** Sơ đồ bàn theo {@code v_table_status}, kèm các đơn đang mở. */
    List<TableStatusResponse> list();

    /** Báo đã dọn: bàn chờ dọn trở lại trống; bàn còn đơn mở thì 409. */
    TableStatusResponse clean(long tableId);

    PageResponse<ReservationResponse> reservations(LocalDate date, ReservationStatus status, Long tableId, int page,
                                                   int size);

    ReservationResponse reserve(CreateReservationRequest request);

    /** Sửa thông tin khi còn BOOKED hoặc chuyển BOOKED sang SEATED, NO_SHOW, CANCELLED. */
    ReservationResponse updateReservation(long id, UpdateReservationRequest request);
}
