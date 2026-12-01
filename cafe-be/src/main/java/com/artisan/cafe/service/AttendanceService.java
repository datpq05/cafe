package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.ApproveDayRequest;
import com.artisan.cafe.dto.request.CheckInRequest;
import com.artisan.cafe.dto.request.EditAttendanceRequest;
import com.artisan.cafe.dto.request.OvertimeRequest;
import com.artisan.cafe.dto.response.ApproveDayResponse;
import com.artisan.cafe.dto.response.AttendanceResponse;
import java.time.LocalDate;
import java.util.List;

public interface AttendanceService {

    List<AttendanceResponse> listByDate(LocalDate date);

    AttendanceResponse editAttendance(long id, EditAttendanceRequest request);

    ApproveDayResponse approveDay(long managerId, ApproveDayRequest request);

    AttendanceResponse approveOvertime(long managerId, long id, OvertimeRequest request);

    List<AttendanceResponse> myAttendances(long employeeId, LocalDate from, LocalDate to);

    AttendanceResponse checkIn(long employeeId, CheckInRequest request);

    AttendanceResponse checkOut(long employeeId);

    void checkInForPos(long employeeId);
}
