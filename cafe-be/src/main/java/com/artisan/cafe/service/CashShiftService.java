package com.artisan.cafe.service;

import com.artisan.cafe.dto.request.CloseCashShiftRequest;
import com.artisan.cafe.dto.request.OpenCashShiftRequest;
import com.artisan.cafe.dto.response.CashShiftResponse;

public interface CashShiftService {

    void requireCashShift();

    CashShiftResponse current(String register);

    CashShiftResponse open(OpenCashShiftRequest request);

    CashShiftResponse close(long id, CloseCashShiftRequest request);

    CashShiftResponse approve(long id);
}
