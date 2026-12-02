package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.CopyWeekRequest;
import com.artisan.cafe.dto.request.CreateLeaveRequest;
import com.artisan.cafe.dto.request.CreateSwapRequest;
import com.artisan.cafe.dto.request.PublishWeekRequest;
import com.artisan.cafe.dto.request.ScheduleCellsRequest;
import com.artisan.cafe.dto.request.ShiftTemplateRequest;
import com.artisan.cafe.dto.response.CopyWeekResponse;
import com.artisan.cafe.dto.response.LeaveRequestResponse;
import com.artisan.cafe.dto.response.MySwapRequestResponse;
import com.artisan.cafe.dto.response.PublishWeekResponse;
import com.artisan.cafe.dto.response.ScheduleWeekResponse;
import com.artisan.cafe.dto.response.ShiftAssignmentResponse;
import com.artisan.cafe.dto.response.ShiftTemplateResponse;
import com.artisan.cafe.dto.response.SwapRequestResponse;
import java.time.LocalDate;
import java.util.List;

public interface ShiftService {

    List<ShiftTemplateResponse> listTemplates();

    ShiftTemplateResponse createTemplate(ShiftTemplateRequest request);

    ShiftTemplateResponse updateTemplate(long id, ShiftTemplateRequest request);

    void deleteTemplate(long id);

    ScheduleWeekResponse getSchedule(LocalDate week);

    ScheduleWeekResponse updateCells(ScheduleCellsRequest request);

    CopyWeekResponse copyWeek(CopyWeekRequest request);

    PublishWeekResponse publishWeek(PublishWeekRequest request);

    List<ShiftAssignmentResponse> mySchedule(long employeeId, LocalDate week);

    List<SwapRequestResponse> listSwaps(String status);

    List<MySwapRequestResponse> mySwaps(long employeeId);

    SwapRequestResponse createSwap(long employeeId, CreateSwapRequest request);

    SwapRequestResponse acceptSwap(long employeeId, long swapId);

    SwapRequestResponse declineSwap(long employeeId, long swapId);

    SwapRequestResponse cancelSwap(long employeeId, long swapId);

    SwapRequestResponse approveSwap(long managerId, long swapId);

    SwapRequestResponse rejectSwap(long managerId, long swapId);

    List<LeaveRequestResponse> listLeaves(String status);

    LeaveRequestResponse createLeave(long employeeId, CreateLeaveRequest request);

    LeaveRequestResponse approveLeave(long managerId, long leaveId);

    LeaveRequestResponse rejectLeave(long managerId, long leaveId);
}
